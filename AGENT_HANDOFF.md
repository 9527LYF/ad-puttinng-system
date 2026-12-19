# Agent 接手指南（HANDOFF）

> 最后更新：2026-12-19
> 仓库：`https://github.com/9527LYF/ad-puttinng-system.git`（branch `main`）
> 当前最新提交：以 `git log -1` 为准（本轮：广告平台前端重做为「墨线 Focus」浅色工具风 · 方案 D）
> 工作目录：`d:\proj\ad-system`（Windows + Git Bash），工作树应保持干净。

本文档写给接手的 AI Agent：先读第 0 节和第 4 节的命令，再按需查阅后续章节。

---

## 0. 接手速览（TL;DR）

1. **项目**：模拟「电商商家 → 广告平台 → 媒体网站」三方生态的精准广告投放系统。四站 + 四独立 PostgreSQL + Nginx，Docker Compose 一键起 9 个容器。
2. **当前功能已完整**：R1–R13 主链全部打通并验证；第 1–5 期生产化 + 商品实拍图 + 平台前端重建均已完成并推送。
3. **线上服务器尚未部署最新代码**：公网目前仍是早期版本；最近若干提交（`a8261b4`、`9277b97`、`4a7fa27`、`fbc5d87`、`2e46b58` 及本轮「墨线 Focus」重做）只在本地验证，未上线。线上操作由用户在服务器执行并回贴结果（本 Agent 无 SSH 凭据）。
4. **硬约束不能破**：四站/四库独立、接口只增不减、`base:'./'`、`platformApiBase()`、token 决定 uid、localStorage 按域名独立、三角色固定演示账号、R1–R13 全保留。详见第 2 节。
5. **改完默认提交并推送**：验证通过后 `git add -A && git commit && git push origin main`；每轮改动同步更新 `PHASE2_PLAN.md`。
6. **本地验证技巧**：Docker 完整 `build` 易卡在拉基础镜像（网络慢）；用 `mvn package` + `docker cp jar` + `docker restart` 验证最新代码（第 4.3 节）。

---

## 1. 项目地图

| 站点 | 目录 | 容器名 | 后端端口 | 前端 dev 端口 | 本地访问 | 线上子域名（用户域名 `liyifei22529.xyz`） | 数据库 |
|---|---|---|---|---|---|---|---|
| 电商 | `ecommerce/` | `ad-system-ecommerce-1` | 8081 | 5181 | `/shop/` | `shop.liyifei22529.xyz` | `ecommerce` |
| 广告平台 | `ad-platform/` | `ad-system-ad-platform-1` | 8082 | 522 | `/platform/` | `platform.liyifei22529.xyz` | `adplatform` |
| 新闻媒体 | `news-media/` | `ad-system-news-media-1` | 8083 | 523 | `/news/` | `news.liyifei22529.xyz` | `newsmedia` |
| 信息流媒体 | `feed-media/` | `ad-system-feed-media-1` | 8084 | 524 | `/feed/` | `feed.liyifei22529.xyz` | `feedmedia` |

- 数据库容器：`ad-system-{ecommerce,platform,news,feed}-db-1`；Nginx：`ad-system-nginx-1`（本地 `http://localhost/...` 经 Nginx 按路径反代；线上按 `Host` 的 `map` 分发，见 `nginx/nginx.conf`）。
- 技术栈：Spring Boot 3.2.5 + Java 17（本机 JDK 21 编译可过）+ Spring Data JPA；PostgreSQL 16（Docker）；React 18 + Vite 5 + Ant Design 5 + `react-router-dom` 6 + `@ant-design/icons`；axios。
- 前端构建：`outDir: ../backend/src/main/resources/static`，`base: './'`（不要改）。Vite 构建会清空 static，因此前端构建后再 `mvn package` 才能把新静态资源打进 jar。
- 重要文档：`README.md`（功能/演示步骤）、`PLAN.md`（需求与 R1–R13 定义）、`PHASE2_PLAN.md`（每期进度与验证证据）、`PHASE3_PLAN.md`（第三轮三阶段改良计划与阶段验收记录）、`DEPLOY.md`（线上部署指南）、`AGENT_HANDOFF.md`（本文件）。

### 1.1 前端公共包机制（关键）

`shared/frontend/` 是四个前端共用的源码源，由 `scripts/sync-frontend-shared.mjs` 复制到各站 `src/shared/`：

```
shared/frontend/{theme.js, styles.css, site-styles.css, components.jsx, IdentityLogin.jsx, apiClient.js, index.js}
```

**规则**：修改 `shared/frontend/` 下任何文件后，必须先运行：

```bash
node scripts/sync-frontend-shared.mjs
```

再做构建/提交，否则四站副本不一致（验收会检查 `cmp` 一致）。原因：Docker 构建上下文是各站点目录，镜像看不到仓库根 `shared/`。

- 各站通过 `body[data-site="ecommerce|platform|news|feed"]` 做视觉隔离；`site-styles.css` 按站点作用域覆盖。
- `apiClient.js`：统一 axios 工厂（注入 token、401 处理）；各站 `api/index.js` 传入自己的 `tokenKey`（平台 `platformToken`）。
- `IdentityLogin.jsx` 的 `platformApiBase()` 按 hostname 推导平台地址（本地路径模式 `/platform/api`，子域名 `platform.<domain>/api`）——**不许改**。localStorage 各站独立 key（`shop_token` / `news_token` / `feed_token` / `platformToken`+`platformRole`+`platformUsername`），各子域名分别登录是既定行为，不要"修复"。

### 1.2 广告平台前端（最近一次重做：墨线 Focus / 方案 D）

- 主题：`shared/frontend/theme.js` 的 `platformTheme()` 是浅色方案（默认算法，不再使用 `darkAlgorithm`）：`#fafaf8` 画布、白卡、1px `#e5e5df` 细线、`#111110` 主色 / 主按钮、`#c6f24e` 荧光绿做角标 / 底纹点缀。`shared/frontend/styles.css` 与 `site-styles.css` 的平台分区也已同步为墨线 Focus；其余三站继续走 `lightThemeFor()`，不要把它们一起改成暗色。
- 壳层 `ad-platform/frontend/src/App.jsx`：黑色顶栏 + 品牌 + 横向导航 + 右侧头像 / 账号 / 角色 / 退出；≤1024px 收成汉堡菜单 + 抽屉导航。管理员「广告审核」有待办数角标（读 `/admin/ads/pending`，失败静默隐藏，不阻塞主流程）。
  - 路由：`/login`、`/overview`（仅 ADMIN，管理员默认首页）、`/members`、`/review`、`/interests`、`/ads`（ADVERTISER+ADMIN）、`/settlements`（SLOT_PROVIDER+ADMIN）。`HOME = { ADMIN:'/overview', ADVERTISER:'/ads', SLOT_PROVIDER:'/settlements' }`。
  - 管理员导航包含 6 项：数据总览 / 会员管理 / 广告审核 / 兴趣档案 / 投放工作台 / 结算中心。
- 页面：`pages/Login.jsx`（左黑右白分栏 + 大字号标题 + 登录卡，保留演示账号折叠与默认 `admin/123456`）、`pages/Overview.jsx`（4 格 KPI 数字带 + 趋势 / 待办双栏 + 待审广告表格）、`Dashboard.jsx`、`AdvertiserWorkbench.jsx`、`ProviderWorkbench.jsx`、`MemberAdmin.jsx`、`AdReview.jsx`、`InterestAdmin.jsx`。弹窗 `destroyOnClose` 已改 `destroyOnHidden`，页面 `message` 从 `App.useApp()` 获取。
- 组件：`components/ui.jsx`（`PageHeader`/`Panel`/`MetricCard`/`Banner`/`AdStatus`/`BillingTag`）、`components/format.js`（`fmtInt`/`fmtMoney`/`fmtCtr`/`fmtTime`/`shortDate`）、`components/TrendChart.jsx`（零依赖 SVG 面积折线图，带网格/刻度/悬浮提示）。
- 专属样式：`ad-platform/frontend/src/console.css`（墨线 Focus 设计系统，全量重写），在 `main.jsx` 中于 shared 样式之后引入；只作用于 `body[data-site="platform"]`。选型样机与实机截图为 `design-proposals/`（`index.html`、`final/`），不要与产品代码混淆。
- 验收习惯：JSX 内不要写内联 hex 色值（`style={{ color:'#xxx' }}` grep 应为 0；用 CSS class），不要留业务 `catch(() => {})`（共享 `IdentityLogin.jsx` 里那处探测属良性）。

### 1.3 消费者三站登录页（电商 / 新闻 / 信息流）

- `shared/frontend/IdentityLogin.jsx` 保留旧 `IdentityLogin` 弹窗与 `LoginPrompt` 导出兼容，并新增：
  - `useIdentitySession(storageKey)`：读取本站 token（`shop_token` / `news_token` / `feed_token`）→ `GET {platformApiBase()}/identity/me` 恢复 `me`；401 清 token 回登录页；`acceptSession({token,uid,username})` 写入本站 key；`logout()` 只清本站 key。token 决定 uid，不手填 uid；`platformApiBase()` 推导逻辑不动。
  - `IdentityLoginPage({ site, onSuccess, merchantEntry })`：三站共用登录 / 注册表单（账号 + 密码），成功后 `onSuccess({token,uid,username})`；`site = ecommerce | news | feed` 决定左侧品牌宣言与配色。样式在 `shared/frontend/site-styles.css` 的 `.idp*` 块，均以 `body[data-site=...]` 限定。
  - `IdentityLoginLoading({ site })`：有 token 时身份校验的占位屏。
- 三站 `App.jsx` 改为「登录门」：无有效登录态直接渲染整页登录页（不再显示 `LoginPrompt` 引导卡）；登录后头部 `div.site-user` 显示状态点 / 用户名 / uid / 退出。三站不新增前端路由。电商 `shop_identity === 'merchant'` 时仍不要求消费者登录；登录页 `merchantEntry()` 是「我是商家，直接进入商家后台」入口（切回消费者且未登录会回登录页）。
- 登录页 `message` 与旧 `IdentityLogin` 弹窗都改用 `App.useApp()`（不要再从 antd 静态导入 message）。空的提示占位 `IdentityLoginLoading` 依赖 `useIdentitySession` 的 `checking` 状态。
- 实机截图：`design-proposals/final/login-{ecommerce,news,feed}-{1440,390}.png`；本轮验证记录见 `PHASE2_PLAN.md` 末节。

---

## 2. 不可触碰的硬约束

来自 `PLAN.md` / `PHASE2_PLAN.md` / `README.md` / `DEPLOY.md`：

1. **四站四库独立**：不合并数据库、不共享后台库；跨站只走带签名 HTTP（后端调后端）；前端公共包是构建期复用，允许。
2. **部署契约**：后端端口 8081–8084；本地路径 `/shop/ /platform/ /news/ /feed/`；线上四子域名 + Nginx `map`；前端 `base:'./'`；构建输出到各后端 `static`——全部不改。
3. **R1–R13 一个不删**：三角色 RBAC 与固定演示账号（`admin`/`advertiser`/`provider`，密码均 `123456`）；广告状态机（仅 `APPROVED` 分发、拒绝带原因）；素材上传与媒体展示；管理员手动校准兴趣并审计；CPC/CPM 双向结算；`requestId` 幂等；媒体带 uid/token 请求广告并回传匹配理由（如 `兴趣标签: 数码`）。
4. **身份契约**：`IdentityLogin.jsx` 的 `platformApiBase()` 推导逻辑、签名 token 决定 uid（禁手选 uid）、平台登录页账号下拉只显示账号名——保持。
5. **localStorage 按域名/key 隔离**；平台退出只清 `platformToken/platformRole/platformUsername`，不许 `localStorage.clear()`。
6. **不做超纲**：不引入 CPA / SSO / OAuth2 / 消息队列；不引 Spring Security/BCrypt；不改固定演示密码；不换技术栈；图表不引入新图表库（自绘 SVG / antd 组件即可）；新增依赖需谨慎。当前 `package.json` 依赖：`antd`、`@ant-design/icons`、`axios`、`react`、`react-dom`、`react-router-dom`。
7. **接口只增不减**：新增查询参数保持兼容（分页接口约定：**不传 `page` 返回全量 List；传 `page` 返回 `{content,total,page,size}`**）；新增 JPA 列用 `ddl-auto: update`，seed/backfill 只填空值不覆盖已有数据；不要 `docker compose down -v` 清库。

---

## 3. 当前进度与状态

### 3.1 已完成（最近提交）

| 提交 | 内容 |
|---|---|
| 本轮 | 消费者三站独立登录页（IdentityLoginPage + useIdentitySession + site-styles `.idp*`）；电商 / 新闻 / 信息流各自主题 |
| `bc721ce` | 广告平台前端「墨线 Focus」（方案 D）：浅色主题 + 黑色顶栏横向导航 + 重写 `console.css` / `Login` / `Overview`；`design-proposals/final/` 实机截图 |
| `2e46b58` | 广告平台前端重建：深色运营控制台、暗色弹层修复、`/overview` 总览、全部页面重写、`console.css` |
| `fbc5d87` | 第 5 期：信息流站生产化 + 全站联调收尾（feed 结构化字段、分页筛选、代理日志化、全站主链/三角色/计费幂等验证） |
| `4a7fa27` | 第 4 期：新闻站生产化（门户化列表、广告位、分页/筛选、自绘 SVG 封面、计费主链验证） |
| `9277b97` | 电商接入 8 张真实商品图（`ecommerce/frontend/public/products/`，≤800px，相对路径 `products/xxx`） |
| `a8261b4` | 第 3 期：电商站生产化（商品搜索/筛选/排序/分页、详情字段、上传校验、nginx `client_max_body_size 6m`） |
| `63ec489` | 修复部署脚本清理旧备份时 `sudo` 兜底（`.bak` 里 root 属主文件导致 `Permission denied` 中断） |
| `9eaebcb` | 四站差异化视觉升级 + 深色主题对比度修正 |
| 更早 | 第 1 期公共前端包、第 2 期广告平台生产化（路由/三角色后台/报表接口）、阶段 0–5 基础功能与部署 |

### 3.2 各站现状要点

- **电商**：消费者页有服务端搜索/分类/价格区间/排序/分页、骨架屏、图片懒加载兜底、键盘可达、详情页；商家页有状态筛选/分页、表单校验、上传进度与双重白名单（服务端类型白名单 + 5MB 限制 + 安全文件名 + 友好 413；`public/products/` 8 张图）。`ProductService` 按商品名映射 `imageUrl`，seed/backfill 只填空。
- **新闻**：门户化列表（`/api/content` 支持 `q/category/page/size` + `/categories`），`Content` 扩展 `body/coverUrl/author/source/publishedAt/views`；5 张 SVG 封面在 `news-media/frontend/public/covers/`；老库 backfill 按标签配封面。
- **信息流**：结构化字段（`author/avatar/coverUrl/likes/comments`），前端不再 `title.split('：')`；`/api/content` 支持 `q/tag/page/size` + `/tags`；4 张 SVG 封面在 `feed-media/frontend/public/covers/`；feed 代理异常会记录日志并在响应中标注降级信号，news 代理加日志（响应形态不变）。
- **广告平台**：见 1.2。管理端总览/会员（新增弹窗+删除确认）/审核（状态筛选计数+预览+拒绝）/兴趣档案（画像统计条、权重条、审计抽屉）；投放商/提供者工作台共用 `Dashboard`。
- **数据/DB**：本地 Docker 卷里的数据库是"老库"，seed 的 backfill 只填空，所以本地新闻正文/旧数据可能是占位文案；全新库会拿到完整 seed。本地库还留有联调测试痕迹（如 U001 户外权重审计 50→1、ad5 曝光/点击计数增加），属正常，不要轻易清库。

### 3.3 待办 / 已知限制

1. **线上部署未执行**：公网服务器仍是早期版本，`fbc5d87`/`2e46b58` 及本轮「墨线 Focus」重做均未上线。部署方式见第 7 节，由用户执行并回贴结果后，才可把对应期标记为"线上已验"。
2. **本地未做完整 `docker compose build` 验证最新代码**：因本地拉取基础镜像网络极慢（~30KB/s）且 Docker 守护进程曾中途重启，本地采用 jar 注入验证；源码层构建（`npm run build`、`mvn package`、`docker compose config --quiet`）全部通过。首次在正常网络下重建镜像时请留意 Dockerfile 的 `npm ci` / `mvn dependency:go-offline` 阶段。
3. 本地验证时浏览器/上传测试的一些环境细节见第 6 节，避免误判为代码 bug。

---

## 4. 构建、运行与验证

### 4.1 常规命令

```bash
cd /d/proj/ad-system

# 共享前端同步（改 shared/frontend 后必做）
node scripts/sync-frontend-shared.mjs

# 后端打包（四选一/全跑）
.tools/apache-maven-3.9.9/bin/mvn -f ecommerce/backend/pom.xml -DskipTests package
.tools/apache-maven-3.9.9/bin/mvn -f ad-platform/backend/pom.xml -DskipTests package
.tools/apache-maven-3.9.9/bin/mvn -f news-media/backend/pom.xml -DskipTests package
.tools/apache-maven-3.9.9/bin/mvn -f feed-media/backend/pom.xml -DskipTests package

# 前端构建（产物写入各站 backend/src/main/resources/static）
(cd ecommerce/frontend && npm run build)
(cd ad-platform/frontend && npm run build)
(cd news-media/frontend && npm run build)
(cd feed-media/frontend && npm run build)

# Compose 配置校验
docker compose config --quiet

# 共享源与四站副本一致性检查
for f in styles.css theme.js site-styles.css components.jsx IdentityLogin.jsx apiClient.js index.js; do
  for s in ad-platform ecommerce news-media feed-media; do
    cmp -s "shared/frontend/$f" "$s/frontend/src/shared/$f" || echo "DIFF $f $s"
  done
done
```

工具位置：Maven 在 `.tools/apache-maven-3.9.9/bin/mvn`；Node v24；本机 JDK 21（项目 Java 17 语法，编译目标 17）。前端 `node_modules` 已装好（四站各自目录）。

### 4.2 本地 Docker 栈

当前本地 9 个容器已在运行：

```bash
docker compose ps
docker compose up -d        # 用现有镜像恢复全栈（不会带上未打包的新代码）
docker compose up --build -d <service>   # 完整重建（网络好时用）
docker compose logs --tail=50 <service>
```

注意：`docker compose up -d` 使用的是旧镜像；只有 `--build` 成功才会更新镜像。上次本地因网络原因未完整 `--build`，而是用 jar 注入。

### 4.3 本地快速验证最新代码（jar 注入法）

若只改了后端/前端静态资源，可绕过慢速镜像重建：

```bash
cd /d/proj/ad-system

# 1) 前端构建（把新静态资源写进 backend/src/main/resources/static）
(cd <site>/frontend && npm run build)

# 2) 后端打包（把新 static 打进 jar）
.tools/apache-maven-3.9.9/bin/mvn -f <site>/backend/pom.xml -DskipTests package

# 3) 注入容器并重启（服务名 → 容器名 / jar 路径见下表）
docker cp <jar> <container>:/app/app.jar
docker restart <container>

# 4) 等就绪
for i in $(seq 1 30); do
  c=$(curl -s -o /dev/null -w "%{http_code}" http://localhost/<path>/)
  [ "$c" = "200" ] && { echo "ready ${i}s"; break; }
  sleep 1
done
```

| 服务 | 容器 | jar 路径 |
|---|---|---|
| ecommerce | `ad-system-ecommerce-1` | `ecommerce/backend/target/ecommerce-0.0.1-SNAPSHOT.jar` |
| ad-platform | `ad-system-ad-platform-1` | `ad-platform/backend/target/adplatform-0.0.1-SNAPSHOT.jar` |
| news-media | `ad-system-news-media-1` | `news-media/backend/target/newsmedia-0.0.1-SNAPSHOT.jar` |
| feed-media | `ad-system-feed-media-1` | `feed-media/backend/target/feedmedia-0.0.1-SNAPSHOT.jar` |

限制：jar 注入只影响当前运行容器；如果之后 `docker compose up -d` 重建了容器（没 build 新镜像），会回到旧镜像代码。要持久化请走完整 `--build`。广告平台登录 token 存在数据库 `platform_users` 表，平台容器重启不会使已存 token 失效。

### 4.4 验证标准（每轮改动都要做）

1. **构建层**：相关前端 `npm run build`、后端 `mvn package`、`docker compose config --quiet` 退出码 0；共享源 `cmp` 一致。
2. **契约层**：改动/新增接口用真实 HTTP（curl/Python）核对状态码 + Body，不只看静态代码；确认旧参数兼容（无 `page` 仍是 List）。
3. **功能层（L0，不可省）**：用内置浏览器模拟真实操作（登录/搜索/上传/审核/浏览/点击/改权重），核对 DOM 与数据变化；关键页面截图。
4. **回归层**：跑核心主链——
   - `U001` 浏览电商商品 → 兴趣更新 → news/feed 返回相关广告（含 `matchReason`）；
   - 带签名 token 请求 `/news|feed/api/ads/serve?token=...` 返回 `identifiedBy=token`、正确 uid；
   - 上报曝光/点击后平台 `report/ads` 数字增加，重复 `requestId` 返回 `DUPLICATE`；
   - 三角色登录与越权拦截（advertiser/provider 访问 admin 接口 403）；
   - 四站 HTTP 200、无 console error、窄屏无横向溢出。
5. **文档**：在 `PHASE2_PLAN.md` 末尾追加/更新本轮记录（改动、可验收口径、验证证据、回滚、交付状态、线上是否已验证）。
6. **提交**：`git add -A && git commit -m "..." && git push origin main`（项目既定偏好）。

### 4.5 关键接口速查（真实路径）

- **平台** `http://localhost/platform/api`：
  - `POST /auth/login`（`{username,password}` → `{token, role, username}`；**每次登录会轮换 token，旧 token 立刻失效**）
  - `POST /identity/register`、`/identity/login`、`GET /identity/resolve|me|users`
  - `POST /events/browse|impression|click`；`GET /ads/serve?uid=|token=`
  - `POST /advertiser/ads`、`GET /advertiser/ads`；`GET /report/ads|settlements?q&page&size|summary|timeseries?days`
  - `GET /admin/members?q&page&size`、`POST /admin/members`、`DELETE /admin/members/{id}`
  - `GET /admin/ads/pending|all`、`POST /admin/ads/{id}/review`（`{approve, reason}`）
  - `GET /admin/users/{uid}/interests`、`POST /admin/users/{uid}/interests`（`{tag, weight, operator, reason}`）、`GET /admin/users/{uid}/interests/audits`
- **电商** `http://localhost/shop/api`：
  - `GET /products?q&category&tag&minPrice&maxPrice&sort&page&size`、`GET /products/categories`、`GET /products/{id}`
  - `POST /browse`、`GET /browse/history?uid&page&size`
  - `POST /ads/upload`（multipart `file`）、`POST /ads`、`GET /ads?page&size&status`、`GET /ads/report`
- **新闻** `http://localhost/news/api`：`GET /content?q&category&page&size`、`GET /content/categories`、`GET /ads/serve?uid|token&slotId`、`POST /events/impression|click`
- **信息流** `http://localhost/feed/api`：`GET /content?q&tag&page&size`、`GET /content/tags`、`GET /ads/serve?uid|token&slotId`、`POST /events/impression|click`

平台 demo 账号：`admin` / `advertiser` / `provider`，密码均 `123456`。消费者三站未登录时显示整页登录页（`IdentityLoginPage`，共享于 `shared/frontend/IdentityLogin.jsx`），注册 / 登录拿到签名 token（格式如 `C.U003.<ts>.<hmac>`）后由 `useIdentitySession` 恢复会话；uid 由 token 决定，不接受手选 uid。（测试中留下的 `lpcheck_*` 账号与 U004–U008 属正常测试数据。）

---

## 5. 关键实现逻辑（改代码前先看）

- **兴趣匹配与广告投放**：`ad-platform/backend/.../service/AdServeService.java`。按用户兴趣标签与广告 `targetTags` 交集权重求和，得分最高者胜出；无匹配时返回通用广告；`matchReason` 形如 `兴趣标签: 数码` 或 `兴趣标签: 通用`。改权重/兴趣后立即影响投放。管理员改权重写 `interest_audits`。
- **计费**：`CPC` 每次有效点击按出价扣预算并生成结算单；`CPM` 每累计 1000 次曝光扣费生成结算单；曝光/点击上报按 `requestId` 去重（重复返回 `DUPLICATE`）。接口在 `EventController`/`TrackingController`/`EventProxyController`（媒体站代理）。
- **数据补水约定**：各站 `SeedData`/`ProductService` 的 seed 只在空库执行，`backfill()` 只填空值不覆盖已有数据（`ddl-auto: update` 加列向后兼容）。新增字段时沿用此模式，并保持"相对路径"静态资源（`products/xxx`、`covers/xxx`）同时适配 `/shop/` 与 `shop.` 子域名。
- **上传**：电商 `AdvertiserController` 服务端校验类型白名单（jpg/png/gif/webp/bmp）+ 5MB 大小 + 安全文件名 + `MaxUploadSizeExceededException` 友好 413；Nginx 两个 server 均设 `client_max_body_size 6m`（否则默认 1MB 先被 nginx 截成 413）。
- **前端视觉**：四站风格互相隔离——电商「暖米白编辑感」、新闻「报纸编辑风」、信息流「柔和社交风」、平台「墨线 Focus：黑色顶栏 + 浅色画布 + 细线 + 荧光绿点缀」。改公共样式时优先用 `body[data-site="..."]` 限定，避免串站。
- **平台 `console.css`** 是仅平台使用的本地文件，不进 shared；不要把它复制到其他站。

---

## 6. 本地环境与常见坑

1. **Windows + Git Bash**：路径用 `/d/proj/ad-system`；工具调用时优先用工作区相对路径。
2. **curl 上传测试与 `/tmp`**：Git Bash 下 `curl -F "file=@/tmp/x.png"` 会路径翻译失败返回连接错误（`000`）。测试上传时在工作区建临时目录（如 `.tmp-verify/`）并用相对路径，测完删除。
3. **Git Bash curl 发中文 JSON**：命令行 `-d '{"tag":"户外"}'` 中文编码可能触发 400。用 Python `urllib` 发送 UTF-8 body（`ensure_ascii=False`）或 `--data-binary @file`；或直接用 Python 脚本测试。
4. **平台登录 token 轮换**：`/api/auth/login` 每次调用会让该账号旧 token 失效。并行/分步验证时别缓存后重复登录；如果页面突然 403，重新登录即可（不是代码 bug）。后台接口权限用 `X-Token` 头。
5. **Docker**：
   - 本地完整 `docker compose build` 会重新拉 ~43MB 基础镜像，网络慢时可能卡十几分钟甚至因守护进程重启导致容器短暂全停；此时 `docker compose up -d` 可恢复旧镜像栈，再按第 4.3 节用 jar 注入验证。
   - 不要执行 `docker compose down -v`（会清库）；不要删除 `.codebuddy/`（项目数据目录）。
   - `docker compose config --quiet` 是安全校验，不触碰容器。
6. **内置浏览器验证**：
   - 浏览器窗口/截图 CSS 宽度约 538px（截图物理 807px），桌面布局（≥1080px）需用 CDP `Emulation.setDeviceMetricsOverride { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false }` 后读 DOM 测量（`getBoundingClientRect`、`scrollWidth`）；截图只覆盖该视口宽度，想目检整页可切回默认视口看移动布局。不要用 `document.body.style.zoom`（会把内容区域搞没）。测完记得 `Emulation.clearDeviceMetricsOverride`。
   - 浏览器 localStorage 可能残留旧 token/身份；测试登录前先清对应 key（平台：`platformToken/platformRole/platformUsername`），不要清其他站 key。
   - 浏览器里用 `Runtime.evaluate` 点击按钮/读取计算样式（如确认下拉背景 `rgb(17,29,49)`）很高效；点击带 ref 的控件前先 `BrowserSnapshot`，元素名称不匹配时可用 CDP DOM click。
7. **重启容器后 token 是否失效**：平台 token 存 DB，重启不失效；但如果重启期间页面已加载、随后又登录其他账号（轮换），页面请求会 403。
8. **勿将本地测试残留当 bug**：例如平台审计里 `户外 50→1`（第 5 期改权重后恢复）、ad5 曝光/点击计数增加，都是联调留下的正常数据。
9. **端口/进程**：Vite dev server 端口 522/5181/523/524；本地 Docker 栈已占用 80 与 8081–8084，若另起 `java -jar` 本地进程注意端口冲突。本地 PostgreSQL 免服务方案见 README（`.tools/pgsql/` + `.pgdata/`），但当前验证主要走 Docker 栈。

---

## 7. 线上部署（由用户执行，Agent 给命令/排查）

- 用户线上域名：`shop/platform/news/feed.liyifei22529.xyz`；服务器项目目录一般为 `/home/admin/ad-system`（旧目录备份 `/home/admin/ad-system.bak`），Docker 命令需要 `sudo`（`admin` 用户在 docker 组或需 sudo）。
- 一键更新脚本 `scripts/deploy-update.sh`（服务器上通常拷成 `~/deploy-update.sh`）：从 `https://codeload.github.com/9527LYF/ad-puttinng-system/zip/refs/heads/main` 下载 zip → 解压 → 备份旧目录为 `.bak` → 替换 → `compose down` + `build` + `up -d` + `restart nginx` → 用 sudo 清理 `.bak`（`63ec489` 已修复此前 root 属主文件导致 `Permission denied` 中断的问题）。
- 服务器上的 `~/deploy-update.sh` 可能是旧副本；更新脚本本身的方法：

  ```bash
  curl -fL -o ~/deploy-update.sh \
    https://raw.githubusercontent.com/9527LYF/ad-puttinng-system/main/scripts/deploy-update.sh
  chmod +x ~/deploy-update.sh
  ```

  （GitHub raw 不通时，从 codeload zip 解压出的 `scripts/deploy-update.sh` 拷贝覆盖。）
- 部署后验证（用户在服务器或本地浏览器执行，回贴结果）：

  ```bash
  cd ~/ad-system
  docker compose ps            # 9 个容器 Up
  for d in shop platform news feed; do
    echo -n "$d: "; curl -s -o /dev/null -w "%{http_code}\n" http://$d.liyifei22529.xyz/
  done                          # 四个 200
  ```

  再浏览器访问四个子域名走一遍登录/主链演示。
- 回滚：异常时在服务器 `git` 不可用则用旧 `.bak` 目录回退（部署脚本保留 `.bak` 直到成功；如已清理，重新用上一 commit 的 codeload zip 解压替换后 `docker compose up --build -d`）；DB 卷不动，不 `down -v`。
- 注意：若 `.bak` 清理失败留有旧备份，可用 `sudo rm -rf /home/admin/ad-system.bak ~/.ad-system-update` 手动清理（不影响本次部署）。

---

## 8. 新 Agent 上手清单

1. `git status` 确认干净、`git log --oneline -5` 了解最近提交；读 `README.md` 与 `PHASE2_PLAN.md` 最后几节（最新进度/证据）。
2. `docker compose ps` 确认 9 容器在运行；四个 `curl` 确认 200；平台 `http://localhost/platform/` 可打开（当前本地浏览器可能停在管理员已登录状态）。
3. 要改哪一站：
   - 改公共前端 → 改 `shared/frontend/` → 跑 `node scripts/sync-frontend-shared.mjs` → 构建受影响各站。
   - 改某站前端 → 前端 `npm run build` → 后端 `mvn package`（或完整 `docker compose up --build -d <svc>`）。
   - 改后端 → `mvn package` → 重启容器（jar 注入法见 4.3）。
4. 验证：构建 + 真实 HTTP + 浏览器 L0 + 主链回归（第 4.4 节）；记录到 `PHASE2_PLAN.md`；提交推送。
5. 若用户要求上线：让用户在服务器跑 `bash ~/deploy-update.sh`（必要时先更新脚本），回贴 `docker compose ps` 与四站 curl/浏览器结果后再更新文档中的"线上已验证"状态。
