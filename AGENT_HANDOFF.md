# Agent 接手指南（HANDOFF）

> 最后更新：2026-12-26（Asia/Shanghai）
> 仓库：`https://github.com/9527LYF/ad-puttinng-system.git`（branch `main`）
> 当前最新提交：以接手时的 `git log -1` 为准；阶段三提交及验收反馈修复见 `PHASE3_PLAN.md §12`；第四阶段 4A 提交及验证见 `PHASE4_PLAN.md §8`。
> 工作目录：`D:\proj\ad-system`（Windows）；交接时工作树应保持干净。
> **当前状态：第四阶段 4A、4B、4C 均已完成并获用户验收通过（2026-12-22）；4B 含验收反馈真实兴趣标签多选下拉，4C 含浏览补报幂等/自动化测试/3→4 迁移收尾。第四阶段全部完成，无下一阶段。** 2026-12-23 用户确认的增量改动「广告排序 v2（`0.6×兴趣 + 0.2×上下文 + 0.2×出价`）、同分轮播、无命中公平探索、新用户注册兴趣引导、档案评分试算」已实现并通过本地自动化/真实 HTTP/浏览器验收，**等待用户验收**（§3.2.12 / `PHASE4_PLAN.md §11`）；同日修复种子广告图文（ad3 耳机图）并补齐健康/手表广告覆盖与引导选项白名单（§3.2.13 / §12），同待用户验收。第三轮阶段一/二/三（见 §3 / `PHASE3_PLAN.md`）及 4A（§3.2.4–§3.2.8 / `PHASE4_PLAN.md §8`）、4B（§3.2.9–§3.2.10 / §9）、4C（§3.2.11 / §10）均保留。线上服务器尚未收到最新代码成功部署的回贴，后续部署见 `UPGRADE_3_TO_4.md` 并由用户执行回贴；任何新 Agent 接手前先以只读方式核验。
>
> **交接前置条件**：用户要求“一个阶段一个阶段执行、每阶段验收一次”；4A、4B、4C 均已验收通过（4C 于 2026-12-22），第四阶段完成、没有下一子阶段。2026-12-23 的排序 v2 增量由用户明确提出并审批实施计划，目前待用户验收；验收前不要再扩展算法或改动验收口径。后续任何部署或新增需求须由用户明确提出，不能把旧任务当未完成继续开发或自行上线。

本文档写给接手的 AI Agent：先读第 0 节、3.3 节、第 6 节与第 8 节；改任何东西前再看对应章节。完整的第三轮计划/记录在 `PHASE3_PLAN.md`（§9–§12），第四阶段计划与 4A/4B/4C 记录、排序 v2 及种子/覆盖修复在 `PHASE4_PLAN.md`（§8–§12）；3→4 线上迁移见 `UPGRADE_3_TO_4.md`。

---

## 0. 接手速览（TL;DR）

1. **项目**：模拟「电商商家 → 广告平台 → 媒体网站」三方生态的精准广告投放系统。四站 + 四独立 PostgreSQL + Nginx，Docker Compose 共 9 个容器。
2. **已完成并推送**：第 1–5 期生产化、消费者三站独立登录页、广告平台「墨线 Focus」改版；**第三轮阶段一/二/三**；三站视觉打磨、真实素材/数据扩容、多栏布局、信息流互动与新闻阅读计数；**第四阶段 4A 广告位管理（含四轮反馈）、4B 投放控制/频控/广告位报表（含真实兴趣标签下拉反馈）、4C 浏览补报/幂等 + 29 例自动化测试 + 3→4 迁移收尾**——第四阶段均已获用户验收通过（2026-12-22）；**2026-12-23 排序 v2（0.6/0.2/0.2 归一化排序、相关性门槛与无命中公平探索、同分轮播、新用户注册兴趣引导、档案页评分试算）已完成本地验证；并修复 ad3 耳机素材、补齐健康/手表广告、引导选项按可投广告覆盖过滤，四站合计 46 例自动化测试（平台 41 例）——均待用户验收**。详情见 §3 与 `PHASE3_PLAN.md §9–§12`、`PHASE4_PLAN.md §8–§12`。
3. **当前状态**：第四阶段 4A、4B、4C 均已由用户验收通过（4C 于 2026-12-22），没有下一阶段；2026-12-23 排序 v2 + 种子图文/引导覆盖修复完成并本地验证，**待用户验收**，验收前不要继续扩写算法或改变口径；线上部署须用户明确执行并回贴，清库始终禁止。
4. **线上服务器尚未收到最新代码部署成功的回贴**：上一轮公网仍是早期版本，部署由用户在服务器执行；排序 v2 与种子/覆盖修复**不改数据库结构、不新增迁移**，只需正常整仓重建/部署（平台、新闻、信息流后端与共享登录前端，四站整仓更新继续保证跨站签名一致）。**部署 3→4/4C 时线上旧数据仍必须按 `UPGRADE_3_TO_4.md` 先备份、执行 `scripts/migrate-3-to-4.sh --apply`、再整仓升级，见 §7.2；4A 新增平台/媒体后端与表 `platform_slot`，news/feed 与平台需一起升级；4B 无新表/列（只加平台 `application.yml` 频控配置 + 平台/电商代码与前端）；4C 新增 `browse_request_log`（platform）与原表可空列（ecommerce `browse_event`、news/feed `slot`），且浏览器补报调度只在 ecommerce 新版本；阶段二签名协议仍要求四个后端一起更新。**
5. **硬约束不能破**：四站/四库独立、接口只增不减、`base:'./'`、token 决定 uid、localStorage 按站点独立、R1–R13 全保留；固定演示账号 `admin` / `advertiser` / `provider` 仍在（密码 123456），第三轮新增 `merchant` 与 `provider_feed` 同密码。详见 §2。
6. **改完默认提交并推送**：验证通过后 `git add -A && git commit && git push origin main`；第四阶段记录写在 `PHASE4_PLAN.md`，第三轮记录在 `PHASE3_PLAN.md`（`PHASE2_PLAN.md` 是前两轮记录）。
7. **本地验证方法**：本地 Docker 完整 `build` 易卡在拉基础镜像；本次都是 `mvn -DskipTests package` → `docker cp jar` → `docker restart`（§4.3）。**2026-12-23 排序 v2**：四个前端重新 `npm run build`，四个后端重新 `mvn -DskipTests package`；恢复 Docker Desktop 后 `docker compose up -d`（未 `down -v`，4 数据卷均在），按顺序注入四站当前 jar（平台先 ready），四容器内 jar 大小/时间与本地一致（59.9/65.9/64.5/62.5MB），9 容器 Up、四站 200，商品图 `/products/real/gadget-01.jpg` 经 `/shop` 与根路径均 200。**教训：`docker compose up -d` 会把容器按旧镜像重建——2026-12-22 中午恢复 Docker Desktop 后它重建了电商容器，旧 jar 缺 `/products/real/*` 导致图片全 404；已重新构建注入当前电商 jar 恢复，见 §3.2.5。** 当前运行容器**不是完整 docker build 生成的镜像**；`docker compose up -d` 可能回到旧镜像，见 §4.3。当前四站 200。
8. **浏览器“密码串站”**：四站走 `http://localhost/shop|platform|news|feed` 时同属一个 origin，Chrome 密码管理器共用已保存账号；这不是应用登录态串站。本地请用四端口（`http://localhost:8081/` 电商、`8082` 平台、`8083` 新闻、`8084` 信息流）；详见 §6 第 12 条与 `PHASE3_PLAN.md §10`。

9. **2026-12-26 阶段6 修复已提交并推送（`13bd28b`）**：身份 token 签名密钥强制 `IDENTITY_SECRET` 环境变量、电商 `POST /api/browse` 与媒体站 `/api/ads/serve` 必须登录且 uid 只取 token、管理员可操作全部投放（pause/resume/topup）、电商广告提交校验对齐平台 + 重试上限、浏览补报队头阻塞、标签目录冷启动、电商报表/标签接口商家鉴权；四站合计 55 例测试通过（详见 §3.2.14）。**线上部署必须在服务器 `.env` 新增 `IDENTITY_SECRET`（否则平台容器起不来），旧密钥签发的消费者 token 会失效，需重新登录；无数据库结构变更。**
10. **2026-12-26 广告验收反馈最终口径（§3.2.15）**：候选池排除任一定向标签以 `zzz-`/`stage2-` 开头的整条历史测试广告；投放采用相关优先、相关耗尽公平探索补位，频控只作优先级过滤，全部被频控时放宽频控并仅保留本页去重，**只要有未被本页排除的可投广告就绝不空位**。平台 49 例通过；本地 ad7/9/12/14/15 保持 PAUSED，U042 连续 14 次双广告位实测无空位，全部临时数据保留。
11. **2026-12-26 频控自锁修复与 70 条种子（§3.2.16）**：兜底日志新增 `fallback=true` 且不计频控，兜底改选最久未下发广告、不再相关优先；同分/探索改为 `(uid,slotId)` 独立轮播。七大类各 10 条共 70 条可投广告、18 标签均至少 10 条覆盖。平台 50 例通过；U044 双 slot 各轮转 10 条图书广告，U045 在 70×3 正常上限后连续兜底仍轮换且计数不自锁。
12. **2026-12-26 双窗口频控（§3.2.17，最新口径）**：同一 uid 同一广告改为「最近 1 小时正常下发 ≤2 次 + 最近 24 小时正常下发 ≤5 次」双窗口，任一达到上限即过滤；只统计 `fallback=false`，兜底逻辑与广告位不空保持不变。配置改为 `ad.serve.freq-max-per-hour:2`（`AD_SERVE_FREQ_MAX_PER_HOUR`）与 `ad.serve.freq-max-per-day:5`（`AD_SERVE_FREQ_MAX_PER_DAY`），旧配置键移除。平台 51 例通过；U047 连续 15 次双广告位（30 响应）全部非空，每广告最多出现 2 次且无超限/无测试残留。

---

## 1. 项目地图

| 站点 | 目录 | 容器名 | 后端端口 | 前端 dev 端口 | 本地访问 | 线上子域名（用户域名 `liyifei22529.xyz`） | 数据库 |
|---|---|---|---|---|---|---|---|
| 电商 | `ecommerce/` | `ad-system-ecommerce-1` | 8081 | 5181 | `/shop/` | `shop.liyifei22529.xyz` | `ecommerce` |
| 广告平台 | `ad-platform/` | `ad-system-ad-platform-1` | 8082 | 522 | `/platform/` | `platform.liyifei22529.xyz` | `adplatform` |
| 新闻媒体 | `news-media/` | `ad-system-news-media-1` | 8083 | 523 | `/news/` | `news.liyifei22529.xyz` | `newsmedia` |
| 信息流媒体 | `feed-media/` | `ad-system-feed-media-1` | 8084 | 524 | `/feed/` | `feed.liyifei22529.xyz` | `feedmedia` |

- 数据库容器：`ad-system-{ecommerce,platform,news,feed}-db-1`；Nginx：`ad-system-nginx-1`（本地 `http://localhost/...` 经 Nginx 按路径反代；线上按 `Host` 的 `map` 分发，见 `nginx/nginx.conf`）。
- **本地直接端口也可用**：`http://localhost:8081/`（电商）、`8082`（平台）、`8083`（新闻）、`8084`（信息流），和 nginx 路径入口是两套入口；直接端口用不同 origin，浏览器保存密码/本地 token 会按端口隔离。若用路径模式，四站同属 `http://localhost:80` 一个 origin。经实测端口入口登录全流程可用（§6 第 12 条）。
- 技术栈：Spring Boot 3.2.5 + Java 17（本机 JDK 21 编译可过）+ Spring Data JPA；PostgreSQL 16（Docker）；React 18 + Vite 5 + Ant Design 5 + `react-router-dom` 6 + `@ant-design/icons`；axios。
- 前端构建：`outDir: ../backend/src/main/resources/static`，`base: './'`（不要改）。Vite 构建会清空 static，因此前端构建后再 `mvn package` 才能把新静态资源打进 jar。
- 重要文档：`README.md`（功能/演示步骤，阶段三已更新为整页登录门/自动上报/签名说明）、`PLAN.md`（需求与 R1–R13 定义）、`PHASE2_PLAN.md`（前两轮进度与验证证据）、`PHASE3_PLAN.md`（第三轮三阶段计划 + §9–§12 验证记录）、`DEPLOY.md`（线上部署指南）、`AGENT_HANDOFF.md`（本文件）。
- 实机截图：`design-proposals/final/login-{ecommerce,news,feed}-{1440,390}.png`、`stage1-merchant-login.png`、`stage1-merchant-products.png`、`stage1-detail-auto-report.png`、`stage1-news-slot.png`、`stage1-platform-new-ad.png`。

### 1.1 前端公共包机制（关键）

`shared/frontend/` 是四个前端共用的源码源，由 `scripts/sync-frontend-shared.mjs` 复制到各站 `src/shared/`：

```
shared/frontend/{theme.js, styles.css, site-styles.css, components.jsx, IdentityLogin.jsx, apiClient.js, index.js}
```

**规则**：修改 `shared/frontend/` 下任何文件后，必须先运行：

```bash
node scripts/sync-frontend-shared.mjs
```

再做构建/提交，否则四站副本不一致（验收会检查 `cmp` 一致）。Docker 构建上下文是各站点目录，镜像看不到仓库根 `shared/`。

- 各站通过 `body[data-site="ecommerce|platform|news|feed"]` 做视觉隔离；`site-styles.css` 按站点作用域覆盖。
- `apiClient.js`：统一 axios 工厂（注入 token、401 处理）；各站 `api/index.js` 传入自己的 `tokenKey`（平台 `platformToken`）。
- `IdentityLogin.jsx` 的 `platformApiBase()` 按 hostname/port 推导平台地址：直接端口（`port` 非 80/443）→ 同 hostname`:8082/api`；线上子域名 → `platform.<domain>/api`；本地 nginx 路径模式 → `<host>/platform/api`。**不要改它的推导逻辑**。三站 localStorage 各站独立 key（`shop_token` / `news_token` / `feed_token`，平台 `platformToken`+`platformRole`+`platformUsername`）；电商商家另用 `shop_merchant_token`。
- Chrome 密码管理器对同一 origin 的路径页面无法分开保存；详见 §6 和 `PHASE3_PLAN.md §10`。不要把这条误认为登录态串站。

### 1.2 广告平台前端（墨线 Focus / 方案 D，仍有效）

- 主题：`shared/frontend/theme.js` 的 `platformTheme()` 是浅色方案（`#fafaf8` 画布、白卡、1px `#e5e5df` 细线、`#111110` 主色、`#c6f24e` 荧光绿点缀）。`shared/frontend/styles.css` 与 `site-styles.css` 平台分区也已同步；其余三站继续走 `lightThemeFor()`。
- 壳层 `ad-platform/frontend/src/App.jsx`：黑色顶栏 + 品牌 + 横向导航 + 右侧账号/角色/退出；≤1024px 收成抽屉。管理员「广告审核」有待办数角标。
  - 路由：`/login`、`/overview`（ADMIN）、`/members`、`/review`、`/interests`、`/ads`（ADVERTISER+ADMIN）、`/settlements`（SLOT_PROVIDER+ADMIN）。`HOME = { ADMIN:'/overview', ADVERTISER:'/ads', SLOT_PROVIDER:'/settlements' }`。
- 页面：`Login.jsx`（左黑右白分栏，演示账号折叠，默认 `admin/123456`，已加入 `provider_feed` 说明）、`Overview.jsx`、`Dashboard.jsx`、`AdvertiserWorkbench.jsx`、`ProviderWorkbench.jsx`、`MemberAdmin.jsx`、`AdReview.jsx`、`InterestAdmin.jsx`（2026-12-23 起含「广告评分试算」面板）。弹窗用 `destroyOnHidden`，页面 `message` 用 `App.useApp()`。
- `AdvertiserWorkbench` 第三轮新增「新建投放」Modal（标题、素材 URL、定向标签、CPC/CPM、预算、出价），复用了已有 `POST /api/advertiser/ads`。
- `ProviderWorkbench` 的说明文案已写明「媒体主只看到所属媒体的记录，管理员看全部」；`provider`=新闻头条（memberId 2），`provider_feed`=微光信息流（memberId 3）。
- 组件：`components/ui.jsx`、`components/format.js`（`fmtTime` 等）、`components/TrendChart.jsx`（自绘 SVG 折线图）。`console.css` 仅平台使用，不进 shared。JSX 不写内联 hex。

### 1.3 消费者三站登录门 + 电商商家登录（第三轮已改）

- `shared/frontend/IdentityLogin.jsx` 保留旧 `IdentityLogin` 弹窗与 `LoginPrompt` 导出；三站用 `IdentityLoginPage({ site, onSuccess, merchantEntry })` 整页登录/注册（`site = ecommerce | news | feed`），`useIdentitySession(storageKey)` 恢复/清除会话；`IdentityLoginLoading` 是校验占位。
- 三站 `App.jsx` 是登录门：没有有效 token 直接整页登录页，登录后头部 `.site-user` 显示用户名/uid/退出。uid 由 token 决定，不手填 uid。
- **电商商家入口第三轮已改**：`IdentityLoginPage` 上的按钮是「我是商家，前往商家登录」（不再直接进入）。点击后 `shop_identity='merchant'`，若没有有效商家 token 就显示 `ecommerce/frontend/src/MerchantLogin.jsx` 整页商家登录。商家账号来自平台 `POST /api/auth/login`，要求返回 `role=ADVERTISER && memberId=1`；账号是 `merchant / 123456`。token 存在 `shop_merchant_token`，与消费者 `shop_token`、平台 `platformToken` 分离；退出商家只清 `shop_merchant_token`。刷新用平台 `GET /api/auth/me` 校验恢复。
- 电商商家登录还依赖平台新增的 `GET /api/auth/me`（X-Token；返回 username/role/memberId；无效 401）。
- 电商顶栏不提供「消费者 / 商家」身份切换（`f97f070` 已移除）：消费者登录页保留「我是商家，前往商家登录」，商家登录页保留「我是消费者，前往消费者登录」；商家退出后回到商家登录页。
- `merchant` 只做一家店，未加 `Product.memberId` 归属；一个商家账号对应「精选商城」memberId=1。不要复用 `advertiser` 作电商商家登录（平台每次登录会轮换该账号 token，会互踢）。

### 1.4 第三轮阶段一 + 已完成的验收修复：改了什么（按文件/行为）

- **商品管理**（`ecommerce/backend/.../controller/ProductController.java`、`service/ProductService.java`、`ecommerce/frontend/src/ProductManage.jsx`、`App.jsx`）：新增 `POST/PUT/DELETE /api/products`；写接口要求 `X-Token`，电商后端调平台 `/api/auth/me` 校验 ADVERTISER + memberId=1；GET 商品列表/分类/详情仍公开。商家视图有「商品管理 / 广告投放」Segmented，Table+Modal 可新增/编辑/删除（Popconfirm）。字段校验在 `ProductService.apply`（名称/分类必填、价格≥0、销量≥0、长度上限）；seed 不改已有商品。
- **自动浏览上报**：`ecommerce/frontend/src/App.jsx` 的 `ProductDetail` 用 `useEffect + reportedFor ref` 进入详情自动 `POST api/browse` 一次（防 StrictMode 双执行）；按钮显示「正在上报 / ✓已自动上报浏览 / 上报失败，点击重试」；不再要求用户点「浏览此商品（上报平台）」。上报成功后兴趣权重更新；用的还是原 `/api/browse`。
- **广告位真实 slotId**：`news-media` 与 `feed-media` 新增 `controller/SlotController.java`（`GET /api/slots` 读取自己的 `AdSlot`）；`AdProxyController.serve` 新增 `slotId` 参数，空则取本媒体第一个 `platformSlotId`，URL encode 后传给平台；平台 `AdServeController.serve` 对空 `slotId` 返回 400（媒体代理仍补默认值）。新闻/信息流前端不再硬编码 `news-banner-1`/`feed-card-1`，先 GET `api/slots` 再用 `platformSlotId`，并在 serve/impression/click 中带 `slotId`。
- **上传素材跨站展示**：`nginx/nginx.conf` 的线上子域名 server 与默认 server 都加了 `location /uploads/ { proxy_pass http://ecommerce:8081; }`；三个前端 Vite `server.proxy` 增加 `/uploads` → `:8081`。媒体直接端口模式（`localhost:8083/8084`）下 `mediaAssetUrl`（news/feed App 顶部局部函数）把 `/uploads/...` 重写到同主机 `:8081`；80 路径/生产子域名保持相对 URL（走 nginx）。上传时 `AdvertiserController.upload` 返回 `/uploads/<file>`，文件存在电商容器 `/app/uploads`（**没有卷，容器重建会丢**）。
- **时间显示（见 3.4）**：四个 `*Application.java` 的 `main` 开头 `TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))`；本地旧库的所有 timestamp 列已一次性 +8 小时（§9.2）。
- **媒体归属（阶段二提前完成，见 §1.5）**：`Impression` / `Click` 新增可空 `mediaMemberId`；`BillingService` 在记录事件时用 `mediaApiKey → Member.id` 填；旧事件按 `slotId` 回填（news 2、feed 3）；`ReportController.summary` 的 provider 曝光/点击与 `timeseries` 用 `mediaMemberId==provider.memberId` 过滤（admin 全量、advertiser 不变）。`/api/report/settlements` 原本就对 provider 按 media 过滤。阶段二其余加固也已完成，见 §1.5。
- **微光媒体主账号**：`SeedData` 增加 `provider_feed / 123456`（SLOT_PROVIDER, memberId=3）；`provider`（memberId=2）仍是新闻头条。平台登录页演示说明已加。
- **信息流点击反馈**：news/feed 的 `onAdClick` 改为检查 `res.data.result`：`OK` → `message.success('已记录点击')`；`DUPLICATE` → info；`FORWARD_FAILED`/其他失败 → 重置 `reported` 允许重试并提示「请稍后再点击广告重试」。**不是后端没记**，原来只是微光没有成功提示；并修了失败不可重试、文案错称「已本地记录」。

### 1.5 第三轮阶段二（可信计费与接口边界，已完成待验收）

- **计费一致性**：`ad-platform/.../service/BillingService.java`：`requestId/slotId/adId` 必填（`INVALID_REQUEST`）；仅 `APPROVED` 广告可记账（`AD_NOT_ACTIVE`）；`X-Api-Key` 必须对应 `MEDIA` 类型会员（`INVALID_MEDIA`）；预算不足/耗尽处理（`BUDGET_EXHAUSTED`，不足时只扣剩余预算、结算金额=实扣、预算不为负；CPM 每累计 1000 次曝光结算一次）。`billingLock` + `TransactionTemplate` 把查重/写事件/扣费/结算放同一事务并覆盖提交；`impression/click.request_id` 唯一约束兜底捕获 `DataIntegrityViolationException` 返回 `DUPLICATE`。`TrackingController` 安全解析 `adId`。
- **token 与签名**：`EventController.browse`、`AdServeController.serve`：token 非空但验签失败 → 401；空 token 保留 uid 演示路径。平台 `SignatureFilter` 只保护 `POST /api/events/browse`、`GET /api/ads/serve`、`POST /api/events/impression`、`POST /api/events/click`（OPTIONS 放行），从 `MemberRepository.findByApiKey` 取 secret，未知/缺失 Key 401，不再回退 `selfSecret`；`identity/*`、登录、管理后台不要求签名。四站 `ApiSigner` + `CrossSiteClient` 同步：签名串加入规范化 query string、校验时间戳 ±5 分钟。**四个后端必须一起部署，不能只升一个。**
- **报表口径**：沿用 `be5014b`：`summary/timeseries` 对 `SLOT_PROVIDER` 按事件 `mediaMemberId` 过滤；admin 全量、advertiser 自身不变；无归属旧事件只计 admin。
- 验证记录见 `PHASE3_PLAN.md §11`。本地测试残留：新增多个「阶段二-*」测试广告（含 CPM 1000 条曝光）、U001/U009 的测试兴趣标签等。

---

## 2. 不可触碰的硬约束

来自 `PLAN.md` / `PHASE2_PLAN.md` / `README.md` / `DEPLOY.md` / 用户反复确认：

1. **四站四库独立**：不合并数据库、不共享后台库；跨站只走 HTTP。阶段二起服务端调用的 `POST /api/events/browse`、`GET /api/ads/serve`、`POST /api/events/impression`、`POST /api/events/click` 已强制 HMAC（`X-Api-Key/X-Timestamp/X-Signature`；secret 来自 `MemberRepository`；±5 分钟；含规范化 query）；`identity/*` 等浏览器直连接口不要求签名。不要因此把数据库拼起来。
2. **部署契约**：后端端口 8081–8084；本地路径 `/shop/ /platform/ /news/ /feed/`；线上四子域名 + Nginx `map`；前端 `base:'./'`；构建输出到各后端 `static`——全部不改。直接端口是另外的本地入口，不要改坏路径模式。
3. **R1–R13 一个不删**：三角色 RBAC；固定演示账号 `admin`/`advertiser`/`provider`（密码 123456）保持；第三轮新增 `merchant`（电商商家，ADVERTISER，memberId=1）与 `provider_feed`（微光媒体主，SLOT_PROVIDER，memberId=3），密码同 `123456`；广告状态机（仅 APPROVED 分发、拒绝带原因）；素材上传与媒体展示；管理员兴趣校准与审计；CPC/CPM 结算；`requestId` 幂等；媒体带 uid/token 请求广告并回传匹配理由。
4. **身份契约**：`platformApiBase()` 推导逻辑、签名 token 决定 uid（禁手选 uid）保持；消费者三站各用 `shop_token`/`news_token`/`feed_token`，平台 `platformToken`，电商商家 `shop_merchant_token`，互不清空。
5. **localStorage 按域名/key 隔离**；平台退出只清 `platformToken/platformRole/platformUsername`；不许 `localStorage.clear()`。商家退出只清 `shop_merchant_token`。
6. **不做超纲**：不引入 CPA / SSO / OAuth2 / 消息队列；不引 Spring Security/BCrypt；不改固定演示密码；不换技术栈；图表不引入新图表库。新增依赖谨慎；`spring-boot-starter-test` 已在 `ad-platform/backend/pom.xml`（test scope），阶段三测试不新增依赖。
7. **接口只增不减**：新增查询参数保持兼容（分页接口约定：**不传 `page` 返回全量 List；传 `page` 返回 `{content,total,page,size}`**）；新增 JPA 列用 `ddl-auto: update`，seed/backfill 只填空值不覆盖已有数据；不要 `docker compose down -v` 清库。
8. **阶段验收节奏**：用户明确要求「一个阶段一个阶段执行，每执行一个阶段我要验收一次」。**当前阶段三已完成并本地验证，等待验收**；未获用户确认前不要开始超范围改动，也不要在回复里说阶段三已通过。用户报 bug 先修再请其继续验收。完整计划与记录见 `PHASE3_PLAN.md` §3–4、§11–§12。

---

## 3. 当前进度与状态

### 3.1 最近提交（由新到旧）

| 提交 | 内容 |
|---|---|
| `13bd28b` | **阶段6 安全与可靠性修复（2026-12-26）**：`IDENTITY_SECRET` 强制注入签名密钥；电商浏览 / 媒体站取广告必须登录且 uid 只取 token；管理员可 pause/resume/topup 全部广告；电商广告提交校验对齐平台并限制重试；浏览补报队头阻塞；标签目录冷启动；电商报表/标签鉴权（见 §3.2.14） |
| 本轮（`HEAD`，见 `git log -1`） | **第四阶段 4A 广告位管理闭环 + 首轮反馈修复**：媒体主在广告平台登录管理广告位（反馈后由媒体站迁入平台）、广告位新增/编辑/启停 + 平台登记同步、serve 归属与启停校验、平台管理员只读广告位页；修复电商图片（重建注入当前电商 jar）（见 §3.2.4–§3.2.5 / `PHASE4_PLAN.md §8`） |
| `a2c3ff5` | 阶段三验收反馈：信息流点赞/转发/评论真实持久化 + 评论数与真实明细一致；新闻打开详情 `views+1` 并同步列表/详情；种子只升级 legacy 行，不再重置真实计数（见 §3.2.3 / `PHASE3_PLAN.md §12.7`） |
| `5379eb2` | 用户验收反馈：同类图片按品类轮换 8 张、120 张 Pexels 照片重选；电商详情返回保留分页/筛选状态（见 `PHASE3_PLAN.md §12.6`） |
| `9f33bf7` | 阶段三：17 个 H2 自动化测试、四站构建与浏览器主链回归、README/交接文档更新；新闻 390px 分类胶囊溢出修复（见 `PHASE3_PLAN.md §12`） |
| `f97f070` | 阶段二验收反馈：电商顶栏移除「消费者/商家」切换；首页 Hero 压缩为紧凑横幅（桌面 168px / 移动 127px，装饰卡缩为两张小卡） |
| `f37be72` | 阶段二验收反馈：电商前端换风格为「清新现代生活方式商城」（薄荷冷白 + 翡翠绿 + 暖橙、白色轻盈顶栏、大圆角胶囊、绿色渐变 Hero/登录页）；商家表格补 `scroll.x` 防 390 溢出；仅 `ecommerce` 作用域 |
| `df4a3e7` | 阶段二验收反馈：修复计费方式 CPC/CPM 切换无选中反馈（保留 Segmented thumb 动画并改为下划线样式） |
| `8528230` | 阶段二验收反馈：投放工作台素材支持 URL 或上传投放图片（≤5MB，回填 `creativeUrl` + 预览） |
| `fb9d33a` | 阶段二验收反馈：兴趣档案 `allInterests` 按权重从大到小排序（同权重按 id 稳定） |
| `a763b0f` | 阶段二：计费必填/状态/媒体校验/预算截断/事务锁与并发幂等；HMAC 强制（query 规范化 + ±5min）；无效 token 401；`PHASE3_PLAN §11` |
| `0734e72` | 阶段一验收修复：四端口独立 origin 登录可用；news/feed 的 `mediaAssetUrl` 兼容直接端口的上传素材；`PHASE3_PLAN §10` |
| `be5014b` | 阶段一验收修复：`Impression/Click.mediaMemberId`；`BillingService` 写归属；`ReportController.summary/timeseries` 对 provider 按媒体过滤；回填旧事件 |
| `0f4c1cc` | 阶段一验收修复：新增 `provider_feed / 123456`（微光媒体主）；平台登录说明；`ProviderWorkbench` 写明媒体归属过滤 |
| `3b26d32` | 阶段一验收修复：feed/news 点击成功反馈+失败可重试；四个 `*Application.main` 设 Asia/Shanghai；本地旧库时间 +8h |
| `ba7fcfd` | 第三轮阶段一：商家账号/商家登录、商品 CRUD、自动浏览上报、真实 slotId、平台新建投放、上传素材跨站（nginx / Vite）|
| `7e22aa9` | 消费者三站独立登录页（`IdentityLoginPage` + `useIdentitySession` + `.idp*` 样式）|
| `bc721ce` | 广告平台前端「墨线 Focus」改版 + `console.css` 重写 |
| `fbc5d87` | 第 5 期信息流生产化 + 全站联调 |
| `4a7fa27` | 第 4 期新闻站生产化 |
| `9277b97` | 电商 8 张真实商品图 |
| `a8261b4` | 第 3 期电商生产化 + 上传校验 + nginx 6m |
| `2e46b58` 等 | 更早第 2 期平台化与部署修复，详见 `PHASE2_PLAN.md` |

### 3.2 各站现状要点（第三轮后）

- **电商**：消费者搜索/分类/价格区间/排序/分页、详情页、真实商品图（`public/products/`，相对路径 `products/xxx`，按名称 seed）。商家需 `merchant / 123456` 登录；商家可「商品管理 / 广告投放」；商品增删改查通过写权限校验。商家旧功能：广告创建、上传、状态筛选/分页、同步平台审核状态。`AdvertiserTokenProvider` 仍用平台 `advertiser` 账号自动取 token（**平台每次登录轮换 token**，见 §6.4）。
- **新闻**：门户化列表、分类、分页、正文/cover/author/source/publishedAt/views；`GET /api/slots`；广告请求带真实 slotId；事件代理；`onAdClick` 现已判定 result 并显示成功/重试。
- **信息流**：结构化字段（author/avatar/coverUrl/likes/comments）、q/tag/分页、封面、代理降级；`GET /api/slots`；`feed-card-1` 不再硬编码；点击成功 toast「已记录点击」，失败可重试。
- **广告平台**：见 §1.2。`AdvertiserWorkbench` 可新建投放；`ProviderWorkbench` 只有结算单/汇总（没有广告位 CRUD，`PLAN.md R10` 的广告位管理仍未做，已明确列为下一轮）；管理端总览/会员/审核/兴趣仍可用。
- **数据/DB**：
  - 本地 Docker 卷是「老库」，seed/backfill 只填空，不覆盖。本地有联调测试数据（`U001` 户外权重等旧痕迹、多条测试点击/结算），不要随便清库。
  - 本地本次已做：所有旧 timestamp +8h（§9.2）、`impression/click.media_member_id` 加列并回填（§9.4）。**不要再对本地库做一次同样的加 8 / 回填**。
  - 本地新增测试账号：`stage1_62n9o / Test123456`（uid U009，电商端注册）；平台测试账号 `merchant` / `provider_feed` 已 seed。旧测试账号 `lpcheck_3k497 / Test123456`（U008 等）也在。
  - 本地测试数据：广告 id 8（标题「阶段一平台投放-…」，PENDING，素材 `/uploads/…`）、id 9（标题「阶段一上传素材验收」，APPROVED，标签「素材测试」，素材 `/uploads/1797669565684_7-watch.jpg`）；U009 兴趣「素材测试」权重 10；ad 9 有多次测试点击/结算。`/uploads/1797669565684_7-watch.jpg` 只在运行中的电商容器 `/app/uploads` 里，**不在仓库**；电商容器重建就丢，需要就重新上传。
  - 阶段二测试残留：多个标题以「阶段二-」开头的测试广告（含 1 个 CPM 广告产生 1000 条曝光事件）、U001 的 `stage2-manual-check`、U009 的 `stage2-token-check` 等；报表数字因测试增长（约 admin imp≈1222+/click≈26+），属正常测试残留。**不要为了好看去清库或覆盖数据。**
  - 媒体结算归属：`provider` 只看到新闻头条（member2）；`provider_feed` 只看到微光信息流（member3）；`admin` 看全部。`/report/settlements` 原本就按媒体过滤；`summary`/`timeseries` 经 `be5014b` 后按 `mediaMemberId` 过滤。数字会随测试增长，阶段二验证时点值见 `PHASE3_PLAN.md §11.3`。
  - 演示数据量已扩容并真实化：电商商品、新闻文章、信息流动态各 500 条；启动时只补齐不足 500 的部分，不覆盖已有人手创建的数据。新增内容使用多品类真实感标题/描述/品牌/作者，配图为从 Pexels 下载到各站 `public/products/real/` 与 `public/covers/real/` 的 120 张本地真实照片；**同一品类/栏目内循环使用 8 张主体不同的照片**（数码覆盖手机/笔记本/耳机/手表/相机/平板/键盘/音箱，图书为 8 个不同阅读场景），不再因 `i % 8` 与品类下标重合而全类复用同一张。种子逻辑会按 `products/real/` / `covers/real/` 路径标记把旧机械数据原地改写，重启不回退。本地三站容器已注入新 jar，各 500 条、120 张图片 HTTP 200、分页/详情/图片加载均验证通过。

### 3.2.1 三站前端视觉打磨（2026-12-21，本地验证）

- 用户要求「用妙语/秒悟将电商、信息流、新闻平台的前端优化一下」。已确认 `meoo` CLI 无「一键优化本地前端」命令，当前目录也未绑定 Meoo 项目；未执行 `meoo deploy`、未绑定项目，按 `frontend-design` 规范在本地源码完成优化。
- 共享主题 `shared/frontend/theme.js`：新增独立的 `newsTheme`（报纸编辑风：纸白、深灰、经典红、衬线字体、硬边控件）和 `feedTheme`（柔和社交风：浅灰蓝、圆润卡片、靛紫到粉色渐变、胶囊控件）；电商主题保留并微调。三站 Ant Design 组件不再共用通用浅色主题。
- 共享样式 `styles.css` / `site-styles.css`：为三站加入背景纹理与 `--accent`；电商新增真实图片首屏拼贴、三张专题卡、商品图叠加渐变、价格货币符号缩小；新闻新增报头细线、栏目导航、头条标记与广告位红线；信息流新增话题故事入口、卡片圆角与封面比例、互动按钮与原生广告渐变条。
- 三站 `App.jsx`：电商用本地真实照片替换 Hero 装饰卡并新增专题区（保留详情返回隐藏 `ProductList` 的状态保持逻辑）；新闻新增栏目导航与首条「头条」版式；信息流新增可点击的话题故事入口，点击后与 Segmented 同步过滤。
- 验证：三站 `npm run build` + `mvn -DskipTests package` + jar 注入均通过；桌面 1440×900 与 390×844 均无页面级横向溢出；电商详情返回仍保持第 2 页，新闻栏目导航与广告位正常，信息流话题点击过滤正常；三站 console error 0，本地照片全部加载成功。
- 本地共享副本已同步；线上未部署，仍由用户在服务器执行部署脚本。

### 3.2.2 真实广告素材与多栏布局（2026-12-21，本地验证）

- 用户反馈：电商 Hero/专题图显示破图；新闻/信息流广告只是蓝色文字块；新闻/信息流像小程序单列，缺少真实网页的复杂布局。
- 电商图片：Hero 拼贴与专题卡由绝对路径 `/products/real/...` 改为相对路径 `products/real/...`，并加 `onError` 兜底；直接端口与 nginx `/shop/` 路径入口均加载成功。
- 广告素材：`ad-platform/backend/.../SeedData.java` 把 6 个种子广告从 `data:image/svg+xml` 文字横幅换成 `/products/real/...` 真实商品照；启动时只升级仍为文字 SVG 的旧广告，用户上传的 `/uploads/...` 素材绝不覆盖。DB 实测 12 条广告均已为真实图片路径。
- 新闻广告卡增加「精选商城 · 官方旗舰店」、真实图片、CTA「立即选购 →」；信息流广告卡增加店铺身份、真实封面、CTA，曝光/点击上报逻辑未改。
- **nginx 路由修复**：用户反馈新闻广告右侧仍显示「商业资讯」兜底。根因是 nginx 只代理了 `/uploads/`，`/products/real/...` 在本地路径模式落到默认 `location /` 返回纯文本，图片解码失败后触发兜底。`nginx/nginx.conf` 的子域名 server 与本地路径 server 均新增 `location /products/` 回源 `http://ecommerce:8081`；重启 nginx 后 `curl` 返回 `200 image/jpeg`，`localhost/news/` 与 `localhost/feed/` 广告图均 `naturalWidth=900`、无兜底。线上部署需同步更新 nginx 配置。
- 新闻站从 880px 单列扩为 1240px 门户双栏：左主栏新闻列表，右侧栏「今日热榜 / 编辑推荐 / 关于本刊」，栏目标题与广告横贯全宽。
- 信息流先扩为 1120px 双栏，后因与新闻门户结构雷同，再次改为独立的社区发现页：去掉右侧栏，改为「最新 / 热门」切换 + 横向 TRENDING 标签条 + 双列瀑布流动态卡；原生广告跨列插入，热门模式按转发数即时排序。与新闻的「主列表 + 右侧栏」门户结构明显区分。
- 验证：四站 `npm run build`（三站前端）+ 四后端 `mvn -DskipTests package` + 四个 jar 注入均通过；广告 serve 返回真实图片且 HTTP 加载成功；桌面 1440×900 与 390×844 均无页面级横向溢出；console error 0。线上未部署。

### 3.2.3 真实互动与阅读计数（2026-12-22，本地验证）

- **用户反馈**：页面的转发/评论/赞和新闻阅读数只是静态种子，真实用户操作不会变化。
- **根因**：
  - `feed-media/frontend/src/App.jsx` 的 `PostCard` 按钮无任何 `onClick`，且「转发」错误显示 `item.likes`；后端无互动表/接口，`Content` 没有 `shares` 字段。
  - 新闻 `views` 无递增接口，打开详情不发请求。
  - 两站 `SeedData.upgradeLegacyGenerated` 条件含 `cover.startsWith("covers/real/")`，每次启动都重写已真实化行，会重置 likes/comments/publishedAt（新闻还有 views）。
  - 评论按钮原显示种子伪造评论数，与真实评论明细不一致。
- **改动（后端）**：
  - `feed-media/backend`：新增实体/表 `ContentLike`（`content_like`）、`ContentShare`（`content_share`）、`FeedComment`（`feed_comment`）与对应 Repository；`Content` 新增 `shares` 列与 `@Transient likedByMe/sharedByMe`；新增 `config/PlatformIdentity.java`（经 `CrossSiteClient` 调平台 `/api/identity/me?token=` 取可信 `uid/username`，无效返回 null）。
  - `FeedInteractionService.java`：`toggleLike` / `toggleShare`（事务内按 `(contentId,uid)` 唯一约束切换，原子 JPQL 增减 `likes/shares`）；`addComment`（1–500 字，保存后 `countByContentId` 并用 `ContentRepository.setComments` 使 `comments` 恒等于真实评论条数）；`comments`、`liked`、`shared` 查询。
  - `feed-media/.../controller/ContentController.java`：新增 `POST /api/content/{id}/like`、`POST /api/content/{id}/share`、`GET /api/content/{id}/comments`、`POST /api/content/{id}/comments`；列表/详情支持 `token`，返回 `likedByMe/sharedByMe`；写接口无效/缺失 token 401，空评论或过长 400。原 `GET /api/content`（无 page 返回 List）等接口保持兼容。
  - `news-media/backend`：`ContentRepository.incrementViews`（`@Modifying(clearAutomatically=true)`，JPQL `views+1`）；新增 `config/PlatformIdentity.java`；`ContentController` 新增 `POST /api/content/{id}/view`（`@Transactional`，必须有效平台身份否则 401，内容不存在 404，返回最新 `views`）。
- **改动（前端）**：
  - 信息流 `PostCard({ item, token, onPatch })`：赞/转发按钮带 loading、`.is-active` 选中态与切换；评论按钮打开 Modal（加载 `GET comments`、空态、TextArea + 发布评论、toast「评论已发布」）；所有成功响应通过 `patchItem` 更新父列表对应字段；初始列表请求带 `token`，依赖加入 `token` 以在登录后刷新个人状态。
  - 新闻 `App.jsx`：新增 `openDetail(item)` 统一所有详情入口（列表 `onOpen`、热榜、编辑推荐），打开即 `POST api/content/{id}/view`，成功后同步更新 `detail.views` 与列表中该条 `views`（401 提示重新登录）。
  - 共享样式 `shared/frontend/site-styles.css` 追加 `body[data-site="feed"]` 作用域的 `.feed-actions .is-active` 与 `.feed-comment*` 样式；已 `node scripts/sync-frontend-shared.mjs` 同步四站副本。
- **种子与数据**：
  - 信息流/新闻 `SeedData.upgradeLegacyGenerated` 只对 `legacy` 旧模板行改写，不再每次启动重写 `covers/real/` 行；信息流 `applyRealPost` 增加 `shares` 种子（`8 + (i*13)%260`），`comments` 初始 0；`backfill()` 仅首次对 `shares==null` 补基线（`10 + (id*17+3)%260`）；新闻 `applyRealArticle` 的演示 `views` 保留初始值。
  - 本地一次性评论对齐（已执行，仅一次）：`UPDATE content c SET comments = (SELECT count(*)::int FROM feed_comment f WHERE f.content_id = c.id);`。现 500 条动态中 3 条有真实评论（12/13/14 各 1 条），其余 0。
- **验证（真实 HTTP）**：
  - 身份 `stage1_62n9o / Test123456`（U009）→ `/api/identity/login`；feed 列表带 token 返回 `likedByMe/sharedByMe`。
  - content 12：likes `50→51→50`（重复点取消）；share `217→218`；comment 新增 id 1；无效 token 401；空评论 400。
  - news content 5：views `800→801→802`（增量接口 + 事务修复后），无效 token 401。
  - 重启 feed/news 容器后：content 12 `51 赞/1 评论/218 转发` 与 `likedByMe/sharedByMe=true`、评论列表 1 条、news 5 `views=802` 保持不变——种子不再覆盖真实计数。
- **验证（真实浏览器/CDP）**：
  - 无头 Chrome 新 profile 以 U009 登录微光，选第 3 张卡 content 14（初始 `108 赞 / 0 评论 / 251 转发`）：点「赞」→ `109 赞` 且按钮 active；点「转发」→ `252 转发` 且 active；点「评论」弹窗空态 → 输入发布 → 弹窗显示 1 条真实评论、卡片变 `1 评论`、toast「评论已发布」。
  - 新闻首条打开详情：列表与弹窗「阅读」由 `803→804`；两站 console error 0。
  - 实机截图：`design-proposals/final/stage3-feedback-feed-interaction.png`、`design-proposals/final/stage3-feedback-news-view.png`。
- **口径说明**：`likes` / `shares` 保留演示基线（种子或首次回填的初始值），真实点赞/转发在基线上切换增减并持久化；`comments` 已与真实评论明细条数完全一致。不要再次执行评论对齐 SQL 之外的其他数据迁移，也不要重复跑本轮 SQL（重复执行不会错但属多余）。
- **测试残留（本地库，勿当 bug）**：content 12 `51 赞/1 评论/218 转发`、13 `80 赞/1 评论/235 转发`、14 `109 赞/1 评论/252 转发`；`feed_comment` id 1（12）、2（13）、3（14），均 U009；news content 5 `views=804`；`content_like` / `content_share` 各 3 行（U009）。不清库/不重置。

### 3.2.4 阶段 4A：广告位管理闭环（2026-12-22，本地验证，待用户验收）

> **历史初版（已被 §3.2.5 取代）**：本节当时“媒体站媒体主入口 / `ProviderSlots.jsx`”已在首轮验收反馈中移除；广告位管理 UI 现在广告平台。媒体后端 provider API、平台登记与 serve 校验仍然有效。不要把媒体站入口加回来。

- **目标/依据**：补 `PLAN.md` R10 欠账。用户已宣布第三阶段圆满并批准第四阶段计划（`PHASE4_PLAN.md`），本轮只做 4A；4B/4C 未开始。
- **数据/平台**：
  - 平台新增 `platform_slot` 表（`PlatformSlot`：`slotKey` 唯一、`mediaMemberId`、`name`、`size`、`enabled`、`updatedAt`）+ `PlatformSlotRepository`；`SeedData` 预置 `news-banner-1 → member 2`、`feed-card-1 → member 3`。
  - 平台新增 `MediaSlotController` `POST /api/media/slots/sync`（只信 `X-Api-Key` 解析的 MEDIA 会员；按 slotKey upsert；归属不符 403；名称≤40/尺寸≤20）；`SignatureFilter.PROTECTED_PATHS` 加入该路径（继续 HMAC+时间窗）。
  - 平台新增 `AdminSlotController` `GET /api/admin/slots`（仅 ADMIN，返回全部登记广告位按 mediaMemberId/id 排序）。
  - `AdServeController.serve` 新增 `@RequestHeader X-Api-Key` 校验：非 MEDIA 会员 403；按 `slotId` 查 `PlatformSlot`，不存在或非启用返回 200 `{ad:null,uid,identifiedBy,reason:"slot_unavailable"}`；存在但 `platformSlot.mediaMemberId != 调用媒体.id` 返回 403；启用且归属匹配才走原 `AdServeService.serve(uid, slotId)`。`ad:null` 改用 `LinkedHashMap`（避免 `Map.of` 空值 NPE）。空 `slotId` 仍 400。
- **媒体后端（news/feed 各自一份）**：`AdSlot` 增加 `enabled`（null 视为启用）与 `updatedAt`，`SeedData` 启动只补空值；`GET /api/slots` 只返回启用广告位（字段只增）。新增 `config/ProviderAuth`（调平台 `GET /api/auth/me`，要求 `SLOT_PROVIDER` 且 memberId == `site.owner-member-id`；无/失效/消费者 token 401，他媒体主或非媒体主角色 403）、`config/SlotPlatformSync`（`@EventListener(ApplicationReadyEvent)` 启动同步全部，平台不可达打 warn，等下次启动/更新重试；`sync(slot)` 供创建/修改立即调用，签名走 `CrossSiteClient`）、`controller/ProviderSlotController`：`GET/POST/PUT /api/provider/slots`（新增生成 `news-slot-` / `feed-slot-` + 8 位 hex；不提供 DELETE，用停用；`application.yml` 增加 `site.owner-member-id` news=2、feed=3）。
- **媒体前端/共享（首轮历史，已废弃）**：新增 `shared/frontend/ProviderSlots.jsx`（`useProviderSession` 独立存储 `news_provider_token`/`feed_provider_token`；`ProviderLoginPage`；`ProviderSlotsPanel` 列表/新增/编辑/启用 Switch）；`IdentityLoginPage` 新增 `providerEntry` prop，新闻/信息流读者登录页显示「我是媒体主，前往广告位管理」；news/feed `App.jsx` 用 `news_portal`/`feed_portal` 切换读者/媒体主，不混 token；共享 `site-styles.css` 增加 news/feed 作用域的媒体主登录/后台布局。
- **平台前端**：新增 `pages/SlotAdmin.jsx`；`App.jsx` 管理端导航增加「广告位」（`/slots`，`AppstoreOutlined`），仅 ADMIN 角色；只读展示全部登记广告位及所属媒体/尺寸/状态/最近同步。
- **构建/部署**：共享同步 8 文件；`ad-platform`、`news-media`、`feed-media` 前端 build 通过，三个后端 `mvn -q -DskipTests package` 通过；平台 jar 先注入/重启，再注入/重启 news/feed jar；四站均 200。既有 `ad-platform` 17 例测试 `mvn test` 退出码 0。本地首次部署遇 Docker Desktop 引擎无响应（`docker cp/ps` 卡住、DB/电商/nginx 容器此前已退出）；重启 Docker Desktop 进程并 `docker compose up -d`（未 `down -v`）恢复 9 容器，再重新按顺序注入 4A jar。**本地 Docker 最终健康，不要重复恢复操作。**
- **真实 HTTP 验收 28/28 PASS**（`verify4a.mjs`，临时已删）：provider/provider_feed 各只列本媒体广告位；news/feed provider token 互调对方 provider API 均 403；消费者 token 401、无 token 401。news provider 创建 `阶段4A-右栏广告位` → id2、slotKey `news-slot-f9d858a7`；平台 `/api/admin/slots` 立即见归属 member2；空名称 400。无签名 sync 401；用 feed 媒体签名调平台 sync 抢改 news slotKey 403。修复命名/尺寸后平台同步反映；news 公共 list 含新启用 slot；经 news 代理 serve 新 slot 返回 adId1。平台直连签名：feed key 请求 news slot → 403 `该广告位不属于当前媒体`；news key 请求自己 slot → 200。停用后平台同步 `enabled=false`、公共 list 隐藏、news 代理 serve 返回 `{ad:null,reason:"slot_unavailable"}`；重新启用后恢复；seed `news-banner-1` 与 `feed-card-1` serve 仍正常。广告商 token 访问 `/api/admin/slots` 403。
- **浏览器验收（CDP，`console error=0`；首轮历史，媒体站入口已移除，最新验证见 §3.2.5）**：新闻读者登录页出现「我是媒体主，前往广告位管理」→ 媒体主登录页（演示账号 `provider / 123456`、切回读者入口）→ 登录后后台已有 2 个广告位；UI 新增 `阶段4A-UI右栏位`（slotKey `news-slot-612af0fd`）→ 编辑 `阶段4A-UI右栏位-已改 / 320x100` → Switch 停用；平台管理员页看到 `停用`。修复首版 provider 表格 1440 下“操作”列被横向裁切：收紧列宽（56/96/176/100/148/82）并改 `scroll={{x:720}}`；复验 `tableScrollWidth=798 == tableClientWidth=798`，编辑按钮 right=1103 < 卡片 right=1144；news/feed provider 在 390 下 `overflow=false`。信息流读者登录页同样有媒体主入口，`provider_feed / 123456` 登录后仅见 `feed-card-1`，跨站取新闻 provider 数据 403。平台管理员导航含「广告位」，`#/slots` 显示 4 条，390 无横向溢出。
- **测试残留（本地，勿清库/勿当 bug）**：news `slot` id=2 `news-slot-f9d858a7`「阶段4A-右栏广告位-已改名」300x600 启用；id=3 `news-slot-612af0fd`「阶段4A-UI右栏位-已改」320x100 停用；`platform_slot` 4 行（#1 news-banner-1/m2、#2 feed-card-1/m3、#3 news-slot-f9d858a7/m2、#4 news-slot-612af0fd/m2）；feed slot 仍只有 id=1。未产生新曝光/点击/结算，仅若干 serve `ad_request_log`。测试期间多次重新登录过 provider/provider_feed/admin，token 以最新登录为准。
- **截图**：`design-proposals/final/stage4a-news-provider-login.png`、`stage4a-news-provider-slots.png`、`stage4a-feed-provider-slots.png`、`stage4a-platform-admin-slots.png`。
- **已知边界/上线注意**：媒体主停用广告位后公共列表隐藏；消费者前端取第一个启用广告位（按 id 升序，当前默认 seed `news-banner-1` / `feed-card-1`），因此停用非首个启用广告位不会改变当前页面展示，但该 slot 已不可被请求；没有按 slot 差异化投放策略（4B 范围）。**注：此段“取第一个启用广告位”已被 §3.2.6 的按 `placement` 版位渲染取代（顶部/右栏/内联），不要按旧行为改回。** 不做删除用停用保留历史。未改电商站。上线时平台/news/feed 后端需一起升级：平台先启动建 `platform_slot` 并补 seed，媒体启动自动补 `slot.enabled/updated_at` 并在 `ApplicationReadyEvent` 同步；若媒体先于平台 ready，启动同步会打 warn，重启媒体或任意广告位编辑会重试。全新/老库无需额外手工 SQL（若旧库 `slot` 无 enabled 列，Hibernate 自动加并由 SeedData 补 true）。回滚：`git revert <4A 提交>`，新表可保留。

### 3.2.5 4A 首轮验收反馈修复（2026-12-22，重要，待用户复验）

用户反馈：「现在所有图片都不见了，广告位的编辑应该在广告平台吧，不应该在媒体网站」。

- **反馈一：所有商品图片消失（已修复）**：
  - 根因：中午 Docker Desktop 恢复时 `docker compose up -d` 把容器按镜像**重建**（`docker inspect` Created = `2026-12-22T04:18:33Z`），`ad-system-ecommerce-1:/app/app.jar` 回到 2026-12-16 的旧 jar（55.7MB，缺 `/products/real/*`），导致 `/shop/products/real/gadget-01.jpg` 等返回 404 JSON，列表接口仍 200（界面只剩占位色块）；nginx 是 bind mount 当前配置，`/products/` 路由是对的。**不是图片源码丢失，也不是 4A 代码改动。**
  - 修复：从当前源码重新 `ecommerce/frontend` `npm run build` + `ecommerce/backend` `mvn -q -DskipTests package`，`docker cp` 当前 jar（约 63.1MB）到 `ad-system-ecommerce-1:/app/app.jar` 并重启。
  - 验证：`/shop/products/real/gadget-01.jpg`、`:8081/products/real/gadget-01.jpg`、`/products/real/gadget-01.jpg` 均 200 `image/jpeg` 47036B；无头浏览器未登录登录页 `/shop/` 3/3 张图片 `naturalWidth>0`（367/550/800）；以 `stage1_62n9o / Test123456` 登录后商品列表 **18/18 张图片加载成功、0 broken**；`GET /shop/api/products?page=0&size=200` 前 100 条共 48 个不同 `imageUrl` 全部 200 `image/*`（0 失败）；console error 0。截图 `design-proposals/final/stage4a-shop-images-restored.png` 已换成登录后的商品列表。
  - 提醒：以后 `docker compose up -d` 后先确认四容器 `/app/app.jar` 是当前 jar（时间/大小），旧镜像会丢当前注入代码；当前四容器都已重新注入当前构建 jar（电商已重建）。
- **反馈二：广告位编辑应在广告平台（已迁移）**：
  - **媒体站侧全部移除**：删除 `shared/frontend/ProviderSlots.jsx` 及四站 `src/shared/ProviderSlots.jsx`（同步脚本最终 7 文件）；`shared/frontend/IdentityLogin.jsx` 移除 `providerEntry` prop 与「我是媒体主，前往广告位管理」按钮；news/feed `App.jsx` 移除 `news_portal`/`feed_portal`、`useProviderSession`、`ProviderLoginPage`、`ProviderSlotsPanel` 相关代码；共享 CSS 移除 news/feed 的 `.idp-merchant`/`.provider-slots*` 块。新闻/信息流消费者登录页只剩读者登录（浏览器验证无 `idp-provider-entry`、无「我是媒体主」）。旧 `news_provider_token`/`feed_provider_token`/`news_portal`/`feed_portal` 若留浏览器 localStorage 也不再被读写。
  - **平台侧新增**：`ad-platform/frontend/src/pages/ProviderSlotAdmin.jsx`。`ad-platform/frontend/src/App.jsx`：`SLOT_PROVIDER` 导航新增「广告位管理」(`/slots`)（组内有结算中心）；`HOME.SLOT_PROVIDER='/slots'`（provider 登录直接进入广告位管理）；`/slots` 路由按角色渲染：`ADMIN → SlotAdmin`（只读），`SLOT_PROVIDER → ProviderSlotAdmin`（可编辑）。登录账号仍是 `provider / 123456`（新闻 member2）、`provider_feed / 123456`（微光 member3）。
  - 平台页加载时调同源 `/auth/me` 取 `memberId`（兼容刷新后 localStorage 无 memberId），映射 2→news、3→feed；随后带平台 token `X-Token` 调媒体后端 `/api/provider/slots`。`providerSlotsApiBase` 兼容：直连端口（8082→8083/8084）、路径（`/news/api`、`/feed/api`）、子域（`news.<domain>`/`feed.<domain>`）。媒体后端 `ProviderAuth`/`ProviderSlotController`/`SlotPlatformSync` **未改**：仍校验 SLOT_PROVIDER + 归属 memberId，数据仍落各自媒体库并同步 `platform_slot`；四站四库不变。
  - 管理员 `admin / #/slots` 仍走只读 `SlotAdmin`（4 条、无 Switch）。
  - **浏览器验证（无头 Chrome，console error 0）**：
    - 路径模式 `http://localhost/platform/#/login` 用 `provider` 登录 → 自动 `#/slots`：标题「广告位管理」，3 条新闻广告位；Switch 停用 `阶段4A-右栏广告位-已改名`（aria-checked=false，updatedAt 13:01）再启用（true）；编辑为 `阶段4A-右栏广告位-平台验证 / 300x250` 成功，再通过 UI 改回 `阶段4A-右栏广告位-已改名 / 300x600`；390px `inner=scroll=390` 无溢出。
    - 直连端口 `http://localhost:8082/#/login` 用 `provider` 登录 → 3 条新闻 slot、无加载错误；用 `provider_feed` 登录 → 仅 `feed-card-1`，页面文案含「管理微光信息流的广告位」；390 无溢出，跨域请求无 CORS/console 错误。
    - 平台 `admin` → `#/slots` 显示只读 4 条（无 Switch，标题区为「媒体站登记到平台的广告位及其归属」），导航仍是管理员 7 项。
    - 媒体站消费者登录页无媒体主入口（news/feed 均验证）；电商 `/shop/` 浏览器 3/3 图片加载成功。
  - 数据还原：管理员 API `GET /api/admin/slots` 仍 4 行，`news-slot-f9d858a7`「阶段4A-右栏广告位-已改名 / 300x600 / 启用」、`news-slot-612af0fd`「阶段4A-UI右栏位-已改 / 320x100 / 停用」；仅 news slot#2 `updated_at` 变 13:01；未新增曝光/点击/结算。测试残留仍是 §3.2.4 的 id1/2/3 + feed id1。
  - 截图：`design-proposals/final/stage4a-platform-provider-slots.png`（平台-新闻广告位管理）、`stage4a-platform-provider-feed-slots.png`（平台-微光广告位管理）、`stage4a-platform-admin-slots.png`（管理员只读）、`stage4a-shop-images-restored.png`（电商图片恢复）。旧 `stage4a-news-provider-login.png` / `stage4a-news-provider-slots.png` / `stage4a-feed-provider-slots.png` 已删除（勿再引用）。
- **构建/部署**：修改后四站前端都重新 `npm run build`、四站后端都重新 `mvn -q -DskipTests package`；四 jar 全部 `docker cp` 重新注入并重启（platform/ecommerce 先 ready，再重启 news/feed）。后端 Java 类无新增改动（仅平台前端/媒体前端+共享），4A 的 28 项 HTTP 与 17 例测试结论仍有效；最新浏览器回归如上。四站 200。

### 3.2.6 第二轮验收反馈：广告位绑定真实展示位置（2026-12-22，待用户复验）

用户反馈：“这个新增广告位的话，实际上是你想让它在哪就在哪吗，那个右栏广告位新闻平台也看不到”。

- **确认缺口**：4A 初版只有 name/size/enabled；广告位只是登记数据，新闻前端只取第一个启用 slot 放在顶部，所以名为“右栏”的广告位即使启用也不会在新闻页出现。名称不是真实位置。本次新增 `placement`（展示位置）并让页面按版位实际渲染；**没有自由坐标，只能选媒体提供的真实版位**。
- **数据/后端**：
  - `AdSlot`（news/feed）和 `PlatformSlot` 新增 `placement` 列（Hibernate 自动加）。新闻允许 `home-top`（首页顶部横幅）/ `home-right`（首页右栏）；信息流允许 `feed-inline`（首条动态后）。seed 自动补 `news-banner-1→home-top`、`feed-card-1→feed-inline`，平台 seed 同样补；本地测试 news slot id2/id3 通过 provider API PUT 设为 `home-right`（并同步平台）。
  - news/feed `ProviderSlotController` POST/PUT 校验 placement（非法 400；POST 缺省兼容旧客户端默认 `home-top`/`feed-inline`，PUT 省略保留原值）；`SlotPlatformSync` 同步带 placement；公共 `GET /api/slots` 只返回启用且字段含 placement。平台 `MediaSlotController` 接收并保存 placement（旧媒体不发时保留原值）；`AdminSlotController` 返回 placement。
  - 没有改 `serve` 算法：每个启用 slot 仍由既有媒体代理带真实 slotId 请求平台 serve；同一版位多个启用 slot 都会各自请求并渲染。
- **平台前端**：`ProviderSlotAdmin.jsx` 列表增加「展示位置」列；新增/编辑 Modal 增加必选「展示位置」Select（新闻两个选项/信息流一个）；提交/停用切换都带 placement；名称/尺寸输入加 `autoComplete="off"`。管理员 `SlotAdmin.jsx` 增加只读「展示位置」列。
- **媒体前端**：新闻 App 统一读 `/api/slots`；`AdBanner` 改为接收具体 slot；所有启用 `home-top` 渲染顶部、所有启用 `home-right` 渲染右侧栏（新 `.news-ad-rail` 竖向卡样式 300px 宽、上图下文）；不再“取第一个”。信息流 App 同样统一读 slots，`AdCard` 接收具体 slot，所有启用 `feed-inline` 渲染在首条动态后。保留“旧数据完全没有 placement 时 first-enabled 兜底”。共享 `site-styles.css` 增 `.news-ad-rail` 规则（已 sync）。
- **验证**：
  - API：`POST /news/api/provider/slots` `placement:"nowhere"` → 400 `展示位置无效，可选：home-top（首页顶部横幅）/ home-right（首页右栏）`；PUT `/news/api/provider/slots/2`、`/3` 设 home-right → 200 并同步；`GET /news/api/slots` → id1 home-top，id2 home-right（id3 停用不返回）；`GET /feed/api/slots` → feed-inline；管理员 `/api/admin/slots` 5 行均带 placement。
  - 浏览器（CDP，console error 0）：新闻 `stage1_62n9o` 登录 → 顶部 `.news-ad` 1 + 右侧栏 `.news-ad-rail` 1（300×322，位于侧栏 x=1024,y=502，图片加载成功）；新闻 390px `inner=scroll=390` 无溢出。
  - 平台 `provider`：表头 `["ID","平台广告位 ID","广告位名称","尺寸","展示位置","状态","最近同步","操作"]`；id2/id3 行显示「首页右栏」；新增 Modal 默认「首页顶部横幅」，可展开选择「首页右栏（新闻页右侧栏）」；UI 创建 `阶段4A-右栏新增验证 / 300x250` → #4 `news-slot-eebeaff7`、展示位置首页右栏；随后新闻页 `.news-ad-rail` 变 2 张（y=502、841，均 300×322，有图）；平台把 #4 Switch 停用后新闻右栏回 1 张。信息流登录后 `.feed-ad` 仍 1 张。
  - 管理员 `admin` `#/slots`：表头含「展示位置」，5 行，无 Switch；`provider_feed` 平台页只 `feed-card-1`，展示位置「信息流原生卡片」。
  - `mvn -q -f ad-platform/backend/pom.xml test` 退出码 0（17 例全过）；四站前端/后端重新 build、四 jar 注入重启（platform/ecommerce 先 ready，再 news/feed），四站 200。
- **最新测试残留（本地，勿清库）**：news slot id4 `news-slot-eebeaff7`「阶段4A-右栏新增验证」300x250 `placement=home-right`、**停用**；`platform_slot` 现 5 行；news id1 home-top、id2/id3 home-right（id2 启用、id3 停用）；feed id1 feed-inline。当前新闻顶部 1 张 + 右栏 1 张；信息流首条动态后 1 张。
- **截图（已更新）**：`stage4a-news-right-rail.png`、`stage4a-news-two-right-rail-ads.png`、`stage4a-platform-placement-modal.png`、`stage4a-platform-provider-slots.png`、`stage4a-platform-provider-feed-slots.png`、`stage4a-platform-admin-slots.png`。
- **重要**：§3.2.4/§3.2.5 里“前端取第一个启用广告位”“右栏只是名字不显示”的描述已过时，以本节/`PHASE4_PLAN.md §8.7` 为准。

### 3.2.7 第三轮验收反馈：降低广告密度、样式多样、信息流空白小广告位（2026-12-22，待用户复验）

用户反馈：“右侧栏可以往下点，感觉这样广告太密集了，广告不用都是一张图片，多样化点。信息流页面的一些空白页面可以增加一个小小的广告位”。

- **新闻右栏下移 + 改紧凑卡**：`news-media/frontend/src/App.jsx` 把 `rightSlots` 渲染位置从 `<aside>` 第一个移到「今日热榜」Card 之后（顺序：今日热榜 → 右栏广告 → 编辑推荐 → 关于本刊）；`shared/frontend/site-styles.css` 的 `.news-ad-rail` 由“上图下文 300×322 大卡”改为**紧凑横向小卡**：300×166，右侧 76×76 小缩略图、左侧 15px 标题/短理由/小CTA、隐藏 sponsor 小字。顶部 banner 样式未变。390 仍 `inner=scroll=390` 无溢出。
- **信息流新增真实小广告版位 `feed-spot`**：
  - feed `SeedData` 幂等新增 `feed-spot-1`（名称「发现页故事栏小广告」，尺寸 `320x120`，placement `feed-spot`，默认启用；`slot` 表现有 2 行：id1 feed-inline、id2 feed-spot）。
  - ad-platform `SeedData` 幂等登记平台 `feed-spot-1`（mediaMemberId=3，placement feed-spot）；`platform_slot` 现 6 行。
  - feed `ProviderSlotController` 允许版位加 `feed-spot`；feed 出现在 `ProviderSlotAdmin` 的展示位置 Select（「发现页故事栏右侧小广告位」）和列表/管理员标签里。
  - feed `App.jsx` 把 `.feed-stories` 与 `.feed-spot` 包进 `.feed-stories-row`；`AdCard` 增 `variant='spot'`：紧凑横向卡 `推广 · 小卡` + 14px 标题 + 短理由 + 64×64 缩略图 + 小CTA，与首条动态后的 `feed-inline` 大卡并存（1 大 + 1 小）。无 slot 不占位。
  - CSS 新增 `.feed-stories-row/.feed-spot/.feed-ad-spot`（≤900px 故事栏与 spot 竖排，spot 满宽）；顺带修复 390 溢出：`.feed-stories` 原 `margin-left/right:-8px` 在 flex 行里撑到 398，在 `.feed-stories-row .feed-stories` 重置为 0，复验 `inner=scroll=390`。
  - 未新增表/列；spot 与 inline 都用既有 `/api/ads/serve`、曝光/点击上报，计费不变。
- **验证**：
  - 1440 CDP：新闻侧栏顺序 `["今日热榜","news-ad news-ad-rail","编辑推荐","关于本刊"]`，rail top 858 > 热榜 bottom 842，rail 300×166，缩略图 76×76 naturalWidth=900，顶部 banner 1 张。
  - 信息流：`.feed-stories-row` 存在，storiesRight=946、spotLeft=964（并排在故事圆圈右侧），spot 300×134，inlineAds=1、spotAds=1，spot 缩略图 64×64 naturalWidth=900，文案「推广 · 小卡 | 精选商城 | 旗舰手机 Pro 限时特惠 | 兴趣标签: 手机 | 立即选购 →」；390 `inner=scroll=390`、spotW=374。
  - `provider_feed` 平台页：2 行（`feed-card-1`/`feed-spot-1`），新增 Modal 展示位置下拉为 `["信息流原生卡片（首条动态后）","发现页故事栏右侧小广告位"]`。
  - 四站前端/后端 build、四 jar 注入重启（platform/ecommerce 先 ready，news/feed 后），四站 200；`mvn -q -f ad-platform/backend/pom.xml test` exit 0（17 例）；console error 0。
- **最新残留（本地，勿清库）**：feed slot id2 `feed-spot-1` 启用（新增种子）；platform_slot 6 行（#6 `feed-spot-1`）；news 不变。未新增曝光/点击/结算。
- **截图**：`stage4a-news-right-rail.png`（已替换为下移后紧凑小卡）、`stage4a-feed-small-spot.png`、`stage4a-platform-feed-spot-option.png`；`stage4a-news-two-right-rail-ads.png` 是第二轮旧大卡版式历史图；其余截图保留。§3.2.6 的右栏大卡/“平台 5 行”描述已被本节替代。

### 3.2.8 第四轮验收反馈：同页多个版位不重复同一广告（2026-12-22，待用户复验）

用户反馈：“两个位置的广告现在图片一样感觉不是很好，你觉得是改成两张不一样的图片还是第二个广告位展示兴趣标签第二的广告，现实中是怎么做的”。

- **建议/结论**：不要把“兴趣第二”硬绑给第二个广告位（兴趣权重有并列、广告多标签，排名不稳定）。现实中各版位独立请求/竞价（相关性 × 出价/eCPM、预算 pacing、频控、版位素材尺寸兼容），同页会做**去重/频控**；同 campaign/素材同页不重复，不同尺寸需不同比例素材。演示里采用最小合理实现：首版位取最高分，后续版位带已展示 `adId` 请求，平台跳过已展示广告再选下一候选（仍基于兴趣相关得分），图片不同、计费不变。
- **实现**：
  - 平台 `AdServeService`：新增 `serve(uid, slotId, Set<Long> excludeAdIds)` 重载（旧 2 参保留）；候选按 id 稳定排序；跳过 excluded；候选不足返回 null（不强行复用同一广告）；兜底也跳过 excluded。按数据质量过滤：含 `?` 的脏 `user_interest.tag` 不参与权重；title/targetTags 含 `?` 或 title/creative 空的广告不进候选。此过滤使 U009 的历史 `????` 脏兴趣（权重 10）和 ad9 乱码广告（标题 `?????????`）不再被选中，**未删库**。
  - 平台 `AdServeController.serve`：新增可选 `excludeAdIds`（逗号分隔，非法忽略）；旧调用不传保持原行为。媒体 news/feed `AdProxyController`：新增 `excludeAdIds` 透传，**只保留 `[0-9,]` 后原样拼 query**。踩坑：若先 URLEncoder 编码逗号 `%2C`，`CrossSiteClient` 的 RestTemplate 会二次编码，导致平台 401 `invalid signature`、媒体返回 `degraded`；修复后 `excludeAdIds=1,2` 正常 200 返回 ad3。
  - news/feed 前端 App 模块级队列：`serveSlotAd(params)` 把 `pageUsedAdIds.join(',')` 作为 `excludeAdIds` 串行请求，收集返回 adId；`AdBanner`/`AdCard` 统一调用。视图切换重置（news `uid|token`；feed `uid|token|q|tag|page|size`）。同页 `home-top→home-right`、`feed-spot→feed-inline` 依次取不同候选。feed 登录后内容二次加载会存在临时 AdCard 挂载消耗一个候选：登录后 inline 得 ad3（无线耳机），刷新后 inline 得 ad2（笔记本）；均与 spot ad1 不同且健康。news 稳定 top ad1→rail ad2。
- **验证**：
  - API：U009：news-banner-1→ad1（旗舰手机）；news-slot-f9d858a7 `excludeAdIds=1`→ad2（轻薄笔记本）；`excludeAdIds=1,2`→ad3（validate 媒体代理签名正常，不再 degraded）；feed-spot-1→ad1；feed-card-1 exclude1→ad2；exclude1,2→ad3。
  - 浏览器 1440 CDP（console error 0）：新闻顶部「旗舰手机 Pro 限时特惠 / gadget-01」、右栏「轻薄笔记本 开学季 / gadget-02」；信息流 spot「旗舰手机 / gadget-01」、inline「无线耳机 音质之选 / gadget-03」；标题/图片均不同，图片 `naturalWidth>0`；两站 390 `inner=scroll=390` 无溢出。截图 `stage4a-news-distinct-ads.png`、`stage4a-feed-distinct-ads.png`。
  - `mvn -q -f ad-platform/backend/pom.xml test` exit 0（17 例）；平台/news/feed jar rebuild+deploy（ecommerce 未动），四站 200。
- **说明**：未新增表/列；未改出价/预算/曝光/点击/结算逻辑。仍无真实竞价/eCPM、频控时间窗口、per-slot 素材比例（`Ad` 仍只有单个 `creativeUrl`）——这些属于后续（4B 方向/更后）。本地脏数据保留，只通过候选过滤屏蔽。

### 3.2.9 阶段 4B：投放控制、频控与广告位报表（2026-12-22，用户验收通过）

用户确认 4A 验收通过并要求开始下一阶段；按 `PHASE4_PLAN.md §3` 完成 4B，**4C 未开始**。

- **广告主生命周期/预算**：`AdvertiserController` 新增 `POST /api/advertiser/ads/{id}/pause`（仅 `APPROVED→PAUSED`）、`resume`（仅 `PAUSED→APPROVED`）、`topup`（body `{amount}`，1–1,000,000 元、最多两位小数，仅 APPROVED/PAUSED，把预算加上并返回最新 Ad）。均要求 `ADVERTISER` 角色且广告 `memberId` 属于当前投放商（非本人 403、不存在 404、状态不符 409、非法金额 400）；不提供编辑已提交内容接口。`AdServeService` 继续只取 APPROVED，PAUSED 自动不投放。未新增表/列。
- **前端/标签**：平台 `ui.jsx` `STATUS_MAP` 加 `PAUSED=已暂停`；`AdvertiserWorkbench` 广告列表新增操作列（APPROVED: 暂停/加预算；PAUSED: 恢复/加预算），加预算 Modal（默认 100，范围校验）；`App` 失败提示取后端 `error`。电商 `App.jsx` 状态显示补「已暂停」并给状态筛选加 `PAUSED`；电商 `syncFromPlatform` 原逻辑不变，会自动同步平台状态到本地。
- **频控**：`application.yml` 加 `ad.serve.freq-window-minutes: ${AD_SERVE_FREQ_WINDOW_MINUTES:30}`、`ad.serve.freq-max-per-user-ad: ${AD_SERVE_FREQ_MAX_PER_USER_AD:3}`；`AdServeService` 用 `@Value` 注入，`AdRequestLogRepository.findByUidAndCreatedAtAfter(uid, now-window)` 聚合 `adId→次数`，主候选与通用兜底都跳过 `次数>=K` 的广告（并继续排除 `excludeAdIds`）；全部被过滤返回 `null`（前端不展示、不报错）；serve 成功后仍保存一条 `AdRequestLog`。按 `uid+adId` 跨 slot 计数。**注意：窗口内已有 `ad_request_log` 也计入**，之前测试用过的 U001/U009 在 30 分钟内可能已到阈值，验收频控请用新注册消费者（或用从未 serve 过的 uid）。
- **广告位报表**：新增 `SlotReportController` → `GET /api/report/slots`，`SLOT_PROVIDER`/`ADMIN`；按 `(mediaMemberId, slotId)` 汇总 `Impression`/`Click` count，`ctr` 为点击/曝光×100 两位小数（无曝光 0）；provider 只本媒体，admin 全部；`slotName` 用 `platform_slot.slotKey` 查（找不到回退 slotId）。**只统计 `mediaMemberId != null` 的事件**（旧无归属事件不计，避免 admin 同 slotId 重复行；无新聚合表）。`ProviderWorkbench` 下方新增「广告位表现」Panel 表（slotId/slotName/曝光/点击/CTR）+ 加载/错误/空态，刷新按钮同时刷新结算单与广告位表；admin 同页面看全部。
- **验证**：`mvn -q -f ad-platform/backend/pom.xml test` exit 0（17 例）。`.tmp-verify/verify4b.mjs` 真实 HTTP 38 项全 PASS：新 uid 连请求 `news-banner-1` `[1,1,1,2]`，换 uid 仍 ad1；暂停 ad1 后新 uid 得 ad2、恢复得 ad1；错误角色（provider_feed）与 admin（非 ADVERTISER）调用广告主接口均 403；PENDING pause/topup 409；新建自有零预算测试 ad15→admin approve→非法金额(0/1.234/1000001/缺失/非数字)400→+3.5 得 budget3.5→serve 匹配 uid 得 ad15→pause 后 +1.5 得 5.0→resume 成功。`/api/report/slots` admin 5 行与 SQL 归属分组一致，provider_feed 仅 2 行（feed-card-1/feed-spot-1）、provider 仅 news 3 行，advertiser 403，slotName 正确。
- **浏览器**（无头 Chrome，console error 0）：`provider` 结算中心广告位表现 3 行且无 feed；`admin` 5 行；`merchant` 投放工作台对 ad1 实际点击暂停→恢复→加预算 +1（`¥966.00→¥967.00`）；平台暂停 ad7 后电商商家后台「广告投放」显示 `Docker Test Ad` 状态「已暂停」，恢复后电商本地回到 APPROVED。截图 `design-proposals/final/stage4b-provider-slot-report.png`、`stage4b-admin-slot-report.png`、`stage4b-advertiser-paused.png`、`stage4b-advertiser-topup.png`、`stage4b-ecommerce-paused-status.png`。
- **本地残留（勿清库）**：新增测试广告 id15「阶段4B-零预算投放验证」（memberId1、APPROVED、测试后 budget 5.00、targetTags=`zzz-4b-topup`）；ad1 因浏览器 UI 加预算测试从 966→967；ad7/电商本地 ad7 测试后均 APPROVED；ad11–14 仍为原先 memberId 为 null 的历史测试广告（本轮未改，merchant 操作它们 403 是归属校验正确）；新建测试身份账号 `4bfreq_*`/`4bpause_*`/`4bresume_*`/`4btopup_*`（U013–U022 左右；U022 兴趣 `zzz-4b-topup` 权重 50）；新增频控测试 `ad_request_log` 行；未新增 Impression/Click，报表数不变。`.tmp-verify` 提交前删除。
- **未做/边界**：仍无真实 eCPM 竞价、日预算/分时 pacing、素材比例变体、同 campaign 多创意；这些属于更后/4C+ 方向，不进 4C。4B 没有数据库迁移/DDL（状态是已有字符串列，配置来自 yml）。最新 jar：平台/电商=4B，news/feed=4A 反馈；完整验证细节 `PHASE4_PLAN.md §9`。

### 3.2.10 4B 验收反馈：创建广告定向标签改为真实兴趣标签多选下拉（2026-12-22，已验收）

- 用户问“创建广告的标签和真实数据绑定吗”并确认后要求“这种标签写成下拉框选择吧”。原 `targetTags` 是普通必填 `<Input placeholder="手机,数码,拍照">`（占位符不是真实选项，且与兴趣库无下拉绑定）。
- 平台新增 `AdvertiserTagsController`：`GET /api/advertiser/tags`，仅 `ADVERTISER`/`ADMIN`（无 token/provider 403）；聚合 `user_interest` 返回 `[{tag,userCount}]`，按 userCount/权重和/tag 排序，过滤空白、>20 字、含 `?`、`weight<=0`、`stage2-*`/`zzz-*` 历史测试标签；不暴露用户、不删库、不改匹配/存储。当前 18 个真实标签：数码6、手机5、拍照5、文学3、阅读3、图书3、音乐3、耳机3、办公2、电脑2、户外2、旅行2、运动2、咖啡1、食品1、饮品1、健康1、手表1。
- 电商后端 `AdService.tagOptions()` 调平台选项接口（缓存 advertiser token），`GET /api/ads/tags` 代理；前端平台 `AdvertiserWorkbench` / 电商 `App.jsx` 创建弹窗将 `targetTags` 改为 `Select mode="multiple" showSearch`（label 带用户数；必填≥1；多选/搜索/清除；平台 loading/错误重试；无自由输入）。提交时 `targetTags[]` → `join(',')` 回旧逗号字符串，接口/DB/serve 逻辑完全兼容旧广告。
- **验证**：平台/电商前端 build + 后端 package/jar 注入重启（四站 200）；标签接口+电商代理 24/24 项 HTTP 断言通过（18 个唯一、真实 userCount 与 SQL 一致、过滤脏/测试标签、权限、电商同列表）；`mvn -q -f ad-platform/backend/pom.xml test` 17 例通过。平台和电商浏览器真实操作下拉多选“手机+数码”提交 → SQL `target_tags='手机,数码'` 且 PENDING（平台 ad16，电商 ad17；电商本地 platform_ad_id17 PENDING），电商 console error 0。截图 `stage4b-tag-select-platform.png`、`stage4b-tag-selected-platform.png`、`stage4b-tag-select-ecommerce.png`、`stage4b-tag-selected-ecommerce.png`。
- **残留**：两条验收测试广告 ad16「阶段4B验收反馈-标签下拉平台验证」/ad17「阶段4B验收反馈-标签下拉电商验证」均为 REJECTED（测试后已拒绝，不再投放；电商本地 17 同步 REJECTED）；无新表/列/迁移、其他数据未改。最新平台/电商 jar 含本修复；`.tmp-verify` 提交前已删除。4B 其余记录不变（§3.2.9）。

### 3.2.11 阶段 4C：浏览失败补报/幂等、自动化测试与 3→4 迁移收尾（2026-12-22，用户验收通过）

用户验收通过 4B 并说“好的，完成下一阶段任务”；按 `PHASE4_PLAN.md §4` 完成 4C。第四阶段无后续子阶段。

- **电商补报**：`BrowseEvent` 新增 `syncAttempts`/`lastSyncAttemptAt`（新列 `sync_attempts`、`last_sync_attempt_at` 可空；旧行 null 按 0 次处理）；`BrowseReportRequest.requestId`。首次 `record()` 仍存本地，`sendReport` 带 `requestId=shop-browse-<eventId>` 与 createdAt；每次尝试（首次也计）递增 attempts/写 lastAt，2xx 才 `synced=true`，失败只 WARN 不阻断浏览（`/api/browse` 200、synced=false）。`@EnableScheduling`；`BrowseSyncScheduler` 每 `${browse.sync.retry-ms:60000}`（yml `browse.sync.retry-ms`，env `BROWSE_SYNC_RETRY_MS`）扫 `findBySyncedFalseOrderByIdAsc()`，用事件已存 `platformUid`、**无 token**、同一 requestId 重发；成功置 true，不再扫。`scripts/migrate-3-to-4.sh` 注意：旧已成功事件不重发、不补写 requestId。
- **平台幂等**：`BrowseEventRequest.requestId`；新增 `BrowseRequestLog`（`browse_request_log`，`request_id varchar(128)` 唯一 `uk_browse_request_id`）、repo 与 `BrowseIngestService`。`requestId` 非空 → TransactionTemplate 中先 saveAndFlush 唯一占位再同一事务 `interestService.addTags`；重复 requestId 返回 duplicate 不发权重；并发冲突回滚后按已存在判重复；空 requestId 走旧每次累加路径。`EventController` token 有效性/空 token manual 路径与旧响应字段保留，重复仅多 `duplicate:true`。4C 不保存/不使用用户 token 重试。
- **电商鉴权细分**：`ProductController` 写接口无/无效 token 或平台不可达 →401；有效平台身份但非 ADVERTISER/memberId=1（如 provider/consumer）→403 `仅商家账号可管理商品`；商家 CRUD 行为不变。
- **测试/构建**：`ad-platform` 24 例（新增 `AdServeFrequencyTest`1、`AdvertiserLifecycleTest`2、`BrowseIdempotencyTest`2、`SignatureAndIdentityTest` +1 slot 归属/未登记、`ReportOwnershipTest` +1 slot 报表；原 17 例保留）；`news-media` 1 例 `ContentViewControllerTest`（mock 平台身份，views 每次 +1/401 不加/404）；`feed-media` 2 例 `FeedInteractionTest`（点赞/转发切换与明细一致、评论计数=明细条数、无效评论 400/未登录 401）；`ecommerce` 2 例 `ProductManagementTest`（本地 HttpServer 桩 `/api/auth/me`，商品写 401/403/400 + CRUD）。**四站共 29 例，0 failures/errors/skipped**；四后端 `mvn package`、四前端 `npm run build`、`docker compose config --quiet` 均通过。
- **真实验收**（`PHASE4_PLAN.md §10.4`）：新用户 U024 + product1（手机,数码,拍照）→停平台（502）→ `/shop/api/browse` 返回 event67 `synced=false`，本地 `sync_attempts=1`、无兴趣新增→启平台 ready 后 **17.7s** 自动补报（attempts2、`synced=true`≤60s），三标签各权 1.00、平台 `browse_request_log` 1 条 `shop-browse-67`；强制同事件 `synced=false` 让调度重发，约 **59.8s** 后 attempts3、`synced=true`，三标签权仍 1.00、幂等记录仍 1 条。U023/event66 首轮同样成功。脚本 `.tmp-verify/retry4c.mjs` 最终 13/13。
- **迁移收尾**：新增 `UPGRADE_3_TO_4.md`（结构增量、备份、执行、slot 同步/种子/调度、旧数据不回填归属约定、验证/回滚）、`scripts/migrate-3-to-4.sh`、`scripts/migrations/3_to_4/{platform,ecommerce,newsmedia,feedmedia}.sql`；3→4 变更仅：platform 新表 `platform_slot`（4A）与 `browse_request_log`（4C）、ecommerce `browse_event` 新列、news/feed 表 `slot` 新列（`enabled`/`updated_at`/`placement`）；4B 无 DDL。SQL 只 `CREATE/ADD IF NOT EXISTS` + 缺唯一约束补建，无 UPDATE/DELETE；对本地已升级库重放成功且行数不变（platform_slot6 / browse_request_log2 / ad17）。明确**不重跑**第三阶段时间 +8h/`media_member_id` 回填/评论对齐，旧事件归属/旧 request log 不回填，旧 `slot.enabled=null` 视为启用、placement 不猜。线上部署仍由用户执行。
- **本地残留（勿清库）**：新增 `U023`、`U024`（`手机`/`数码`/`拍照` 权重各 1.00，来自补报验收；使真实标签使用人数变为 数码8/手机7/拍照7，仍 18 个唯一标签）；`browse_event` 新增 66、67（`synced=true, sync_attempts=3`；旧 65 条已成功事件新列保持 NULL）；`browse_request_log` 2 行（shop-browse-66/67）；无新增曝光/点击/结算/广告/素材；4A/4B 残留（ad15、ad1 预算 967、ad16/17 REJECTED 等）保持。`.tmp-verify` 提交前删除。最新平台/电商 jar 含 4C 生产代码；news/feed 本轮生产代码未改（只新增测试并构建通过）；四站 200。
- **边界**：4C 是第四阶段最后一项；仍无真实 eCPM 竞价/日预算 pacing/素材比例变体/同 campaign 多创意，这些不在 4C 范围，不在未获验收前开发。**线上尚未部署任何最新代码；4C 验收通过前不要开始线上部署或超范围开发。**

### 3.2.12 排序 v2 + 新用户兴趣引导 + 用户档案评分试算（2026-12-23，本地验证通过，待用户验收）

用户在第四阶段后明确提出并确认简化改进：`0.6×兴趣 + 0.2×上下文 + 0.2×出价`（均归一化）、同分轮播、兴趣/上下文都无命中时不按出价只公平探索、注册兴趣引导、用户档案页候选广告评分试算；明确不做质量因子、CTR/CVR 模型、真实 eCPM 竞价、pacing。完整记录见 `PHASE4_PLAN.md §11`。

- **后端核心**：新增 `AdScoreBreakdown` / `AdScoreCalculator`（纯计算，投放与试算共用）。兴趣=命中正向权重和÷全部有效正向权重和；上下文=Jaccard（广告目标标签与请求 `contextTags`）；出价=同计费类型内 `bidPrice÷候选池同类型最高 bidPrice`（CPC/CPM 分开，未知类型 0）；`totalScore=圆整6位(0.6I+0.2C+0.2B)`。候选池=健康 APPROVED 预算>0；`excludeAdIds` 和频控先过滤。有命中时只在 `interestHit||contextHit` 候选中取最高综合分并按 `floorMod(hash(uid)+countByUid, 档大小)` 轮播；无任何命中时忽略分数/出价，对全部 eligible 公平轮播；无候选返回 null 不写日志。`AdRequestLogRepository.countByUid` 新增；`matchReason` 为兴趣标签/上下文匹配/通用推荐。
- **上下文**：`GET /api/ads/serve` 增加可选 `contextTags`（UTF-8 逗号，最多 20 个有效）；新闻取非“全部”的当前栏目，信息流取非“全部”的当前话题，并加入 `AdBanner`/`AdCard` 依赖与同页去重 key。新闻/信息流代理转发参数，`CrossSiteClient.getExact` 用精确 URI 发送并签同一 raw query，避免中文二次编码 401；无参旧调用兼容。
- **新用户引导**：`InterestTagCatalogService` 从 `AdvertiserTagsController` 抽出，`/api/advertiser/tags` 输出不变；新增公开 `GET /api/identity/interest-options`（当前 18 个真实标签）和 `POST /api/identity/onboarding`（`{token,tags}`；无/无效 token 401；tags 1–10 去重真实标签否则 400；仅现有 `user_interest` 为空时写入各 1.0、operator=`onboarding`、reason=`新用户引导标签`；已有画像 409 不覆盖）。`shared/frontend/IdentityLogin.jsx` 仅注册成功路径弹出可搜索多选 Modal（1–10、可重试/跳过、选项失败不阻塞进入；409 按已完成）；普通登录不弹；同步到四副本并重建三消费者前端与平台前端。
- **档案试算**：管理员 `GET /api/admin/users/{uid}/score-preview?contextTag=`（非管理员 403）返回 `scoringMode`（RELEVANT/EXPLORATION）与全部可投候选：兴趣/上下文原始与归一化分及命中明细、出价原始值/归一化因子、加权总分、命中标记与排序池；只读、不写投放日志、不模拟同页/频控。平台 `InterestAdmin.jsx` 新增「广告评分试算」面板（可选上下文标签、空则 0；原始/归一化/总分列及提示），原兴趣权重表/校准/审计不变。
- **测试/验证**：平台 38 例（新 `AdScoreCalculatorTest`4、`AdServeRankingTest`5、`AdminScorePreviewTest`2、`InterestOnboardingTest`2、`AdServeContextApiTest`1；原有 24 例保留，两个旧顺序用例改为不同出价保持确定性）；新闻 1/信息流 2/电商 2 例保持通过，**合计 43 例**；四前端 build、四后端 package 均通过。Docker 恢复后未删卷；注入当前 jar 后四容器大小/时间一致、9 容器 Up、四站 200、商品实拍图经 `/shop` 与 `/products` 均 200。
- **真实 HTTP/浏览器**：见 `PHASE4_PLAN.md §11.3`。新账号 U025/U026 验证 EXPLORATION 轮播、中文上下文经新闻/信息流代理、引导写 1.0/重复 409、试算 RELEVANT 原始/归一化/总分；无头 Chrome 实测 U029 注册→弹窗选手机/数码→进入、U031 点「跳过」→进入且 EXPLORATION、管理员兴趣档案试算页展示 10 条候选，console error 0；截图 `design-proposals/final/stage4d-new-user-onboarding.png`、`stage4d-admin-score-preview.png`。
- **本地残留（勿清库）**：新增消费者 U025–U031（U025 `rank_verify_*`、U026 `rank_verify_ctx_*`、U027–U029 `ui_verify_*`、U030/U031 `ui_verify_skip_*`）；U025/U028/U029 有手机/数码权重 1.0，其余无兴趣（U027/U030 为自动化中途账号）。当前平台库：ad 17、ad_request_log 466、impression 1394、click 34、settlement 35、user_interest 63、interest_audit 15；真实标签目录仍 18 个（使用人数 数码11/手机10/拍照7，动态聚合自动反映）；无新表/列/迁移、未清理旧数据。临时 CDP 脚本/profile 已清理。
- **边界**：有匹配时出价因子只占 0.2；无任何命中时全局公平轮播，不让高出价固定占位；CPC/CPM 归一化仅为相对排序近似，不是真实 eCPM；新闻详情无广告；普通登录/老账号不弹新引导；无线上部署成功回贴。

### 3.2.13 种子广告图文与引导标签覆盖修复（2026-12-23，本地验证通过，待用户验收）

用户指出“有些广告和图片不匹配”，并要求“既然能让新用户选的标签，就一定要有广告，所以检查一下还有什么标签没有广告，没有则补充上”。完整记录见 `PHASE4_PLAN.md §12`；**本节覆盖 §3.2.12 的旧计数/旧选项口径快照**。

- **图文审计**：逐张查看正式种子广告素材，仅 ad3「无线耳机 音质之选」错配（`gadget-03.jpg` 是带线头戴式耳机）；ad1/ad2/ad4/ad5/ad6 均匹配。正确无线耳机素材是 `/products/3-earbuds.jpg`（白无线耳机+充电盒）。测试广告/阶段二残留保留不清库。
- **标签覆盖审计**：18 个真实可选标签中 **健康、手表** 没有任何可投广告；其余 16 个已覆盖。使用 `/products/real/gadget-04.jpg`（手腕智能运动手表，跑步界面）新增正式种子 **ad18「NOVA 智能运动手表 健康监测」**，targetTags=`手表,健康,运动`，CPC、预算 500、出价 1.8、APPROVED、memberId1。
- **SeedData**：空库初始 ad3 用 `3-earbuds.jpg`；已有库仅当标题+旧 `gadget-03.jpg` 命中的种子广告改素材（不覆盖用户上传）；`creativeFor` 更新；新增 `ensureSeedAd` 只补缺、不重复插入（重启幂等）。无新表/列/迁移。
- **覆盖过滤**：`InterestTagCatalogService.onboardingTagOptions()` 按当前 `AdScoreCalculator.candidatePool(APPROVED)` 的定向标签白名单过滤完整目录；`GET /api/identity/interest-options` 与 `POST onboarding` 白名单均使用它；`/api/advertiser/tags` 仍返回全部真实标签。后续无广告的新标签不会暴露给新用户，广告补齐后自动出现。
- **测试**：平台 **41 例**全过（原 38 + 未覆盖标签隐藏/补广告后出现 1 例 + `SeedDataTest` 2 例：新库素材/手表广告、旧库仅改 ad3 且重复启动不重复插入）；四站合计 **46 例**。`SeedDataTest` 用 Mockito，不依赖共享 H2（Billing/Report 测试会清空 H2 的 ad 表）。`mvn package` 通过；平台 jar 59,570,271B 已注入并重启，`/platform/` 200。
- **实测**：本地 ad3 素材变 `/products/3-earbuds.jpg`；新增 ad18（目标 `手表,健康,运动`、`gadget-04.jpg`）；SQL 覆盖查询无 `NONE`，`GET /identity/interest-options` 18 个且与 `/advertiser/tags` 一致。`demo3`（U032，兴趣 `手表`）的档案试算变 `RELEVANT`，首条 ad18：`interestRaw=1, interestNorm=1, bidRaw=1.8, bidNorm=0.6, totalScore=0.72, matchReason=兴趣标签: 手表`；新闻实际返回 ad18/手表图。无兴趣 U026 的新闻上下文「耳机」返回 **ad3「无线耳机 音质之选」**、`creativeUrl=/products/3-earbuds.jpg`、`上下文匹配: 耳机`，素材 200 image/jpeg 15,534B。
- **本地残留快照（勿清库）**：未新建消费者；修复写库后 `ad=18`（新增 ad18、ad3 creative 修正）、`ad_request_log=530`、`user_interest=65`、`interest_audit=17`、`impression=1455`、`click=35`、`settlement=35`（含用户验收期正常浏览/点击/调整，数字会继续增长）；§3.2.12 的 ad17/466 等是写库时旧快照，不清理、不重置。三站图片 `/products/3-earbuds.jpg` 与 `/products/real/gadget-04.jpg` 在根/`/shop`/`:8081` 路径均 200 image/jpeg。

### 3.2.14 阶段6：安全与可靠性修复（2026-12-26，本地验证通过，待用户验收）

用户请“看看有什么问题”后做了一轮代码审查 + 真实 HTTP 复现，列出的 P0/P1 全部修复（commit `13bd28b`，已推送 origin/main）。无数据库结构变更、无新迁移。

- **P0-1 身份 token 签名密钥**：`IdentityService` 移除默认值 `ad-system-demo-secret`，`application.yml` 改为 `identity.secret: ${IDENTITY_SECRET}`（无默认值，缺失时平台启动失败）；`application-dev.yml` 新增测试值 `dev-identity-secret-only`；`SecretConfigValidator` 生产 profile 校验 `identity.secret` 非空且不在历史默认值集合内；`docker-compose.yml` 平台容器注入 `IDENTITY_SECRET: ${IDENTITY_SECRET:?…}`，`.env.example` 与本地 `.env` 已补。**旧密钥签发的消费者 token 部署后失效，需重新登录。**
- **P0-2 电商浏览上报**：`ecommerce/BrowseController.browse` 先经 `PlatformIdentity.verify` 验签（`X-Token` 头优先，其次请求体 `token`），uid 只取 token 解析结果，忽略请求体 `uid`；未登录/无效 token 返回 401。`BrowseService.record` 仍以该 uid 作为 `platformUid` 落库，补报（不带 token）路径与幂等不变。
- **P0-3 媒体站取广告**：`news-media` / `feed-media` 的 `AdProxyController.serve` 注入 `PlatformIdentity`，先验签消费者 token（头或 query `token`），未登录/无效 token 返回 401；转发平台的 `uid` 取验签结果，不再接收前端 `uid` 参数。平台内部签名接口的空 token 回退路径保持不变（`SignatureAndIdentityTest` 仍覆盖）。
- **P1-4 管理员操作**：平台 `AdvertiserController` 的 `pause / resume / topup` 允许 `ADVERTISER` 与 `ADMIN`；`owns()` 对 ADMIN 直接放行（含 `memberId` 为空的广告），投放商仍只限本人 memberId；媒体主（SLOT_PROVIDER）仍 403。
- **P1-5 电商广告提交**：`AdService.create` 增加与平台一致的标签校验（单个 1–20 字、不含 `?`、至少一个）；`submitToPlatform` 捕获平台 400 → 本地广告标 `REJECTED` 并写回 `rejectReason`（`平台校验未通过：<平台 error>`）不再重试；网络类失败最多重试 `ads.sync.max-attempts`（默认 20）次后同样标 `REJECTED` 并停止；`retryPendingAds` 跳过 `REJECTED`。
- **P1-6 浏览补报队头阻塞**：`BrowseEventRepository` 用 `findRetryable(maxAttempts, Pageable)`（`synced=false and coalesce(syncAttempts,0) < :maxAttempts`）替代 `findTop100BySyncedFalseOrderByIdAsc`，已达上限的失败事件不再占用 100 条扫描窗口；`BrowseService.retryUnsynced` 每次取前 100 条可重试事件。
- **P1-7 标签目录冷启动**：`InterestTagCatalogService.tagOptions()` 在聚合 `user_interest` 之外，补充当前 `candidatePool`（健康、APPROVED、预算>0）广告的定向标签（同一过滤规则，`userCount` 可为 0）。全新库下 `/api/identity/interest-options` 与 `/api/advertiser/tags` 均返回 18 个种子标签，新用户引导可正常提交。
- **P1-8 电商报表/标签鉴权**：`ecommerce/AdvertiserController` 的 `GET /api/ads/report`、`GET /api/ads/tags` 改为 `denyIfNotMerchant(token)`（401/403 口径同创建/上传）；电商前端 `AdManage.loadReport/loadTags` 带 `X-Token`。ecommerce 前端已 `npm run build`，四后端已重新 `mvn -DskipTests package`。
- **测试**：四站合计 **55 例**全过（平台 47：`AdvertiserLifecycleTest` +1 管理员操作、`InterestOnboardingTest` +1 冷启动目录；电商 5：新增 `BrowseFlowTest` 2 例（浏览鉴权/uid 取 token、耗尽事件不阻塞补报）；新闻 1；信息流 2）。
- **实测（dev H2，四后端本地启动）**：旧默认密钥伪造 token → 401；匿名 `POST /api/browse` / 匿名 `/api/ads/serve` → 401；带 token 但 body 伪造 `uid:U999` → 兴趣只写入 token 用户、U999 为空；admin `pause/topup/resume` → 200；超长标签创建 → 400；正常创建 → 200 且 platformAdId 已同步；无 token `GET /api/ads/report` / `/api/ads/tags` → 401，带商家 token → 200；全新库引导选项 18 个、注册后 onboarding 提交「咖啡、耳机」→ ok。
- **部署提示**：线上 `.env` 需新增 `IDENTITY_SECRET`（随机长字符串，可用 `openssl rand -hex 32`）；平台容器缺少该变量会直接启动失败。无需手工 SQL。

### 3.2.15 广告测试残留过滤与广告位不空兜底（2026-12-26，按用户更正后的最终口径）

- **背景与口径更正**：最初问题是历史测试广告混入投放池；上一版曾把“相关候选被同页去重/频控耗尽”错误收紧为返回空，导致连续刷新后广告位全空。用户随后明确更正：**另一个广告位允许随机/无关广告补位，广告位不能为空**。本节为最新口径，覆盖上一版及 §3.2.9/§3.2.12 中“全部被频控后返回 null”的旧描述；仅没有可投候选或候选全部被本页 `excludeAdIds` 排除时允许返回 null。
- **候选池过滤（继续有效）**：`AdScoreCalculator.candidatePool` 保留 APPROVED、标题/素材/标签健康、预算>0、按 id 升序等全部旧过滤；将 `targetTags` 逗号拆分并 trim 后，**任一标签以 `zzz-` 或 `stage2-` 开头就排除整条广告**，不是只移除该标签。与 `InterestTagCatalogService` 的残留前缀过滤一致；实际投放、评分试算与标签目录共用候选池均生效，无 DDL/迁移。
- **投放与频控最终口径**：`AdServeService.serve` 先按「`excludeAdIds` + 频控」得到 eligible；其中有 `isRelevant` 候选时，只在相关候选中按综合分选优并保持同分轮播，没有相关候选时直接在 eligible 中公平探索，允许无关/随机广告补位。**若 eligible 为空，则忽略频控、重新只按 `excludeAdIds` 过滤整池，再走同一套相关优先/探索轮播**。因此频控只是避免重复展示的优先级过滤；只要候选池里还有未被本页排除的广告，就绝不返回 null。频控参数仍为 30 分钟/3 次，跨 slot 计数与 `servedCount` 轮播不变；成功补位仍写 `AdRequestLog`。
- **自动化/构建**：平台 **49 例，0 failures/errors/skipped**。上一版新增的返回空用例重写为 `AdServeRankingTest.excludedOrFrequencyBlockedCandidatesFallBackToExplorationAndRelaxedFrequency`：前 3 次顶部均为唯一相关广告、每次右栏探索非空，第 4 次顶部相关频控后探索非空；再把整池补到频控上限，验证顶部/右栏仍非空、顶部恢复相关优先且右栏遵守同页去重。`AdScoreCalculatorTest.candidatePoolExcludesAdsWithAnyLocalTestResidueTag`、原 `noHitExploresByRotationInsteadOfPickingHighBid` 与原 `allCandidatesExcludedReturnsNullWithoutLog` 均保持通过。`ad-platform/backend` 下 `../../.tools/apache-maven-3.9.9/bin/mvn -o test` 与 `mvn -o -DskipTests package` 均成功。
- **本地数据/部署**：ad7、ad9、ad12、ad14、ad15 继续保持 PAUSED，ad1–6、ad18 仍 APPROVED；未删行、未清库。新 jar 已 `docker cp` 到 `ad-system-ad-platform-1:/app/app.jar` 并仅 `docker restart` 平台容器，容器内外 SHA-256 均为 `520cc68a1efd1f8ab0a50f6061c787992806a7ce5190bb4bf2f4e6acfc0eef2c`；未 down、未重建镜像/其他容器。
- **真实 HTTP 验收（14 次双广告位无空位）**：新临时用户 `accept_books_nonnull_1798268023`（U042）注册后以中文 JSON 文件 + `curl --data-binary` 调 onboarding 选择 `图书/阅读`，两标签权重均 1。走新闻站 `:8083/api/ads/serve` 连续 14 次加载（顶部 `news-banner-1`，右栏 `news-slot-f9d858a7` 带顶部 `excludeAdIds`）：**28 个响应全部有广告且同页不重复**；top 序列 `6,6,6,2,4,18,2,18,3,4,5,6,6,6`，right 序列 `3,5,1,4,18,2,5,1,1,3,6,1,3,5`。前 3 次 top 均为 ad6「精选好书 文学经典」，第 4 次起相关频控后探索，后期放宽频控继续补位；无任何阶段二/4B/Docker Test Ad。U042 共 28 条 serve 日志，各广告次数 ad1=4、ad2=3、ad3=4、ad4=3、ad5=4、ad6=7、ad18=3，直接证明超过 3 次后仍不空位。U040/U041/U042 及全部临时日志/兴趣数据均保留，未清理。

### 3.2.16 频控兜底自锁修复与七大类广告扩充（2026-12-26，本地验证通过）

- **背景**：demo5/U037 历史日志证明，旧兜底仍写普通 `ad_request_log` 并计入频控，导致所有候选永远 ≥3；兜底又执行相关优先，使单兴趣用户一直锁定同一相关广告。旧轮播以 uid 全站 `servedCount` 步进，两个广告位交替请求每次 +2，候选数为偶数时只覆盖一半。本节取代 §3.2.15 中“兜底仍按相关优先/探索”和旧轮播基准的描述；候选池 `zzz-`/`stage2-` 过滤继续有效。
- **日志结构与频控统计**：`AdRequestLog` 新增 `fallback boolean`（Java 默认 false，`@Column(nullable=false,columnDefinition="boolean default false")`），本地 PostgreSQL 由 JPA `ddl-auto=update` 自动加列，历史 820 行均为 false，无手工 SQL。`AdRequestLogRepository` 新增 `findByUid` 与 `countByUidAndSlotId`。serve 一次读取该 uid 全部日志：窗口频控只累计 `fallback=false`；最后下发时间使用包含兜底在内的全部日志。
- **正常/兜底规则**：`eligible0=candidatePool-excludeAdIds`，为空才返回 null 且不写日志。正常 `eligible=eligible0 中窗口正常次数<K`；有相关候选仍按综合分+同分轮播，无相关候选仍公平探索。若 eligible 为空，从 eligible0 选最后下发时间最早者（从未下发优先，同时间 ad id 升序），**不再看 isRelevant/综合分**，日志写 `fallback=true`。兜底不增加频控计数，但其时间会参与后续最久未下发排序，因此持续轮换；eligible0 非空绝不返回 null。K/窗口当时为 3 次/30 分钟，现已由 §3.2.17 改为双窗口（1 小时 ≤2 次、24 小时 ≤5 次）。
- **轮播公平性**：同分/探索的 `rotationBase` 改为 `Objects.hashCode(uid+"|"+slotId)+countByUidAndSlotId(uid,slotId)`，各 slot 独立 +1。`AdServeRankingTest` 中 `noHit...` 与同分用例只按此新公式更新旧断言，排序规则本身未变；新增双 slot 交替各 `2×N` 请求覆盖全部 N 条候选的回归。
- **70 条正式种子**：`SeedData.ensureRichSeedAds()` 新增 63 条，和既有 7 条组成手机/电脑/耳机/咖啡/户外/图书/手表各 10 条。按标题+memberId=1 判重，只补缺、不删旧、不覆盖；新条 APPROVED、memberId1、预算 500–1000，同类沿用既有 billingType/bidPrice（手机 CPC2、电脑 CPM20、耳机 CPC1.5、咖啡 CPM15、户外 CPC1、图书 CPM10、手表 CPC1.8），保证同类同分轮播。标题、creativeUrl 全部唯一；18 个引导标签均 ≥10 条覆盖。
- **素材**：从 news/feed 现有 Pexels 图复制 33 张到 `ecommerce/frontend/public/products/real`（news-/feed- 前缀防覆盖），结合既有商品图完成 63 条新广告分配；未复用 7 条种子图。静态校验 70 个文件存在、70 个 URL 与 70 个 SHA-256 全部不同。电商 `npm run build`、后端 package 并注入 jar，新图与既有种子图均实测 200 image/jpeg。
- **测试/构建**：平台 **50 例全过**。覆盖单相关前 3 次优先及后续探索、全候选频控后最久未下发、fallback=true 不计频控且继续轮换、兜底不优先相关、全 exclude 返回 null、双 slot 全候选公平覆盖；SeedDataTest 验证新库 70 条/每类 10 条/URL 唯一/同计费出价及重复 init 不插入。平台 `mvn -o test`、平台与电商 `mvn -o -DskipTests package`、电商前端 build 均成功。
- **部署**：平台 jar SHA-256 `2c530060db6b30435465020a17503b58d04e529f8793a55df30a2fd7c8645a66`，电商 jar `360f3687e6ebea3de36a639daf6af039adc037f5e06bf992e0b5a927c7d16fee`；分别 docker cp 到平台/电商 `/app/app.jar` 并只重启对应容器，校验和一致。未 down、未重建镜像/其他容器。旧库总 ad=81（含历史），正式可投 70；ad7/9/12/14/15 保持 PAUSED。
- **实测**：admin `/api/admin/ads/all` 验证每类 10 条、70 标题/URL 唯一、18 标签覆盖达标。新图书/阅读用户 `rich_books_1798270048`（U044）连续 12 次新闻顶部+右栏，24 响应全非空、同页不重复，**顶部与右栏都分别覆盖 10/10 图书广告**，无残留。无兴趣 U045 最初 4 次探索为 ad20/21/22/23；继续真实 HTTP 压到正常日志 210 条（70 候选各 3 次）后，又有 34 条 fallback=true，正常计数不增长，最后 20 次兜底为 20 条不同广告且全非空。新图 `feed-tech-01`、`news-culture-08`、`news-health-06` 与既有 `books-01`、`3-earbuds` 均 200。另一无兴趣用户 U046 在信息流 `feed-card-1`/`feed-spot-1` 分别得到 ad34/ad48，均为通用推荐且同页不重复。临时用户及日志保留。

### 3.2.17 双窗口频控：每小时 ≤2 次 + 每天 ≤5 次（2026-12-26，本地验证通过）

- **配置口径**：`application.yml` 的 `ad.serve` 改为 `freq-max-per-hour: ${AD_SERVE_FREQ_MAX_PER_HOUR:2}`、`freq-max-per-day: ${AD_SERVE_FREQ_MAX_PER_DAY:5}`；旧 `freq-window-minutes` / `freq-max-per-user-ad` 删除。环境变量分别为 `AD_SERVE_FREQ_MAX_PER_HOUR`、`AD_SERVE_FREQ_MAX_PER_DAY`。
- **实现**：`AdServeService.serve` 仍一次读取 `findByUid(uid)` 全部日志，分别累计 `hourlyAdCounts`（`createdAt > now - 1h`）和 `dailyAdCounts`（`createdAt > now - 24h`），两个计数都只包含 `fallback=false`。`freqBlocked = 小时计数 >= 每小时上限 || 天计数 >= 每天上限`，任一满足即过滤。正常路径的相关优先/综合分/探索、兜底从 `eligible0` 选最久未下发（含兜底时间）、`fallback=true` 日志不占额度、`eligible0` 非空绝不空位均保持不变。
- **轮播边界**：探索路径现在在 `eligible0` 完整候选环上按 `(uid,slotId)` 独立步进，并跳过被频控的候选，避免 `eligible` 缩短后取模造成候选饥饿；无频控时首候选与原 `floorMod(rotationBase, eligible.size())` 等价。`AdServeRankingTest` 已同步此边界。
- **测试**：平台 **51 例，0 failures/errors/skipped**。`AdServeFrequencyTest` 更新为 `thirdServeWithinHourSkipsSeenAdAndAnotherUidIsUnaffected`（同一广告 1 小时内第 3 次被过滤，另一 uid 不受影响）；新增 `dailyLimitSpansHoursAndFallbackLogsDoNotConsumeEitherQuota`（5 条正常日志放在 2 小时前，跨过 1 小时仍因 24 小时第 6 次被过滤；1 条正常+10 条 fallback 日志不占两窗口额度）。`AdServeRankingTest` 的兜底/单相关用例按每小时 2 次更新，双 slot 探索覆盖全部候选保持通过。`mvn -o test`、`mvn -o -DskipTests package` 成功。
- **部署**：新平台 jar SHA-256 `3c172863f0105679b91c937ff78a0ae45ebf4d022b295b8b9448a59b6e0407fc`，`docker cp` 注入 `ad-system-ad-platform-1:/app/app.jar` 后仅 `docker restart` 平台容器；容器内校验和一致，平台/新闻/信息流/电商均 200，未 down/未重建镜像/未改电商容器。
- **真实 HTTP 验收**：新注册 `dual_books_1798271130`（U047）并以中文 JSON 文件 + `--data-binary` 完成 `图书/阅读` onboarding；新闻站 `:8083/api/ads/serve` 模拟 15 次刷新（顶部 `news-banner-1`，右栏 `news-slot-f9d858a7` 带顶部 `excludeAdIds`）：30 个响应全部非空且同页不重复；单广告出现最多 2 次（1 小时上限），ad6/64/65/66/67/68/69/70/71/72/73/74 各 2 次、ad42/43/44/45/46/75 各 1 次；无 `zzz-`/`stage2-`/PAUSED/测试残留。数据库 U047 共 30 条 `fallback=false` 日志，1 小时与 24 小时窗口的按广告超限数均为 0，测试广告日志为 0。临时用户及日志保留、未清库。

### 3.3 待办与已知限制（接手第一件事看这里）

1. **2026-12-26 阶段6 修复已提交并推送（`13bd28b`，详见 §3.2.14），待用户验收；线上部署需在服务器 `.env` 新增 `IDENTITY_SECRET`（否则平台启动失败），旧密钥签发的消费者 token 失效需重新登录。** 此前：**第四阶段全部验收通过（4C，2026-12-22）；当前无下一阶段，排序 v2 + 种子图文/引导覆盖修复待用户验收**。4A（§3.2.4–§3.2.8 / `PHASE4_PLAN.md §8`）、4B（§3.2.9–§3.2.10 / §9）、4C（§3.2.11 / §10）均已完成并获用户验收；2026-12-23 排序 v2（§3.2.12 / §11）与种子图文/引导覆盖修复（§3.2.13 / §12）已完成本地 46 例自动化（平台 41）、四站构建注入、真实 HTTP 与浏览器验证，**本轮不再扩展功能，等用户验收**。未收到线上部署成功回贴；部署按 `UPGRADE_3_TO_4.md` 由用户执行并回贴结果。不要清库或上线；若用户提出新问题，再按反馈流程处理。
2. **阶段三已完成项（勿回退）**：`ad-platform/backend/src/test` 四个测试类共 17 例（计费 6、签名工具 3、报表归属 3、签名过滤器/身份 5）；四前端 build、四后端 package、compose config；浏览器主链、console error 0、390px 无横向溢出；README/PHASE3_PLAN/本文件已更新。补 MockMvc 签名测试必须用 `.queryParam()`（`.param()` 不写 query string，过滤器验签会失败）；共享 CSS 改动必须跑 `node scripts/sync-frontend-shared.mjs`。
3. **阶段二已完成项（勿回退）**：`BillingService` 必填/APPROVED/MEDIA/预算截断/事务锁+唯一约束；四站 `ApiSigner`+`CrossSiteClient` query 签名与 ±5min；平台 `SignatureFilter` 仅保护 4 个服务端接口并查 `MemberRepository`；`browse/serve` 无效 token 401；`ReportController` 按 `mediaMemberId` 过滤（§9.4）。
4. **线上部署未执行**：公网仍是早期版本。且见 §7.2：升级时必须做一次性时间+归属迁移，并在信息流新表创建后执行一次评论数对齐 SQL；阶段二签名协议要求四个后端同时更新；**4A 新增平台/news/feed 后端（平台先或一起），统一按部署脚本更新；4A 无额外手工 SQL**。
5. **文档已更新**：`README.md` 已含整页登录门、自动上报、签名时间窗、真实互动与「媒体主：广告位管理（第四阶段 4A）」；`PHASE3_PLAN.md §12` 记录阶段三及真实互动反馈证据；`PHASE4_PLAN.md §8` 记录 4A 计划与验证；`AGENT_HANDOFF.md` 已同步。不要再改回「顶部演示用户 U001」旧说法。
6. **上传素材持久化**：`/uploads` 在电商容器内 `/app/uploads`，`docker-compose.yml` 没有给它 volume，容器重建会丢（现有测试上传仅存在于当前容器）；若需要持久化，后续可加卷，但要留意不破坏部署；本轮没做。
7. **完整 Docker build 未验证最新代码**：仍以 `npm run build` + `mvn -DskipTests package` + jar 注入为主；4A 反馈后已同步共享前端（最终 7 文件，已删除 `ProviderSlots.jsx`），四站前端重新构建，四站后端 jar（含电商当前构建）重新注入。`docker compose config --quiet` 可过；`docker compose up -d` 会把当前新 jar 覆盖回旧镜像，四个后端都要重新注入。**当前四容器 jar 均已是当前最新构建（平台/news/feed=4A + 反馈；电商=当前含真实图片版本）；若 `docker compose up -d` 后先核对 `/app/app.jar` 大小/修改时间再相信页面。**
8. **R10 状态已更新**：`PLAN.md` R10 的广告位管理（媒体主创建/改名/尺寸/启停 + 平台登记 + serve 归属校验）已在第四阶段 4A 完成；未做的仅是 4B 的按 slot 差异化投放与 4B/4C 的其他计划项，不要再说 R10 未实现。

### 3.4 用户验收反馈与已做修复（不要回退）

| 用户反馈 | 根因 | 已修复在哪 |
|---|---|---|
| 微光信息流广告点击没有记录 | 后端其实有记（click 200、DB 有行、预算减少）；微光前端缺成功提示，失败时 `reported` 提前锁死且文案误称本地记录 | `3b26d32`：news/feed `onAdClick` 按 result 提示 OK/DUPLICATE/失败，失败可重试；已验证 toast「已记录点击」+ DB 新增 |
| 记录时间与真实时间不符 | 容器默认 UTC，`LocalDateTime.now()` 无时区；落库 09:xx，浏览器按本地显示，差 8 小时 | `3b26d32`：四个 main 启动前 `TimeZone.setDefault(Asia/Shanghai)`；本地所有旧 timestamp +8h；实测新事件/结算时间为 17:xx。**容器 `date` 仍 UTC（只改了 JVM），不要用 `docker exec date` 判断应用时间** |
| 结算中心只显示新闻头条、刷新数据没用 | 截图「共 9 条」是 `provider`（新闻头条）按设计只看自己媒体；刷新按钮本来正常调 `/api/report/settlements`；没有微光媒体主账号 | `0f4c1cc`：新增 `provider_feed`（member3）；登录页说明；Workbench 文案；实测 provider_feed 初始 8 条 → 新 feed click → 点刷新请求 +1、变 9 条；admin 17 条 |
| 两个媒体账号数据一样（汇总/趋势） | provider `summary` 用 `countByAdId` 统计全网事件；`timeseries` 不过滤；事件无媒体归属 | `be5014b`：`mediaMemberId` 字段 + 写入 + 回填 + `summary/timeseries` 过滤；实测新闻 vs 微光点击日分布不同，新 feed click 只增微光 |
| 保存一个网站账号，另三站也列出账号 | 四站都走 `localhost` 同 origin，Chrome 密码管理器按站点记；不是应用 token 串 | `0734e72`：本地推荐四端口（已实测登录、localStorage 隔离、跨端口上传素材 naturalWidth=700）；详见 `PHASE3_PLAN.md §10` |
| 兴趣档案权重未按从大到小排序 | `findAllByPlatformUid` 无排序，`allInterests` 原样返回 | `fb9d33a`：`InterestService.allInterests` 按 weight 降序、同权重按 id 升序；实测 U009 `[10,2,2,2,1]`、U001 降序（§11.5） |
| 投放工作台新建投放的素材字段只能手填 URL | 只有文本输入 `creativeUrl` | `8528230`：`AdvertiserWorkbench` 新增「上传投放图片」（≤5MB，经电商 `POST /api/ads/upload`），上传成功回填 URL 并预览；CDP 实测上传、预览、无 JS 异常（§11.6） |
| 计费方式点 CPC/CPM 没效果 | `console.css` 隐藏 `.ant-segmented-thumb` 导致动画结束事件不触发、选中类不出现 | `df4a3e7`：保留 thumb 并改成下划线样式；CDP 实测切换选中态正常、提交载荷 `billingType:"CPM"`（§11.7） |
| 电商和新闻前端风格没有区分度，电商换个风格 | 原电商「杂志感精品商城」暖米白 + 衬线标题 + 朱砂红，与新闻「报纸编辑风」纸白 + 衬线 + 经典红过于接近 | `f37be72`：电商改为薄荷冷白 + 翡翠绿 + 暖橙、白色顶栏、大圆角胶囊与深绿渐变 Hero/登录页，新增 `ecommerceTheme`；仅 `body[data-site="ecommerce"]` 作用域；商家表格加 `scroll.x` 防溢出并修品牌标记行高；CDP 验证桌面/390 无溢出、console error 0（§11.8） |
| 商城顶栏「消费者 / 商家」切换多余 | 顶栏 Segmented 允许直接切换身份；商城以消费者为主，商家入口可由登录页承担 | `f97f070`：移除顶栏切换及 `.shop-header .ant-segmented` 样式；保留登录页「我是商家」入口与商家登录页「我是消费者」链接；CDP 验证退出/进入两向流程（§11.9） |
| 首页绿色 Hero 太大、喧宾夺主 | 原 Hero padding 42×46、标题最大 52px、196px 装饰卡，整体约 300px 高 | `f97f070`：Hero 压缩（桌面 168px / 390 移动 127px），标题 clamp 24–30px、说明 12.5px、胶囊缩小、装饰卡缩为两张小卡，移动端隐藏权益与装饰；商品列表回到首屏主体（§11.9） |
| 同类商品/文章图片看起来还是同一个，电商详情返回回到首页 | 种子里品类下标与图片下标都取 `i % 8`，同一品类永远只用同一张 `xxx-08.jpg`；详情渲染时 `ProductList` 被卸载 | 三站种子改为「同一品类第几件」循环取 8 张图；120 张 Pexels 照片按主体差异重选；`ecommerce/frontend/src/App.jsx` 保留列表挂载、详情只隐藏；CDP 实测第 2 页进详情返回仍 `2 / 42`，console error 0（§12.6） |
| 真实用户操作转发/评论/赞/阅读，数据不变 | 信息流按钮无 onClick、转发显示 `likes`、无互动表/接口；新闻无阅读上报；种子每次启动重写真实化行；评论数是伪造种子值 | 本轮：`content_like/content_share/feed_comment` 表 + 点赞/转发/评论接口、评论弹窗；`POST /api/content/{id}/view` 阅读 +1 并同步两条 UI；种子只升级 legacy 行；评论数=真实明细数（§3.2.3 / §12.7） |

---

## 4. 构建、运行与验证

### 4.1 常规命令

```bash
cd /d/proj/ad-system

# 共享前端同步（改 shared/frontend 后必做）
node scripts/sync-frontend-shared.mjs

# 后端打包（四选一/全跑；Git Bash 下路径）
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

工具位置：Maven 在 `.tools/apache-maven-3.9.9/bin/mvn`（PowerShell 用 `mvn.cmd`）；Node v24；本机 JDK 21（编译目标 17）。前端 node_modules 已装好。PowerShell 里可用 `npm run build`、`Invoke-WebRequest`；`Invoke-RestMethod` 没有 `-Form`，上传测试用 `curl.exe -F "file=@relative/path"`。

### 4.2 本地 Docker 栈

当前本地 9 个容器应在运行（`docker compose ps`：platform/ecommerce/news-media/feed-media + 4 DB + nginx）。本地最新 jar（2026-12-23 注入）：platform/news-media/feed-media/ecommerce 均为**排序 v2 + 共享注册引导前端 + 注入时全部当前源码**（平台含试算/引导接口、种子图文修复与引导覆盖过滤；新闻/信息流含 `contextTags` 精确 URI 透传；电商含 40 张 `products/real` 图片与共享登录页）；四者均通过 §4.3 注入，不是完整镜像重建。注入时 jar：platform **59,570,271B（已含种子/覆盖修复）**、ecommerce 65,886,543B、news 64,520,462B、feed 62,493,022B；Docker 重启或 `docker compose up -d` 后先核对/重新注入。

```bash
docker compose ps
docker compose up -d        # 用现有镜像恢复全栈（不会带上未打包的新代码！）
docker compose up --build -d <service>   # 完整重建（网络好时用）
docker compose logs --tail=50 <service>
```

注意：`docker compose up -d` 使用旧镜像（我们没做完整 build），可能把当前 jar 注入的代码覆盖回旧镜像！**重建/升级前先确认镜像是否含新代码；若只是跑当前已验证的版本，别随便重建。** 这种旧镜像我本地没做全新 `--build`；要持久化新代码需要完整 build（联网好时）。**不要 `down -v`**。

### 4.3 本地快速验证最新代码（jar 注入法）

```bash
cd /d/proj/ad-system

# 1) 前端构建（把新静态资源写进 backend/src/main/resources/static）
(cd <site>/frontend && npm run build)

# 2) 后端打包（把新 static 打进 jar）
.tools/apache-maven-3.9.9/bin/mvn -f <site>/backend/pom.xml -DskipTests package

# 3) 注入容器并重启
docker cp <jar> <container>:/app/app.jar
docker restart <container>

# 4) 等就绪（路径入口或直接端口：http://localhost:8081/ 等）
for i in $(seq 1 45); do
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

限制：jar 注入只影响当前运行容器；若之后 `docker compose up -d` 重建容器（没 build 新镜像）会回到旧镜像代码。要持久化要走完整 `--build`。平台登录 token 存 DB，重启不受影响；`merchant`、`provider_feed` 等 seed 账号在平台新 jar 启动时自动补（`findByUsername` 不存在则新增）。

### 4.4 验证标准（每轮改动都要做）

1. **构建层**：相关前端 `npm run build`、后端 `mvn package`、`docker compose config --quiet` 退出码 0；共享源 `cmp` 一致。
2. **契约层**：用真实 HTTP 核对状态码 + Body；旧参数兼容（无 `page` 仍 List）。
3. **功能层（L0）**：浏览器真实操作（登录/搜索/上传/审核/浏览/点击/改权重/新建广告），核对 DOM 与 DB/API 变化；关键页面截图。
4. **回归层**：
   - 用消费者账号（如 `stage1_62n9o / Test123456`，uid U009）登录电商三站；浏览商品 → 自动上报 → news/feed 返回相关广告（`matchReason`，带真实 slotId）。
   - 带 token 请求 `/news|feed/api/ads/serve?uid=…&token=…&slotId=news-banner-1|feed-card-1`；平台直连 `/api/ads/serve` 无 slotId 应 400。
   - 上报曝光/点击后平台报表数字增加；重复 `requestId` 返回 `DUPLICATE`（阶段二已加事务锁 + 唯一约束，并发同 requestId 只记一次）。
   - 三角色登录/越权（advertiser/provider 访问 admin 403）；provider 只看到本媒体，admin 全量。
   - 商家登录：`merchant / 123456` → 商品管理；无 token 写 product 返回 401。
   - 新记录时间应为北京时间（查 DB `created_at` 与 `Get-Date`；不要看容器 date）。
   - 四站 HTTP 200、无 console error、窄屏无横向溢出（390）。
5. **文档**：第三轮记录更新 `PHASE3_PLAN.md`；前两轮在 `PHASE2_PLAN.md`。每阶段记录改动、证据、回滚、状态、线上是否已验证。
6. **提交**：`git add -A && git commit -m "..." && git push origin main`。

### 4.5 关键接口速查（真实路径）

- **平台** `http://localhost/platform/api`（直接端口 `http://localhost:8082/api`）：
  - `POST /auth/login`（`{username,password}` → `{token, role, username, memberId}`；**每次登录会轮换 token，旧 token 立刻失效**）；`GET /auth/me`（`X-Token` → username/role/memberId；无效 401）
  - `POST /identity/register`、`/identity/login`、`GET /identity/resolve|me|users`
  - `POST /events/browse|impression|click`；`GET /ads/serve?uid=&slotId=&token=`（平台层 slotId 空 400；媒体端代理通常补默认/请求 slot。**4A 起** 额外要求调用方 `X-Api-Key` 对应 MEDIA 会员，并按 `platform_slot` 校验归属：未知/停用返回 200 `{ad:null,reason:"slot_unavailable"}`，跨媒体返回 403；`ad` 空时响应含 `uid/identifiedBy/reason`）
  - `POST /advertiser/ads`、`GET /advertiser/ads`；`GET /report/ads|settlements?q&page&size|summary|timeseries?days`
  - `GET /admin/members?q&page&size`、`POST /admin/members`、`DELETE /admin/members/{id}`
  - `GET /admin/ads/pending|all`、`POST /admin/ads/{id}/review`（`{approve, reason}`）
  - `POST /media/slots/sync`（服务端媒体调用，已加入 `SignatureFilter`：X-Api-Key 必须 MEDIA，body `{slotKey,name,size,enabled}`；按 slotKey upsert、归属不符 403）；`GET /admin/slots`（仅 ADMIN 只读全部登记广告位）
  - `GET /admin/users/{uid}/interests`、`POST /admin/users/{uid}/interests`（`{tag, weight, operator, reason}`）、`GET /admin/users/{uid}/interests/audits`
  - `GET /report/settlements`：provider 只返回本媒体；admin 全部；advertiser 403。`summary`/`timeseries` 的 provider 已用 `mediaMemberId` 过滤。
- **电商** `http://localhost/shop/api`：
  - `GET /products?q&category&tag&minPrice&maxPrice&sort&page&size`、`GET /products/categories`、`GET /products/{id}`（公开）
  - **`POST /products`、`PUT /products/{id}`、`DELETE /products/{id}`**：要求 `X-Token`=商家 token（平台 `merchant` 的 token）；无/无效 401；字段 `name/category/price/tags/brand/description/sales/imageUrl`
  - `POST /browse`（会自动上报，token→uid；body `{uid,productId,token}`）、`GET /browse/history?uid&page&size`
  - `POST /ads/upload`（multipart `file`，5MB，图片类型白名单）、`POST /ads`、`GET /ads?page&size&status`、`GET /ads/report`
- **新闻** `http://localhost/news/api`：`GET /content?q&category&page&size`、`GET /content/categories`、`GET /content/{id}`、`GET /slots`（4A 起只返回启用广告位；字段增 `enabled/updatedAt`）、`GET /ads/serve?uid|token&slotId`、`POST /events/impression|click`；**真实阅读** `POST /content/{id}/view`（body `{token}`；须有效平台身份，401/404，返回 `{views}`，`views+1` 持久化）；**4A 媒体主** `GET/POST /api/provider/slots`（POST `{name,size}`→生成 `news-slot-<8hex>`）、`PUT /api/provider/slots/{id}`（`{name,size,enabled}`），须 header `X-Token` 为新闻归属 SLOT_PROVIDER(member2) 的平台 token
- **信息流** `http://localhost/feed/api`：`GET /content?q&tag&page&size&token`（带 token 时返回 `likedByMe/sharedByMe`；无 `page` 仍返回全量 List）、`GET /content/tags`、`GET /content/{id}?token`、`GET /content/{id}/comments`、`GET /slots`（4A 起只返回启用广告位；字段增 `enabled/updatedAt`）、`GET /ads/serve?uid|token&slotId`、`POST /events/impression|click`；**真实互动** `POST /content/{id}/like`（body `{token}` → `{liked, likes}`）、`POST /content/{id}/share`（body `{token}` → `{shared, shares}`）、`POST /content/{id}/comments`（body `{token, body}` → `{comment, comments}`；空/超长 400，无效 token 401）；**4A 媒体主** `GET/POST /api/provider/slots`、`PUT /api/provider/slots/{id}`（生成 `feed-slot-<8hex>`），须 header `X-Token` 为微光归属 SLOT_PROVIDER(member3) 的平台 token
- 演示账号（密码均 `123456`）：
  - 平台：`admin`（管理员）、`advertiser`（投放商，member1）、`provider`（新闻头条媒体主，member2）、`provider_feed`（微光信息流媒体主，member3）、`merchant`（电商商家，ADVERTISER，member1；**请从电商站「商家登录」使用**）。
  - 消费者：注册即可；测试账号 `stage1_62n9o / Test123456`（U009）、`lpcheck_3k497 / Test123456`（U008 等）。`merchant` 与 `advertiser` 是两个不同 token 的账号，不要互相替代登录。
- 浏览器密码：四站同 origin (`localhost` 路径) 会在 Chrome 密码管理器共用列表，见 §6.12 / `PHASE3_PLAN.md §10`。

---

## 5. 关键实现逻辑（改代码前先看）

- **兴趣匹配与广告投放**：`ad-platform/backend/.../service/AdServeService.java`。按用户兴趣标签与广告 `targetTags` 交集权重求和，得分最高胜出；无匹配回退通用广告；`matchReason` 如 `兴趣标签: 数码` 或 `兴趣标签: 通用`。改权重/兴趣立即影响投放。管理员改权重写 `interest_audits`。`AdServeController` 第三轮强制 `slotId` 非空（400），记录 `AdRequestLog.slotId`；广告位目前仅此程度（没有按 slot 差异化投放/CRUD）。
- **计费现状（阶段二已加固）**：`BillingService` 要求 `adId/slotId/requestId` 必填，`X-Api-Key` 必须对应 `MEDIA` 类型会员，广告必须 `APPROVED`，预算 ≤0 返回 `BUDGET_EXHAUSTED`；`billingLock` + `TransactionTemplate` 保证查重/写事件/扣费/结算同事务，`impression/click.request_id` 唯一约束兜底捕获并发重复；预算不足时按剩余预算截断，`Settlement.amount` 等于实扣，预算不为负；CPC 每次有效点击扣费，CPM 每累计 1000 次曝光结算一次；结果码 `OK/DUPLICATE/AD_NOT_FOUND/INVALID_REQUEST/AD_NOT_ACTIVE/INVALID_MEDIA/BUDGET_EXHAUSTED`。
- **媒体归属与报表口径**：`Impression`/`Click` 可空 `mediaMemberId`；历史事件按 slot 回填（news-banner-1→2，feed-card-1→3；无 slot 的 2 条曝光/1 条点击保持 null，只计 admin）。`ReportController.summary`：provider 曝光/点击用 `mediaMemberId` 过滤，settlements 本媒体；admin 全量；advertiser 自身。`timeseries`：provider 同 filter；admin/advertiser 原逻辑。`settlements` 原本就按 provider 的 mediaMemberId 过滤。跨站 HMAC 签名（阶段二）只在四个服务端接口强制；`README.md` 旧说明留待阶段三更新。
- **内容真实互动（2026-12-22 反馈修复，勿回退）**：`feed-media/backend` 新增 `content_like` / `content_share` / `feed_comment` 表（实体 `ContentLike` / `ContentShare` / `FeedComment` + Repository），`Content` 新增 `shares` 列与 `@Transient likedByMe/sharedByMe`；`FeedInteractionService` 处理点赞/转发切换（按 `(contentId, uid)` 唯一约束 + `@Modifying` 原子 JPQL 增减 `likes/shares`，清 persistence context 后重新读取）与评论新增（`comments` 用 `FeedCommentRepository.countByContentId` + `ContentRepository.setComments` 保证等于真实评论明细数）；`PlatformIdentity`（feed/news 各自一份）经 `CrossSiteClient` 调平台 `/api/identity/me?token=` 校验消费者 token 得到可信 `uid/username`（列表仅用于标记，写接口无效即 401）。`ContentController` 新增 like/share/comments 端点并兼容原有 list/get。新闻 `ContentRepository.incrementViews` + `ContentController` `POST /content/{id}/view` 必须 `@Transactional`（否则 `TransactionRequiredException` 500，已修）。两站前端：信息流 `PostCard`（赞/转发/评论弹窗，见 `feed-media/frontend/src/App.jsx`）与新闻 `openDetail`（打开即上报并同步详情与列表 views，见 `news-media/frontend/src/App.jsx`）；共享样式追加 `body[data-site="feed"]` 评论弹窗与 active 样式（需同步脚本）。种子 `upgradeLegacyGenerated` 只处理 `legacy` 旧模板行，不再每次启动重写 `covers/real/` 真实行；信息流 `applyRealPost` shares 种子、comments 初始 0，`backfill()` 首次 shares 基线；新闻演示 views 保留初始值。**`likes`/`shares` 保留演示基线，真实操作在基线上增减；`comments` 仅等于 `feed_comment` 实际行数**。
- **广告位管理（4A，勿回退）**：平台 `PlatformSlot` 实体（`platform_slot` 表，`slotKey` 唯一、`mediaMemberId`、name、size、enabled、updatedAt）；`SeedData` 预置 `news-banner-1→m2` / `feed-card-1→m3`；`MediaSlotController` `POST /api/media/slots/sync`（`SignatureFilter.PROTECTED_PATHS` 已加，归属以 X-Api-Key 解析出的 MEDIA 会员为准，不能跨媒体 upsert）；`AdminSlotController` `GET /api/admin/slots` 仅 ADMIN 只读；`AdServeController.serve` 要求 `@RequestHeader X-Api-Key` 属于 MEDIA 会员，按 `PlatformSlot` 校验：未知/停用返回 `{ad:null,...,reason:"slot_unavailable"}`，跨媒体 403；`emptyAd` 用 `LinkedHashMap` 支持 null。媒体 `AdSlot` 增 `enabled`（null 当启用）、`updatedAt`；`SeedData` 只填空；`SlotController` 公共列表过滤 `enabled != false`。媒体新增 `ProviderAuth`（调平台 `/api/auth/me`，要求 `SLOT_PROVIDER` 且 memberId==`site.owner-member-id`：读者/失效 token 401，他媒体主或非媒体主 403）、`SlotPlatformSync`（`ApplicationReadyEvent` 启动同步全部 + 单 slot 同步；平台不可达仅 warn）、`ProviderSlotController` `/api/provider/slots`（GET 全部、POST 生成 `news-slot-`/`feed-slot-`+8hex、PUT 改 name/size/enabled；无 DELETE）。**前端（验收反馈后）**：媒体站的 `ProviderSlots.jsx`/`providerEntry`/`news_portal`/`feed_portal` 与相关 CSS 已全部删除，媒体站只有读者登录；广告位管理 UI 在广告平台 `ProviderSlotAdmin.jsx`（`/slots` 仅 `SLOT_PROVIDER` 可编辑；页面从 `/auth/me` 取 memberId→2/3→调对应媒体后端 `/api/provider/slots`，兼容直连端口/路径/子域）；`HOME.SLOT_PROVIDER='/slots'`、导航有「广告位管理」；管理员 `/slots` 仍只读 `SlotAdmin`（4 条、无 Switch）。所有媒体后端 provider API 保留（平台前端调用它们，三方仍四库归属）。详见 §3.2.5。
- **时间**：四个 `*Application.main` 在 SpringApplication.run 前设 `TimeZone.setDefault("Asia/Shanghai")`；实体用 `LocalDateTime.now()`（无时区）。本地旧库已 +8h；容器 OS 时间仍是 UTC（`docker exec date` 会显示 UTC），不要因此以为修复失效；看 DB 新记录或 API 时间。**不要再对本地库做 +8h**。线上旧库部署时需要做一次（§7.2）。
- **登录与身份**：消费者三站用签名 token（`/identity/login|register`）→ 本站 localStorage token；`useIdentitySession` 调 `/identity/me` 恢复；token 决定 uid。商家在电商 `MerchantLogin` 调平台 `/auth/login` 用 `merchant`，token 存 `shop_merchant_token`；平台 `GET /auth/me` 供恢复；电商商品写接口通过 `ProductController.isMerchant` 调平台 `/auth/me`（要求 role ADVERTISER + memberId=1）。平台用户 token 存 DB，登录轮换。
- **上传**：电商 `AdvertiserController` 对广告图片做类型白名单（jpg/png/gif/webp/bmp）+ 5MB + 安全文件名 + 友好 413；nginx `client_max_body_size 6m`；上传文件在电商容器 `/app/uploads`（无卷，重建会丢）。`/uploads/**` 由 nginx 在 80 上（子域名与路径两种 server）以及直接端口前端 `mediaAssetUrl` 转发/重写到 8081；Vite dev 有 `/uploads` proxy。广告素材 seed 多数是 data URL，真实上传测试是 `/uploads/1797669565684_7-watch.jpg`。
- **数据补水约定**：各站 `SeedData`/`ProductService` 的 seed 只在空库执行，`backfill()` 只填空值；新增列 `ddl-auto:update`；保持相对路径静态资源（`products/xxx`、`covers/xxx`）同时适配 `/shop/` 与 `shop.` 子域名。`SeedData` 新账号用 `findByUsername(...).isEmpty()` 后补，不覆盖已有。
- **前端视觉**：四站风格隔离——电商「清新现代生活方式商城」（薄荷冷白底、翡翠绿主色、暖橙点缀、白色轻盈顶栏、大圆角与胶囊控件、绿色渐变 Hero；`theme.js` 有独立 `ecommerceTheme`）、新闻「报纸编辑风」（纸白、衬线报头、经典红）、信息流柔和社交风、平台墨线 Focus 浅色 + 黑顶栏 + 荧光绿；改 shared 样式用 `body[data-site="..."]` 限定。平台 `console.css` 仅平台用，不复制。

---

## 6. 本地环境与常见坑

1. **Windows + Git Bash**：路径用 `/d/proj/ad-system`；工具调用用工作区相对路径。PowerShell 下也可用（`Invoke-RestMethod` 无 `-Form`，上传用 `curl.exe -F "file=@相对路径"`）。
2. **curl 上传测试**：Git Bash 的 `/tmp` 路径会被翻译失败，建临时目录（如 `.tmp-verify/`）用相对路径发；测试后删除。我们前几轮 CDP 验证脚本都是临时放 `.tmp-*` 后删除，目前工作区没有保留。
3. **中文 JSON**：命令行手写中文 body 可能编码 400；用文件 `--data-binary @file` 或 PowerShell `ConvertTo-Json` + `Invoke-RestMethod -ContentType 'application/json'`，或用 Node fetch。终端显示中文可能因代码页乱码，不代表后端存乱码；读 API JSON/网页确认。
4. **平台登录 token 轮换**：`/api/auth/login` 每次调用让该账号旧 token 立刻失效。`provider`/`provider_feed`/`admin` 各是独立账号，但同账号重复登录会互踢；`advertiser` 是 `AdvertiserTokenProvider` 后台自动登录用的账号——在平台 UI 用它登录后，电商后台缓存 token 会失效；遇到 ecommerce 创建广告/同步失败可重启 ecommerce（清缓存）或别再手动用 advertiser 登录。`merchant` 与 `advertiser` 是不同登录名，都 member1。
5. **Docker**：本地完整 `docker compose build` 可能因网络很慢/守护重启；用 §4.3 jar 注入。不要 `docker compose down -v`（清库）；不要删 `.codebuddy/`。`docker compose config --quiet` 安全。**特别提醒** `docker compose up -d` 用旧镜像，可能覆盖当前 jar 注入的最新代码。
6. **浏览器自动化**：无内置浏览器依赖；此前用临时 Node + Chrome CDP 脚本（`--headless=new`，`--remote-debugging-port`，Chrome 路径 `C:/Program Files/Google/Chrome/Application/chrome.exe`，`Emulation.setDeviceMetricsOverride 1440x900`，`Runtime.evaluate` 点击/读 DOM；截图 `Page.captureScreenshot`）。测完杀 Chrome、删临时 profile/文件。用新 profile 前 localStorage 为空；同一 `localhost` 的 localStorage 会跨路径持久（不同 key 分站）。
7. **重启容器后 token**：平台 token 存 DB，重启不失效；如果重启期间页面加载后又被别处登录轮换，旧页面请求会 403。
8. **勿将本地测试残留当 bug**：`U001` 户外权重历史变化、ad5 等计数增加、U009 `stage1_62n9o` 的多次点击/结算、ad8/9 测试广告等都是联调数据。ad9 的 `/uploads/...` 文件可能已随容器重建丢失。
9. **端口/进程**：Vite dev 端口 522/5181/523/524；Docker 占 80 与 8081–8084；本地 PostgreSQL 免服务方案见 README，但当前主要走 Docker 栈。直接端口 `http://localhost:8081/` 等已被验证：登录、localStorage 隔离、端口模式上传素材显示都通。
10. **时间不要二次迁移**：本地数据库已完成一次 +8h 与 media_member_id 回填；再次运行 UPDATE 会变成 +16h/重复。线上未迁移，§7.2 是给线上用的（需确认线上旧值确为 UTC）。`docker exec date` 仍 UTC 是正常的，因为只设了 JVM 默认时区，没有改容器 OS 时区。
11. **媒体报表归属**：`provider`（新闻，member2）与 `provider_feed`（微光，member3）的 summary/timeseries/settlements 都按本媒体；`admin` 全部。若改 `ReportController` 别把 provider 过滤改回 `countByAdId`（那是修复前的 bug）。旧数据未归属的 2 条曝光/1 条点击（slotId 为空）只计 admin。
12. **浏览器密码管理器/Multi-site account isolation**：`/shop/ /platform/ /news/ /feed/` 同 origin(80) → Chrome 密码保存列表会共享；用直接端口 `8081/8082/8083/8084`（已验证四个 origin 的 localStorage 互不可见）或四个 Chrome Profile。Chrome 即使子域名也可能同站共享凭据，别把子域名当严格隔离。端口模式上传广告素材已由 `mediaAssetUrl`（news/feed App）从 `/uploads/` 改指 `:8081`，实测 naturalWidth 700。详见 `PHASE3_PLAN.md §10`。
13. **测试数据关键值（截至交接）**：消费者 `stage1_62n9o / Test123456`（uid U009）；账号 `merchant / 123456`（ecomm 商家）、`provider_feed / 123456`（微光媒体主）、`provider / 123456`（新闻媒体主）、`admin / 123456`、`advertiser / 123456`。上传测试文件 `/uploads/1797669565684_7-watch.jpg`（当前电商容器内；重建会没）。阶段二多个「阶段二-*」测试广告与兴趣标签（见 §3.2）。**阶段三反馈真实互动残留**：feed content 12 `51 赞/1 评论/218 转发`、13 `80 赞/1 评论/235 转发`、14 `109 赞/1 评论/252 转发`；`feed_comment` id 1（12）、2（13）、3（14）均 U009；`content_like`/`content_share` 各 3 行；news content 5 `views=804`（见 §3.2.3）。**4A 测试残留**：news slot id2 `news-slot-f9d858a7`（阶段4A-右栏广告位-已改名 / 300x600 / 启用）、id3 `news-slot-612af0fd`（阶段4A-UI右栏位-已改 / 320x100 / 停用）；`platform_slot` 4 行（news seed #1、feed seed #2、上述 #3/#4）；feed slot 仍仅 id1 `feed-card-1`；未产生新曝光/点击/结算，仅 `ad_request_log` 多了几次 serve 请求。**排序 v2 本地验收残留（2026-12-23）**：新增消费者 U025–U031（`rank_verify_20261223191510`、`rank_verify_ctx_20261223111536`、`ui_verify_20261223111723`、`ui_verify_20261223111806`、`ui_verify_20261223111901`、`ui_verify_skip_20261223111910`、`ui_verify_skip_20261223111953`）；U025/U028/U029 有手机/数码权重 1.0，其他无兴趣；**2026-12-23 种子图文/覆盖修复后快照**：ad18（ad3 creative→`/products/3-earbuds.jpg`，新增 ad18 `NOVA 智能运动手表 健康监测` 定向 `手表,健康,运动`）；ad_request_log=530 / impression=1455 / click=35 / settlement=35 / user_interest=65 / interest_audit=17（含用户验收期正常浏览/调整）；标签目录 18 个且引导选项全部有广告覆盖（使用人数 数码11/手机10/拍照7，动态聚合）。不要依赖这些数据永远一致，测试残留会增长；不要为清理数据而重置本地库。

---

## 7. 线上部署（由用户执行，Agent 给命令/排查）

- 用户线上域名：`shop/platform/news/feed.liyifei22529.xyz`；服务器项目目录一般为 `/home/admin/ad-system`（旧目录备份 `/home/admin/ad-system.bak`）；当前无 SSH 私钥/凭据，`ssh admin@47.117.49.190` 和 root 均 Permission denied（曾给用户生成临时公钥 `dsh-deploy-2026-12-19`，未确认添加；不要再假定可 SSH）。
- 一键更新脚本 `scripts/deploy-update.sh`：从 `https://codeload.github.com/9527LYF/ad-puttinng-system/zip/refs/heads/main` 下载 zip → 解压 → 备份旧目录 `.bak` → 替换 → compose down + build + up -d + restart nginx → 清理 `.bak`（`63ec489` 修复过清理权限）。服务器 `~/deploy-update.sh` 可能是旧副本，更新方法：

  ```bash
  curl -fL -o ~/deploy-update.sh \
    https://raw.githubusercontent.com/9527LYF/ad-puttinng-system/main/scripts/deploy-update.sh
  chmod +x ~/deploy-update.sh
  bash ~/deploy-update.sh
  ```

  找不到目录：`APP_DIR=/home/admin/ad-system bash ~/deploy-update.sh`（脚本不会 `down -v`）。接手时以仓库最新 `main` 为准，不要假定服务器已部署当前提交；公网仍需用户部署并回贴验证结果。
- **部署后验证**：`docker compose ps` 9 个 Up；四子域名 HTTP 200；浏览器走登录/主链、商家登录、provider/provider_feed 结算归属、上传素材展示。注意阶段二起跨站签名含 query 与 ±5min，**四个后端（platform/ecommerce/news-media/feed-media）必须同时更新**；`scripts/deploy-update.sh` 会整仓 replace 并整套 compose，符合要求。回滚：旧 `.bak` 目录回退，DB 卷不动，不 `down -v`。旧备份清理：`sudo rm -rf /home/admin/ad-system.bak ~/.ad-system-update`。

### 7.1 新账号/种子数据

- 新平台 jar 启动时 `SeedData` 自动补 `merchant`、`provider_feed`（`findByUsername` 缺则新增；老库也会加，不需要手动 SQL）。原 admin/advertiser/provider 不变。
- 新账号密码均 `123456`。

### 7.2 线上旧库必须做的一次性迁移（重要，目前尚未做）

线上老数据是在旧代码（UTC）下写入的，新 jar 启动后 JVM 才是北京时间；并且旧 `impression/click` 没有 `media_member_id`。**部署这个版本时必须在线上库做一次**（先 `pg_dump` 备份；停四个 app 容器再改；**只做一次，不要重复**）：

1. **时间 +8 小时**（`timestamp without time zone` 列，按旧 UTC 值搬到北京时间）：
   - `adplatform`：`ad_request_log.created_at`、`click.created_at`、`impression.created_at`、`interest_audit.created_at`、`settlement.created_at`、`user_interest.updated_at` → 各 `+ interval '8 hours'`；
   - `ecommerce`：`browse_event.created_at`；
   - `newsmedia` / `feedmedia`：`content.published_at`。
   - 本地已做过，线上需执行（本地不要重做）。
2. **媒体归属回填**：新代码接替后 Hibernate `ddl-auto:update` 会加 `impression.media_member_id` / `click.media_member_id`；或在启动前手工：
   ```sql
   ALTER TABLE impression ADD COLUMN IF NOT EXISTS media_member_id bigint;
   ALTER TABLE click ADD COLUMN IF NOT EXISTS media_member_id bigint;
   UPDATE impression SET media_member_id = CASE WHEN slot_id='news-banner-1' THEN 2 WHEN slot_id='feed-card-1' THEN 3 ELSE NULL END WHERE media_member_id IS NULL;
   UPDATE click SET media_member_id = CASE WHEN slot_id='news-banner-1' THEN 2 WHEN slot_id='feed-card-1' THEN 3 ELSE NULL END WHERE media_member_id IS NULL;
   ```
   （旧数据无 slotId 的保持 NULL，只计 admin；这是可接受口径，详见 `PHASE3_PLAN.md §9.4`。）
3. **信息流评论数对齐（新表已建后执行一次）**：新代码启动时 Hibernate 会创建 `content_like` / `content_share` / `feed_comment` 表并加 `content.shares` 列。旧库 `content.comments` 是上一轮的伪造种子数，与真实评论明细不一致；在 `feedmedia` 库执行一次：
   ```sql
   UPDATE content c SET comments = (SELECT count(*)::int FROM feed_comment f WHERE f.content_id = c.id);
   ```
   （本地已执行；线上新库若全新生成且 comments 初始 0 无需担心；已有旧库必须执行一次。`shares` 首次启动由 `backfill()` 自动补演示基线，`likes`/`shares` 的演示基线保留，之后真实操作持久化。）
4. 迁移完再启平台/其他容器。验证：四站 200、`/api/report/summary` 的 provider=本媒体、admin=全部；新点击 `created_at` ≈ 当前北京时间；信息流列表带 token 正常、点赞/转发/评论接口 200 并写入数据库，新闻阅读 `POST /content/{id}/view` 递增并重启保持。若旧库的值不是 UTC（需先确认），不要盲目 +8。行数变化可参考 `PHASE3_PLAN.md §9.2`。
5. **4A 广告位管理上线（无手工 SQL）**：新 platform jar 启动会自动建 `platform_slot` 并由 `SeedData` 补 `news-banner-1`/`feed-card-1` 两条；新 news/feed jar 启动会为旧 `slot` 自动加 `enabled`/`updated_at` 列（`SeedData` 把 null 置 true/now），并在 `ApplicationReadyEvent` 把所有 slot 同步到平台。部署必须包含 platform/news/feed 新 jar（用 `deploy-update.sh` 整仓 compose up 即可）。如果媒体先于平台 ready 启动，启动同步会打 warn（不阻断），之后等平台 200 后执行 `docker compose restart news-media feed-media`（或任意一次媒体主后台保存广告位）触发重试；验证 `platform_slot` 有两平台 seed 行且 `GET /admin/slots`、`GET /news|feed/api/slots` 正常，广告位新接口返回 200，旧 seed serve 正常。无破坏性迁移、回滚只回代码并保留新表/列即可。

---

## 8. 新 Agent 上手清单

### 8.1 接手后第一步（只读核验，不自动改代码）

1. 执行 `git status --porcelain=v1 && git log -5 --oneline && git branch --show-current`；确认分支是 `main`、工作树干净、并以实际提交为准更新交接状态。
2. 读取 `PHASE3_PLAN.md` 的 §0–4、§7、§11–§12、`PHASE4_PLAN.md` 的 §0–2、§5–8 和本文件的 §3.2.4、§3.3、§3.4、§6、§7.2；不要只看文件名或提交摘要。
3. 执行 `docker compose ps`；确认四应用、四数据库、Nginx 共 9 容器中应用与数据库是否运行；先核验，不要重建容器。
4. 核验四站入口：`/shop/`、`/platform/`、`/news/`、`/feed/` 或 `8081/8082/8083/8084` HTTP 200；确认共享前端副本一致。
5. 在没有收到明确阶段验收指令前，只做只读核验、复现用户反馈或修复已明确的验收问题；不要开始下一阶段或超范围改动、不要部署线上、不要清库、不要迁移时间、不要重建旧镜像。

### 8.2 阶段推进规则

- **当前状态：第四阶段全部完成并获用户验收通过（4A、4B、4C；4C 于 2026-12-22）；2026-12-23 排序 v2 + 种子图文/引导覆盖修复已完成本地验证、待用户验收**。排序 v2：四前端 build/四后端 package、真实 HTTP 导航轮播/中文上下文代理/引导/试算、无头浏览器注册弹窗选标签与跳过、console error 0；同日修复 ad3 素材、补齐 ad18（手表/健康）、引导选项按可投广告覆盖过滤，**46 例测试全过（平台 41 + 新闻1 + 信息流2 + 电商2）**；无表/列/迁移、未清库。此前 4C 的停平台补报≤60 秒/幂等、迁移 SQL 幂等结论保持有效。**无下一阶段**；未经用户明确指令不要继续扩展算法、线上部署或清库；部署须用户执行并回贴结果。
- 用户反馈 4A 问题：复现并保存证据 → 定位根因 → 小范围修复 → 真实 HTTP/CDP 验证 → 更新本文件与 `PHASE4_PLAN.md` → 提交并 push → 请用户再次验收该反馈。历史阶段三反馈流程见 `PHASE3_PLAN.md §12.7`。
- 不要把提交、文档、运行状态、线上部署混为同一含义；只有用户回贴线上验证结果后才能标记线上已部署/已验收。

### 8.3 修改执行清单

1. 改公共前端：修改 `shared/frontend/` → 运行 `node scripts/sync-frontend-shared.mjs` → 构建受影响站点并核验四站副本哈希/`cmp`。
2. 改某站前端：该站 `frontend/` 执行 `npm run build` → 对应 `backend/` 执行 `mvn -DskipTests package` → `docker cp jar` + `docker restart`；仅在需要持久化或用户明确要求时考虑完整镜像 build。
3. 改后端：打包对应后端 jar、注入运行容器并重启；需要跨站签名的改动必须同时核验四个后端。
4. 验证按 §4.4（构建、真实 HTTP、浏览器、主链、时间、账号隔离、console error、390 窄屏）；不要用本地测试残留替代真实验收。
5. 新问题记录到 `PHASE4_PLAN.md`（4A/4B/4C）或历史 `PHASE3_PLAN.md` 与对应交接记录；同步相关提交说明。
6. 提交前执行 `git diff --check`、`git status --short`，确认临时目录已删除；默认提交并 push：`git add -A && git commit -m "..." && git push origin main`。
7. 若要上线：只能让用户执行/授权部署；先更新服务器脚本，再提醒执行 `bash ~/deploy-update.sh`，并要求用户完成 `§7.2` 的一次性迁移（4A 无手工 SQL，但需确认 platform/news/feed 都升级且启动同步成功）及回贴结果。没有回贴前不得声称线上已验证。

### 8.4 禁止动作与数据保护

- 禁止 `docker compose down -v`、删除数据库卷、清库或为好看重置测试数据。
- 禁止重复执行本地时间 +8h、重复执行媒体归属回填或重复迁移已迁移字段。
- 禁止在未获用户阶段验收前开始下一阶段或超范围改动，禁止把“本地验证通过”说成“用户验收通过”。
- 禁止用 `docker compose up -d` 或完整 build 随意覆盖正在运行的 jar 注入状态；先确认目标镜像包含当前提交。
- 禁止修改固定演示账号密码、合并四库、引入新安全框架/队列/图表库、改动前端 `base:'./'` 或破坏跨站签名协议。
- 禁止回退已记录验收修复（§3.2.3、§3.2.4、§3.4、§11.5–§11.9）；修复新问题时保留原行为并做回归。
