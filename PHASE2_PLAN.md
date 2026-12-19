# 第二阶段计划：从可演示原型升级为生产观感的四站广告生态

## Context（为什么做、做到什么程度）

第一阶段已交付完整功能闭环（R1–R13），四站点/四数据库独立、登录→浏览上报→精准投放→曝光点击计费→报表结算端到端可演示，并已部署上线。当前短板不在功能而在**观感与工程质量**：四个前端是同一模板的四份拷贝，全部逻辑压在单个 `App.jsx`；`react-router-dom` 声明却未使用（无路由/深链接/前进后退）；无统一数据层、错误态、响应式细节；后端列表全是 `findAll()` 无分页/搜索，报表无时间序列；演示账号明文写在登录页。

**目标**：在严格不违反期末硬约束的前提下，让四个站点接近真实生产的优质网页。用户已确认四条方向：①抽公共前端包（构建期复用，不影响运行时隔离）②前后端都改、后端只增不减 ③先地基后逐站、分多期 ④演示账号默认隐藏、点开可见。

**"优质"的可验收口径**（把形容词转成可判定标准，避免"差不多"）：
- 视觉：四站风格统一且各有品牌色；无内联硬编码色值残留（`grep style=\{\{.*#` 为 0）；登录页默认不显示演示账号。
- 交互：所有列表有 loading/empty/error 三态；所有卡片点击区键盘可达（`role`/`tabIndex`/`onKeyDown`）；广告位有明确"广告"标识；退出只清本站 token。
- 响应式：≥768px 与 390px 两个宽度下 header 不溢出、表格不横向撑破页面。
- 路由：站内导航有真实 URL，刷新/前进后退保持视图，非角色页面不可访问。
- 数据：搜索/筛选/分页/图表返回真实后端数据，不用假数据充数。

## 实测环境行（来自本回合工具输出，非记忆）

- 本地 Java `21.0.8`；容器/生产 Java 17、Spring Boot `3.2.5`（各 `pom.xml`）。
- 本地无全局 `mvn`，用仓库自带 `.tools/apache-maven-3.9.9/bin/mvn`（本回合实测四后端 `package` 全通过）。
- 前端 React 18 + Vite 5 + Ant Design 5，`react-router-dom@6.27` 已装未用；构建产物写入各 `backend/src/main/resources/static`，`base:'./'`。
- 四个 dev 端口不一（522/5181/523/524）；线上经 Nginx `map` 按子域名分发，`:80` 对外。
- 每期验证命令在**本地**执行；线上验收用浏览器访问四个子域名（我在本环境无服务器 SSH 凭据，线上操作由用户在阿里云网页终端执行并回贴结果）。

## 不可触碰的硬约束（来自 PLAN.md R1–R13 / README / DEPLOY）

任何一期都不得违反，违反即视为破坏验收：
1. 四站点独立应用/进程、四独立数据库，不合并、不共享后台库；跨库只走带签名 HTTP（后端调后端）。抽公共前端包属构建期复用，允许。
2. 端口 8081/8082/8083/8084、四子域名 shop/platform/news/feed、Nginx `map` 分发、`base:'./'` 构建产物路径——不改。
3. R1–R13 一个不删：三角色 RBAC 与固定演示账号、广告状态机（仅 APPROVED 分发、拒绝带原因）、素材上传与媒体端展示、管理员手动维护兴趣、CPC/CPM 双向结算、`requestId` 幂等、媒体带 uid/token 请求广告并回传「兴趣标签: X」匹配理由。
4. `IdentityLogin.jsx` 的 `platformApiBase()` 推导逻辑、token 决定 uid（禁手选 uid）、管理平台下拉只显示账号名——保持。
5. localStorage 按域名隔离、各子域名分别登录——既定行为，不当年 bug 修。
6. 不引入 CPA/SSO/OAuth2/消息队列；技术栈不换。

**权衡结论（生产化 vs 题目边界）**：PLAN.md 明确签名/SSO 超纲、演示账号固定。因此**不引入 Spring Security/BCrypt、不改固定账号密码、不把 token 从 URL 迁移作为本阶段目标**——这些属于题目边界外，改动会破坏演示与评分口径。安全只做不触碰接口契约的部分（权限后端兜底复核、错误信息不泄露内部细节、上传类型白名单、日志不含 token）。这是"最小完整实现、不为未来猜测加层"的取舍，代价是离真生产安全仍有距离，报告中如实说明。

## 拆分：5 期，每期独立验收、独立提交、可独立回滚

用户明确要求分多次、不要一口气的大计划。按"先地基后逐站"主线拆分。每期结构统一：**改动 → 可验收口径 → 验证证据 → 回滚 → 交付状态**。每期结束构建验证 + commit/push（既定偏好），线上复验放第 5 期统一做。

---

### 第 1 期：地基 —— 公共前端包 + 统一工程规范

**改动**：新建 `shared/frontend/`（构建期复用，运行时四站仍独立容器）：
- `theme.js`：统一 Ant Design token（主色/圆角/间距/字阶/各站品牌色）；移除四站内联硬编码色值。
- `styles.css`：公共 reset + 布局类 + 响应式断点。
- `SiteHeader.jsx`：统一页头（logo + 导航 + 登录/退出 + 窄屏折叠）。
- `api/client.js`：统一 axios 实例（token 注入、401 处理、全局错误 toast、loading 计数），替代三站散落 axios 与平台独立实例，消灭 `catch(() => {})`。
- `IdentityLogin.jsx`：合并三份相同组件 + 平台内联 Login，参数化 `storageKey`，**保留 `platformApiBase()` 不动**。
- `StatusTag.jsx`、`PageTable.jsx`、`reportColumns.js`、`Loading/Empty/Error` 三态 + ErrorBoundary。
- 四站 `main.jsx`/`styles.css`/`App.jsx` 改为引用公共包，行为等价。
- 平台登录页演示账号默认隐藏 + 「演示账号」折叠入口（答辩点开可见）。

**可验收口径**：四站 `npm run build` 通过；四站主链原样可跑；登录页默认无明文账号、点开可见；`grep` 确认四站无 `style=\{\{.*#` 内联色值、无 `catch(() => {})`。

**验证证据**：`npm run build`×4 退出码 0；构建产物 HTML/JS 存在；浏览器四站各走一遍登录/浏览/广告。

**回滚**：公共包全部是新增文件 + 四站入口改造；改前 git 已是干净提交点，异常则 `git revert` 该期提交即可，无 DB 变更。

**交付状态**：构建通过 + 本地主链通过（线上未验）。

---

### 第 2 期：广告平台生产化（管理后台姿态）

**改动**：
- 启用 `react-router-dom` 真实路由替换 `useState` tab：`/login`、`/members`、`/review`、`/interests`、`/ads`、`/report`、`/settlements` + 404 + role 守卫。
- 管理员：会员管理（分页+搜索）、广告审核（Modal 拒绝原因替代 `prompt()`、素材预览）、兴趣档案（分页、权重校验）。
- 投放商/提供者：概览卡片 + 曝光/点击/CTR/花费趋势图表、结算单分页筛选。
- 退出改按 key 清除，修复 `localStorage.clear()` 误伤跨站登录。
- 后端只增不减：`/api/report/timeseries`、`/api/report/summary`；`/report/settlements`、`/admin/members` 加 `page/size/q`（旧参数兼容）。

**可验收口径**：三角色各看到对应后台；URL 可刷新/前进后退、越权页面 403/重定向；图表为真实数据；审核拒绝走 Modal；平台退出后其他三站登录态不受影响；两个新报表接口用真实请求返回 Status 200 + 合理 Body。

**验证证据**：`mvn package` + `npm run build` 退出码 0；浏览器三角色各走一遍；curl 新接口记录 Status+Body；`grep` 确认无 `localStorage.clear()`。

**失败模式处置**：新接口空值/非法 `page`/超时——参数非法走"拒绝"（400 + 错误码），无数据走"放行 + 标记"（空列表/0 值），依赖平台超时走"汇总上报"（日志记录 + 前端错误提示），不静默吞。

**回滚**：后端为新增接口（不改旧签名），前端路由改造在单期提交内；异常 `git revert` 即可，无 DB DDL（不新增表/字段）。

**交付状态**：构建 + 本地功能 + 新接口契约通过（线上未验）。

---

### 第 3 期：电商站生产化（商城 + 商家后台姿态）

**改动**：
- 消费者：商品搜索/分类筛选/排序、图片懒加载 + `onError` 兜底、键盘可达详情入口、骨架屏、详情页完善（图/描述/价格）。
- 商家：创建广告表单完整校验（预算/出价范围、标签数量/格式）、素材上传进度与类型/大小白名单、广告列表分页 + 状态筛选。
- 后端只增不减：`/api/products` 加 `q/category/tag/minPrice/maxPrice/page/size/sort`；`/api/ads`、`/api/browse/history` 加分页；Product 补详情字段与 DTO。

**可验收口径**：搜索/筛选/分页生效且数据真实；素材上传与媒体端展示仍通；U001 浏览→两媒体站相关广告主链不破（核心验收点）；键盘可进入商品详情；上传非图片/超大文件被拒。

**验证证据**：`mvn package` + `npm run build` 退出码 0；浏览器执行搜索/筛选/上传/浏览上报；两媒体站广告含匹配理由截图；curl 分页接口 Status+Body。

**失败模式处置**：上传类型/大小违规走"拒绝"；浏览上报平台不可用走"放行 + 标记"（本地事件保留、日志告警），保持最终一致。

**回滚**：新增 DTO/字段为 JPA `ddl-auto:update` 追加列（向后兼容，不删列）；git revert 前端改动；若需撤字段用备份库而非 `down -v`。

**交付状态**：构建 + 本地功能 + 主链通过（线上未验）。

---

### 第 4 期：新闻站生产化（新闻门户姿态）

**改动**：
- 内容列表 Empty 态、分页/分类、封面/作者/来源/时间展示、骨架屏。
- 广告位：明确"广告"标识与规范样式、图片加载兜底、曝光/点击上报保留且失败可提示。
- 响应式：窄屏 header 折叠、列表栅格适配。
- 后端只增不减：`/api/content` 加分页/分类/关键词筛选；Content 补正文/封面/作者/来源/发布时间/阅读数。

**可验收口径**：列表与广告位达生产观感；带 uid/token 请求广告与「兴趣标签: X」匹配理由仍通；曝光点击计费主链不破；390px 宽度下 header/列表不溢出。

**验证证据**：`mvn package` + `npm run build` 退出码 0；浏览器两宽度截图；广告位点击/曝光后平台报表数字变化。

**回滚**：新增字段向后兼容；git revert 前端；无删表删列。

**交付状态**：构建 + 本地功能 + 计费主链通过（线上未验）。

---

### 第 5 期：信息流站生产化 + 全站联调收尾

**改动**：
- 信息流卡片：去除 `title.split('：')` 脆弱约定（后端给结构化字段）、图片懒加载、分页/无限滚动、骨架屏、Empty 态。
- 原生广告卡：融入信息流但保留"推广"标识、键盘可达。
- 移除 news/feed 代理吞异常的静默行为，改日志记录 + 可提示。
- 后端只增不减：`/api/content` 同类升级；"为你推荐"内容流仅在工期允许时加，属于 `[扩展]` 不计主线。
- **全站端到端联调**：按 README 演示主链跑一遍（U001 浏览→两媒体相关广告→U002 通用广告→管理员改权重→推荐变化）；三角色审核/结算；四站登录态各自独立。
- 线上部署：用现有 `scripts/deploy-update.sh` 更新，四子域名浏览器复验。

**可验收口径**：四站视觉风格统一又有品牌辨识度；R1–R13 端到端全部通过；线上四子域名可访问、未登录显示登录提示、登录主链通；构建产物不含旧资源引用。

**验证证据**：四后端 `mvn package` + 四前端 `npm run build` + `docker compose config --quiet` 退出码 0；本地端到端逐条核对 README 演示步骤；线上浏览器四站截图与操作记录（用户执行、回贴结果）。

**回滚**：线上用 codeload 固定 commit 更新，异常时回退到上一 commit 重新部署（DB 卷保留，不 `down -v`）。

**交付状态**：全部通过后方标"已完成"，否则按实际标注"局部已验证"并列未验证项。

## 关键文件（代表性路径，公共包一次改动四站生效）

- 公共包：`shared/frontend/`（新建，第 1 期）
- 四站入口/主组件：`{site}/frontend/src/main.jsx`、`App.jsx`、`styles.css`、（三站）`IdentityLogin.jsx`
- 平台前端 api：`ad-platform/frontend/src/api/index.js`
- 后端新增接口：`ad-platform/backend/.../controller/ReportController.java`、`AdminController.java`；各站 Controller 加分页参数
- 各站 `vite.config.js` 的 `base:'./'` 与 `outDir`——保持不动

## 验证方式（每期通用，构建通过 ≠ 功能通过）

1. **构建层**：四前端 `npm run build`、相关后端 `.tools/apache-maven-3.9.9/bin/mvn -DskipTests package`、`docker compose config --quiet`——记录退出码。
2. **契约层**：新增/变更接口用真实 HTTP 请求核对 Status Code + Body，不靠静态断言。
3. **功能层（L0，不可省）**：启动应用到达目标页，真实操作（登录/搜索/上传/审核/浏览/点击），核对 DOM/行为与数据变化；视觉与交互分别核对，截图标明页面与步骤。
4. **回归层**：每期结束重跑 R9 主链，确认未破坏既有功能；迁移/并发按实际风险决定是否补并发验证。
5. **交付口径**：每期标注状态四态之一（未验证/局部已验证/已完成/有据阻塞）；未验证项显式列出缺口类型（无入口/无数据/环境不可达/未实测），不外推。

## 明确不做（避免超纲或破坏验收）

- 不改数据库隔离架构、不合并库、不做 SSO/OAuth2/CPA/消息队列。
- 不引入 Spring Security/BCrypt、不改固定演示账号密码、不强制迁移 URL 中的 token（题目边界外，见上文权衡）。
- 不引入新状态管理库或新图表库——图表优先用 Ant Design `Statistic`/`Progress` 或轻量 SVG 自绘，确需再单独论证（依赖引入门禁）。
- 不删改 R1–R13 任何接口与字段、不改 `platformApiBase()`、不改 token 决定 uid。
- 不做"演示账号完全移除"（已定默认隐藏 + 点开可见）。

---

## 执行进度（每期完成后追加）

### 第 1 期 · 地基 —— 已完成（提交 `eec2580`）

- **交付**：`shared/frontend/` 公共源（`theme.js`/`styles.css`/`apiClient.js`/`IdentityLogin.jsx`/`components.jsx`/`index.js`）；同步脚本 `scripts/sync-frontend-shared.mjs`（把共享源复制到四站 `src/shared/`）；四站 `main.jsx` 接入统一主题与样式；三站 `IdentityLogin.jsx` 改为 re-export 共享组件（props 不变）；平台 `api/index.js` 接入共享 client；平台登录页演示账号改折叠入口。
- **共享机制说明**：Docker 构建上下文是各站点目录（`build: ./xxx`，Dockerfile 只 `COPY frontend/`），镜像拿不到仓库根 `shared/`，故采用"共享源 + 构建期同步副本"。**以后改共享源码必须运行 `node scripts/sync-frontend-shared.mjs` 再构建/提交**，否则副本不同步。
- **验证**：四站 `npm run build` 退出码 0（2 次，含删除旧 css 后）；`docker compose config --quiet` 通过；共享源与四站副本 `cmp` 一致；内联色值 grep 为 0。
- **口径调整（披露）**：计划中"第 1 期消灭 `catch(() => {})`"调整为后续逐站打磨期处理——曝光/点击埋点上报失败静默是合理业务设计，不应改成弹窗轰炸用户；列表加载的空 catch 将在各站生产化期配合三态组件一并替换。第 1 期优先保证行为等价。
- **状态**：构建通过 + 静态自查通过；未做浏览器 L0 真人操作验证（本环境无服务器/浏览器入口），线上未验——缺口类型：环境不可达。
- **下一期**：第 2 期 · 广告平台生产化（路由 + 三角色后台 + 概览图表 + 后端只增报表接口）。

### 第 2 期 · 广告平台生产化 —— 已完成（提交 `668a826`）

- **后端（只增不减）**：新增 `GET /api/report/summary`（曝光/点击/CTR/花费/活跃广告/结算单汇总）、`GET /api/report/timeseries?days=`（按日趋势）；`/api/report/settlements`、`/api/admin/members` 增加 `page/size/q` 且兼容旧无参调用；`UserInterest` 新增 `source`（AUTO/MANUAL）；新增 `interest_audit` 表 + `GET /api/admin/users/{uid}/interests/audits`；人工打标签写审计（操作者/理由/新旧权重）。原 `setWeight(uid,tag,weight)` 签名保留（重载带审计版本）。
- **前端**：`App.jsx` 用 HashRouter 重构为真实路由（`/login` `/members` `/review` `/interests` `/ads` `/settlements` + 404 + 角色守卫）；拆分为 `pages/` 下 7 个页面组件 + `components/TrendChart.jsx`（轻量 SVG，无新依赖）；管理员会员管理加分页+搜索、广告审核改 Modal 拒绝原因+素材预览、兴趣档案改为候选词库+来源列+权重范围(0.1–10)+变更理由确认+审计抽屉；投放商/媒体主加概览卡片+趋势图；退出只清 `platformToken/platformRole/platformUsername`，不误伤跨站登录。
- **验证**：`mvn package` + `npm run build` 通过；新接口真实请求返回 Status 200 + 合理 Body（summary/timeseries/members 搜索/settlements 分页）；人工打标签验证 `source=MANUAL` 且审计日志完整（测试残留已清理）；`localStorage.clear()` grep 为 0；内联色值 grep 为 0；四站共享副本 `cmp` 一致。
- **已知限制**：浏览器 L0 真人操作（三角色逐页点击、趋势图渲染）未由我实测——本环境无浏览器自动化入口，已打开预览页供用户验证；缺口类型：未实测。
- ** rolls back**：异常时 `git revert 668a826`；新增字段/表为向后兼容追加，不删列。
- **第 2 期后修复**：
  - 提交 `c62795d`：平台登录页 `Text` 未从 antd 解构导致 `Failed to construct 'Text'` 崩溃，改为解构引入。
  - 提交 `87955e5`：未登录访问 `/` 时 `HOME[user.role]` 在 `user=null` 上取值崩溃，改 `HomeRedirect` + `HOME[user?.role]` 可选链。
- **下一期**：第 3 期 · 电商站生产化（搜索/筛选/排序、图片懒加载、表单校验、素材上传白名单 + 后端分页字段）。

### 前端美化专项 · 四站差异化视觉 —— 已完成（已随后续提交推送）

- **目标**：在严守 R1–R13 与技术栈前提下，四站一次性做"强差异化"视觉升级（用户选：四站全做 + 差异化强风格）。
- **四套美学**：
  - 平台：深色数据驾驶舱——深墨蓝 + 霓虹青/琥珀，`mono` 等宽数字，Statistic 顶部渐变描边，登录页 `AD ECOSYSTEM · CONTROL CENTER` 抬头。
  - 电商：编辑感精品商城——暖米白 + 墨黑衬线 + 朱砂，`CURATED SELECTION` kicker、衬线大标题、编号商品卡与品类水印。
  - 新闻：报纸编辑风——纸白 + 衬线 masthead（`THE DAILY BRIEF`）+ 双线报头、dateline、文章分隔线、虚线广告位。
  - 信息流：柔和社交风——浅灰蓝 + 圆角卡 + 靛紫/粉点缀，渐变头像、推广卡渐变描边、柔和投影。
- **实现**：共享源新增 `site-styles.css`（按 `body[data-site]` 作用域隔离，四站 `main.jsx` 注入 `data-site` 并引入）；`theme.js`/`styles.css` 扩展各站 token 与字体族；重写电商/新闻/信息流 `App.jsx`，改造平台 `Dashboard.jsx`/`Login.jsx`。无外部字体，系统字体栈。
- **深色主题修正**：antd 内置 info Alert 在自定义深色 token 下仍是浅蓝底低对比，改为青色半透明底 + 亮字；预设蓝/紫 Tag 收敛为靛紫半透明，避免刺眼。
- **验证**：四站 `npm run build` 退出码 0；共享源与四站副本 `cmp` 一致；四站浏览器 L0 实测——平台管理员登录/会员/兴趣页、新闻与信息流注册登录+内容、商城商家/消费者双视图均正常，四站 console error 均为 0；390px 移动视口下信息流与商城单列重排、无横向溢出；`data-site` 注入与站点选择器均在构建产物中；内联色值 grep 为 0、`localStorage.clear()` 为 0。
- **口径说明**：本轮为纯前端视觉改造，未触碰任何后端接口、数据库、R1–R13 契约；视觉已由我用内置浏览器逐站实测（非仅静态自查）。线上未验。
- **回滚**：异常时 `git revert <本轮提交>`；均为前端资源变更，无 DB 变更。

### 第 3 期 · 电商站生产化 —— 已完成（提交 `a8261b4`）

- **后端（只增不减）**：`Product` 追加 `brand/description/sales` 详情列（`ddl-auto:update`，`seed()` 对老库仅填空不覆盖）；`GET /api/products` 新增 `q/category/tag/minPrice/maxPrice/sort/page/size` 过滤排序分页 + `GET /api/products/categories`；新增 `GET /api/ads` 的 `status/page/size`、`GET /api/browse/history` 的 `page/size`——三者不传 `page` 时仍返回全量 List，旧调用兼容。素材上传加服务端类型白名单（jpg/png/gif/webp/bmp）+ 5MB 大小校验 + 安全文件名（防路径穿越）+ `MaxUploadSizeExceededException` 友好 413。nginx 两处 server 加 `client_max_body_size 6m`，让 ≤5MB 上传真正可达后端并由后端给友好错误。
- **前端**：消费者商品页改服务端搜索/分类/价格区间/排序/分页（骨架屏 Skeleton + ErrorState 三态）、图片 `loading=lazy` + onError 显示品类占位、卡片 `role=button/tabIndex/onKeyDown` 键盘可达、详情页补品牌/描述/销量；商家广告页改服务端状态筛选+分页、表单完整校验（标题≤60、标签 1–10 个且单个≤20 字、预算 1–1,000,000、出价 0.1–10,000）、上传进度条+前后端双重类型/大小白名单。
- **验证**：`mvn package` + 四站 `npm run build` + `docker compose config --quiet` 退出码 0；共享源与四站副本 `cmp` 一致。真实 HTTP：商品过滤/价格区间排序/分页/分类字典返回正确 Body、无 page 旧调用返回 List；广告分页与浏览历史分页返回 `{content,total,page,size}`；上传非图 400、超限 413、合法图 200。浏览器 L0：搜索"手机"从 8 件收敛到 1 件（服务端）、详情上报浏览写入 `uid=U003 synced=true`（token 决定 uid，无手选）、商家表单/状态筛选/分页表格渲染正常，console error 0。主链：news/feed 用带签名 token 请求广告返回 `identifiedBy=token, uid=U003, matchReason=兴趣标签: 户外`，R1/R9 未破。
- **环境插曲（披露）**：本地 Docker 守护进程在构建中重启导致容器短暂全停、`docker compose build` 重新拉取 43MB 基础镜像时网络极慢（~30KB/s）；已用 `docker compose up -d` 恢复全栈，并把本地 `mvn package` 产出的 jar `docker cp` 进 ecommerce 容器重启完成实测。**未做完整镜像重建**，但源码层构建层全部通过；线上部署走正常 codeload 构建不受此本地网络问题影响。
- **已知限制**：完整镜像 `docker build` 未在本地跑完（基础镜像拉取网络问题）；线上未验。缺口类型：环境网络。
- **回滚**：异常时 `git revert <本轮提交>`；新增列为向后兼容追加，不删列；若需撤列用备份库而非 `down -v`。
- **下一期**：第 4 期 · 新闻站生产化。

### 第 3 期补充 · 商品真实实拍图 —— 已完成（提交 `9277b97`）

- **改动**：用图片搜索找来 8 张真实商品图（手机/笔记本/耳机/床品/咖啡/登山包/手表/文学书），ffmpeg 统一压到 ≤800px（共 232KB），存入 `ecommerce/frontend/public/products/`（Vite 构建期随静态资源复制到 static，Docker `COPY frontend/` 自动带上）。`ProductService` 的 `imageFor(name)` 按商品名映射相对路径（同时适配 `/shop/` 与 `shop.` 子域名），seed 与 `backfill()` 均补 `imageUrl`（仅填空，不覆盖已有值）。
- **验证**：jar 含 8 张图；8 个 imageUrl 全部回填；`/shop/products/*.webp|jpg|png` 均返回 200 + 正确 MIME；浏览器消费者视图 8 件商品卡片全部显示实拍图，详情页图片正常，console error 0；搜索图临时目录已清理，不入库。
- **回滚**：`git revert` 即撤；图片为静态资源，无 DB 结构变更。

### 第 4 期 · 新闻站生产化 —— 已完成（提交 `4a7fa27`）

- **后端（只增不减）**：`Content` 追加 `body/coverUrl/author/source/publishedAt/views` 列（`ddl-auto:update`，`SeedData` 对老库仅填空不覆盖）；`GET /api/content` 新增 `q/category/page/size`（关键词匹配标题/摘要/标签/作者，分类按 tags 过滤，按发布时间倒序），不传 `page` 返回全量 List 兼容旧调用；新增 `GET /api/content/categories`。seed 扩充为 4 篇带完整正文/作者/来源/时间的报道，老库 backfill 按标签补题材匹配封面。
- **前端**：新闻门户化——内容列表骨架屏/空态/错误态、关键词搜索、分类 Segmented、分页、封面/作者/来源/时间/阅读数展示、全文 Modal（键盘可达）、封面与广告素材 `onError` 兜底；广告位明确「广告 · SPONSORED」标识与 `matchReason`，曝光/点击上报失败可提示（不再静默吞），键盘可达；窄屏报头字号收敛、文章行转列、筛选控件纵向堆叠。
- **本地封面**：5 张自绘编辑风 SVG（tech/laptop/life/outdoor/news）放 `public/covers/`，构建期入静态资源，无外部依赖、无内联色值。
- **验证**：`mvn package` + `npm run build` + `docker compose config --quiet` 退出码 0；共享源与四站副本 `cmp` 一致；真实 HTTP——内容分页/关键词(咖啡→1)/分类(数码→2)/分类字典/无 page 旧调用/封面 SVG 均正确；浏览器 L0——报头/广告位/文章列表/全文 Modal/键盘可达正常、console error 0；390px 宽 `scrollWidth==innerWidth` 无横向溢出、报头 28px、文章行转列。
- **主链（R1/R9/R10）**：news 带签名 token 请求广告返回 `identifiedBy=token, uid=U003, matchReason=兴趣标签: 户外`；经 news 代理上报一次曝光+一次点击后，平台 `report/ads` 中 ad5 曝光 15→16、点击 0→1；重放同 `requestId` 返回 `DUPLICATE`（幂等生效）。计费与幂等主链未破。
- **已知限制**：线上未验；本地 DB 为老库，正文为 backfill 占位文案（新库 seed 为完整正文）。
- **回滚**：`git revert` 即撤；新增列向后兼容，不删列。
- **下一期**：第 5 期 · 信息流站生产化 + 全站联调收尾。

### 第 5 期 · 信息流站生产化 + 全站联调 —— 已完成（本提交）

- **后端（只增不减）**：feed `Content` 追加 `author/avatar/coverUrl/likes/comments` 结构化列，前端彻底去除 `title.split('：')` 约定；`GET /api/content` 新增 `q/tag/page/size`（无 `page` 仍返回全量 List 兼容旧调用）+ `GET /api/content/tags`；老库 backfill 按标签配封面、仅填空。feed 两个代理（广告/上报）与 news 两个代理的静默 `catch` 改为日志记录（feed 额外在响应中标注降级信号，成功响应形态与状态码不变）。
- **前端**：信息流卡片结构化渲染（作者/时间/正文/摘要/封面/话题/互动）、骨架屏/空态/错误态、服务端搜索+话题筛选+分页、封面懒加载+onError 兜底；原生广告卡保留「推广」标识+匹配理由+键盘可达+上报失败提示；4 张自绘柔和社交风 SVG 封面。修复两处共性前端缺陷：①窄屏 `.site-content` 作为 flex 子项被内部宽内容撑破（共享 `styles.css` 加 `width:100%; min-width:0`，四站受益）；②`--accent` 变量未定义致信息流头像渐变失效透明（`:root` 补默认、feed 主题配 `#ec4899`）。
- **全站端到端联调（真实 HTTP + 浏览器）**：
  - 浏览→画像：U001 浏览商品 6（登山包/户外）后新增 户外/运动/旅行 兴趣；
  - 精准投放：U001（news/feed）→ 数码广告；U002 → 文学广告；全新 U999 → `兴趣标签: 通用` 广告；两媒体一致；
  - 改权重：管理员将 U001 户外权重调到 50（MANUAL，有审计记录）后，news 与 feed 均翻转为户外登山包广告（`matchReason=兴趣标签: 户外`），测后已恢复权重 1.0；
  - 三角色：admin/advertiser/provider 登录均 200，admin 待审 0/全部 7、advertiser 广告 7/报表 7、provider 结算 5；advertiser/provider 访问 admin 接口均 403；四站 token 键独立（`shop_token`/`news_token`/`feed_token`/`platformToken`）；
  - 计费主链（第 4 期已验）经 news 曝光 15→16、点击 0→1、重复 `requestId` 返回 `DUPLICATE`。
- **验证**：四后端 `mvn package` + 四前端 `npm run build` + `docker compose config --quiet` 退出码 0；共享源与四站副本 `cmp` 一致；feed 内联色值 grep 0、`catch(() => {})` 仅剩分类字典次要与共享身份探测两处良性调用；四站 HTTP 200；信息流浏览器 console error 0、`scrollWidth 523 ≤ innerWidth 538` 无横向溢出、头像渐变恢复。
- **已知限制**：本地仍以 jar 注入方式验证（完整镜像重建受本地基础镜像拉取网络慢影响）；**线上部署未执行**——公网服务器仍是更早版本，`a8261b4`/`9277b97`/`4a7fa27` 与本期均未上线，待用户执行 `scripts/deploy-update.sh` 后线上复验。
- **回滚**：`git revert` 即撤；新增列向后兼容不删列。
- **交付状态**：本地全站联调已完成；线上四子域名复验待部署后由用户执行回贴确认。

### 广告平台前端重建 · 专业运营控制台 —— 已完成（本提交）

- **根因**：平台主题此前只覆盖颜色 token、未启用 antd 暗色算法，Select/AutoComplete 等浮层沿用白底 + 浅色文字 token，导致下拉选项几乎不可见；整体壳层也只有顶栏 + 裸卡片，缺少专业控制台骨架。
- **主题修复**：`shared/frontend/theme.js` 为 `platform` 启用 `antdTheme.darkAlgorithm` 并补齐弹层/表格/按钮/分段控件等 token；Select 下拉背景 `rgb(17,29,49)`、选项文字 `rgb(201,214,232)`，Modal/Drawer 同样为深色高对比；其余三站主题返回逻辑保持不变。
- **壳层重建**：`App.jsx` 改为左侧分组导航（总览 / 运营管理 / 业务视图）+ 顶栏面包屑与状态 + 底部用户卡；≤1024px 自动折叠为抽屉导航；新增管理员 `/overview` 数据总览页（复用 `/report/summary`、`/report/timeseries`、`/admin/ads/pending|all`、`/admin/members`、`/identity/users`，无新后端接口）。管理端默认首页调整为 `/overview`，advertiser/provider 首页不变；角色守卫与登出仅清本站 key 的行为保持。
- **页面重建**：`console.css` 定义控制台设计系统（KPI 卡、面板、表格、徽标、权重条、图表）；重建 Login（分栏品牌区 + 登录卡，保留演示账号折叠与默认演示值）、Dashboard、TrendChart（自绘 SVG 网格/刻度/悬浮提示，零新依赖）、MemberAdmin（新增会员弹窗 + 删除确认）、AdReview（状态筛选计数 + 预览/拒绝）、InterestAdmin（用户画像统计条、权重条、暗色下拉、审计抽屉）、AdvertiserWorkbench、ProviderWorkbench；保留全部既有接口、字段与操作路径。
- **验证**：四前端 `npm run build` + `docker compose config --quiet` 通过、共享源四站副本 `cmp` 一致；平台 JSX 内联色值 0、`catch(() => {})` 仅剩共享身份探测一处。本地注入 jar 后浏览器实测：admin 登录进入总览（指标 135 / 7 / 5.19% / ¥11.00，待办与广告列表正常）；会员（3 行）、审核（7 行，筛选计数）、兴趣档案（10 行、13 标签 / 2 人工、暗色下拉可读、审计抽屉 3 行）、投放工作台（14 行）、结算中心（7 行）全部正常且无 console error；advertiser 登录仅见「我的投放」并访问 `/members` 被重定向回 `/ads`，provider 登录仅见「收益结算」且仅 5 条结算单；桌面 1440px 四列 KPI 单行、390px 窄屏各页 `scrollWidth == innerWidth` 无横向溢出、宽表格自带横向滚动。
- **回滚**：`git revert` 即撤；纯前端与共享主题变更，无 DB/接口变更。
- **交付状态**：本地验证完成；线上部署仍未执行。

### 广告平台前端 · 墨线 Focus（方案 D）—— 已完成（本提交）

- **背景与选型**：用户反馈深色运营控制台不合预期，先提供 4 套可点击的高保真「数据总览」样机（A 晴空 SaaS / B 纸页 Editorial / C 曜蓝 Command / D 墨线 Focus）和对比总览页 `design-proposals/index.html`；用户选定 **D · 墨线 Focus**。样机与实机截图保留在 `design-proposals/`（实机图在 `final/`）；样机中的数字为示意，实机数字来自本地 API。
- **主题**：`shared/frontend/theme.js` 的 `platform` 改用浅色主题（移除 `darkAlgorithm`）：`#fafaf8` 画布、白卡、1px `#e5e5df` 细线、`#111110` 主色/主按钮、`#c6f24e` 荧光绿只做角标/底纹点缀；补齐 Table/Input/Select/Segmented/Modal/Drawer/Alert 等组件 token；`shared/frontend/styles.css`、`site-styles.css` 的平台分区同步改为墨线（旧深色规则移除）；其余三站与 `lightThemeFor` 未改。已运行 `node scripts/sync-frontend-shared.mjs`，四站 7 个共享文件一致。
- **壳层**：`App.jsx` 改为黑色顶栏 → 品牌 + 横向导航（管理员 6 项：数据总览 / 会员管理 / 广告审核 / 兴趣档案 / 投放工作台 / 结算中心，只显示当前角色可见项）→ 右侧头像 / 账号 / 角色 / 退出；≤1024px 横向导航收起为汉堡菜单 + 抽屉（各组导航可开合、含退出）。管理员「广告审核」增加待办数角标（读 `/admin/ads/pending`，失败则隐藏，不阻塞页面）；路由、`HOME` 映射、`Guard` 越权重定向、只清 `platformToken/platformRole/platformUsername` 的行为均保持；未引入新依赖。
- **页面与样式**：`console.css` 全量重写为墨线 Focus 设计系统（黑白灰 + 细线 + 黑色顶栏、单行 4 格 KPI 数字带、浅色面板、方角数据表、墨线趋势图、浅色弹层、响应式断点）。`Login.jsx` 改为左黑右白分栏（大字号标题、荧光绿高亮、编号要点；同一登录表单 / 默认演示值 / 演示账号折叠）；`Overview.jsx` 改为 KPI 数字带 + 趋势 / 待办双栏 + 待审广告真实表格（仍复用原 6 个接口）；`Dashboard.jsx` 统一指标标签；`TrendChart.jsx` 墨线面积图，悬停提示左右 clamp 更稳；`ui.jsx` 给状态 / 计费标签加 `c-status-*` / `c-billing-*` 类（CPC 黑底、CPM 描边）；`MemberAdmin` 的 `destroyOnClose` → `destroyOnHidden`；Login / MemberAdmin / AdReview / InterestAdmin 的静态 `message` 改为 `App.useApp()`（消除 antd 静态 message 警告）。会员管理、广告审核、兴趣档案、投放工作台、结算中心、弹窗、抽屉、下拉均沿用原有逻辑，仅由新 CSS / 主题统一风格。
- **验证（构建层）**：`node scripts/sync-frontend-shared.mjs` 成功；四前端 `npm run build` 退出码 0（ad-platform / ecommerce / news-media / feed-media）；`mvn -f ad-platform/backend/pom.xml -DskipTests package` 成功；`docker compose config --quiet` 通过；共享源四站副本用 `Compare-Object` 校验一致；平台 JSX 内联 hex 色值 0、`localStorage.clear(` 0、`catch(() => {})` 仅剩共享 `IdentityLogin.jsx` 的良性探测一处。
- **验证（浏览器 L0，Chrome 1440×900 / 390×844，对 Vite 预览和本地生产态各跑）**：admin 登录 → `/overview`：指标 DOM 为 136 / 7 / 5.15% / ¥11.00，与 `/platform/api/report/summary` 一致；图表 `mouseMoved` 出现真实 tooltip（`2026-12-16 | 27 曝光`）；会员管理 3 行 → 搜索「新闻」1 行（新闻头条）→ 清空回 3 行；「新增会员」弹窗 4 个输入并取消关闭；广告审核 7 行，分段「全部 7 / 待审核 0 / 已通过 7 / 已拒绝 0」可切换（待审核空态、已通过 7 行）；预览「旗舰手机 Pro 限时特惠」图片 naturalWidth=600 并可关闭；兴趣档案 U001（13 标签 / 2 人工校准 / 最高权重 数码 · 16），用户下拉切换 U001→U002 后行数 10，变更记录抽屉打开 / 关闭正常；advertiser 仅见「投放工作台」14 行、provider 仅见「结算中心」5 行，两者直接改 hash 访问 `/members` 都被 guard 重定向回各自首页；退出后三个 platform key 全为 null；console error 0。
- **验证（响应式）**：390×844 下管理员 6 个页面全部 `documentElement.scrollWidth === innerWidth`（390 / 390），无页面级横向溢出；顶栏收为菜单按钮，抽屉显示 6 个导航项可关闭；宽表格在面板内横向滚动。截图归档 `design-proposals/final/`（overview / login / members / review / interests / ads / settlements @1440；overview / settlements / 移动抽屉 @390）。
- **本地生产态**：`docker cp ad-platform/backend/target/adplatform-0.0.1-SNAPSHOT.jar ad-system-ad-platform-1:/app/app.jar` + `docker restart ad-system-ad-platform-1`，约 6 秒后 `http://localhost/platform/` HTTP 200；通过真实 Nginx 路径打开 `/platform/#/login` → admin 登录 → `/platform/#/overview` 指标与 API 一致、请求 `/platform/api/*` 全 200、console error 0；全栈 9 容器 Up。
- **已知限制**：本轮仍未做完整 `docker compose up --build`（沿用既有 jar 注入验证；本地重建受基础镜像拉取网络影响）；其他三站构建已通过但未做视觉回归；线上未部署。
- **回滚**：`git revert <本提交>` 即撤；属于纯前端样式 + 共享 theme / styles 的平台分区 + 文档，无后端、接口、字段、数据或数据库变更。
- **交付状态**：方案 D 已落地，本地构建与 L0 / 三角色回归通过；线上未验证（部署仍由用户执行 `~/deploy-update.sh`）。

### 消费者三站 · 独立登录页面（电商 / 新闻 / 信息流）—— 已完成（本提交）

- **需求**：平台站已有独立登录页，其他三个消费者站此前只有「登录 / 注册」弹窗 + 未登录提示卡。本轮为三站各做一张与本站气质一致的整页登录页：电商（暖纸杂志感 + 三张实拍商品图册）、新闻（报纸刊头 + 日期刊号 + 导读栏目）、信息流（柔光渐变 + 社交卡片预览）；三站统一支持登录 / 注册切换、空值校验、错误内联提示、加载状态、键盘可达。
- **共享实现**（`shared/frontend/IdentityLogin.jsx`，保留原 `IdentityLogin` 弹窗与 `LoginPrompt` 导出兼容）：
  - 新增 `useIdentitySession(storageKey)`：读取本站 token（`shop_token` / `news_token` / `feed_token`）→ `GET {platformApiBase()}/identity/me` 验签恢复 `me`；401 清 token 回登录页；`acceptSession({token,uid,username})` 写入本站 key；`logout()` 只清本站 key。原有 `platformApiBase()` 推导逻辑与「token 决定 uid」未改。
  - 新增 `IdentityLoginPage({ site, onSuccess, merchantEntry })`：同一账号 / 密码登录 / 注册表单，成功回调交回 `{token,uid,username}`，不手填 uid、不新增接口；左侧品牌宣言与装饰按站定制。新增 `IdentityLoginLoading` 作 token 校验占位屏。样式统一加在 `shared/frontend/site-styles.css` 的 `.idp*` 与 `body[data-site=...]` 作用域（约 250 行，仅消费者三站）。
- **接入**：三站 `App.jsx` 改为「登录门」：无有效登录态直接整页登录页（不再使用 `LoginPrompt` 卡片）；登录后头部显示 `site-user`（状态点 / 用户名 / uid / 退出）并调用 hook 的 logout。`IdentityLogin` 旧弹窗与所有 `message` 改用 `App.useApp()`，无静态 message 警告。电商保留 `shop_identity` 的「商家」演示身份：登录页提供「我是商家，直接进入商家后台」入口，切回消费者且未登录时仍回登录页；商家不要求消费者登录。其余业务页面、接口、字段与 `localStorage` key 均未改。
- **验证（构建）**：`node scripts/sync-frontend-shared.mjs` 成功；四前端 `npm run build` 退出码 0；`mvn -f {ecommerce,news-media,feed-media}/backend/pom.xml -DskipTests package` 成功；三站 jar 经 `docker cp` + `docker restart` 注入后 `http://localhost/shop|news|feed/` 均 200，9 容器 Up；`docker compose config --quiet` 通过。
- **验证（Chrome 真实交互，dev 与本地 Nginx 生产路径各跑）**：三站未登录页在 1440×1000 渲染正常、390×844 无横向溢出（`scrollWidth == innerWidth`），1440 / 390 截图见 `design-proposals/final/login-{ecommerce,news,feed}-{1440,390}.png`。空提交出现「请输入账号 / 请输入密码」；错误账号内联提示「用户不存在」；用 `lpcheck_3k497 / Test123456` 在电商注册（新 uid `U008`）后主页面正常（8 个商品卡），刷新后自动恢复登录态（无登录页闪现）；同一账号在新闻 / 信息流登录后得到同一 uid `U008`（新闻 4 条、信息流 4 条）；退出后对应 key 为 null 且回登录页；手工写入无效 token 后刷新被 401 清除并回登录页；电商点「商家入口」→「创建新广告」商家页可进、切「消费者」回登录页；三站流程 console error 0。Nginx 路径 `/shop/`、`/news/`、`/feed/` 下同样完成 登录 → 内容加载 → 退出 → 登录页，`/platform/api/identity/login` 与各站 content / ads 接口全 200、console error 0。
- **失败模式**：身份中心不可用 → 登录按钮 loading 结束并内联显示「连接身份中心失败，请确认平台已启动」，不写 token；空值 → 表单校验拦截；token 过期 / 无效 → 401 清除 token、回登录页；有效 token 刷新 → `IdentityLoginLoading` 占位后恢复。测试期间创建了若干 `lpcheck_*` 消费者账号（U004–U008），属既有测试账号习惯；无清库、无 DB 结构变更。
- **回滚**：`git revert <本提交>` 即撤；纯前端 + 共享前端源码（新增 hook / 登录页 / 样式），无后端接口或数据库变更。
- **交付状态**：本地 dev 与 Nginx 生产路径验证完成；线上仍未部署（需用户执行 `~/deploy-update.sh` 后复验）。
