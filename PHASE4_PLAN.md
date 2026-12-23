# 第四阶段改良计划：先补广告位运营闭环，再做投放质量与可靠性

> 更新日期：2026-12-22　基准提交：`a2c3ff5`  
> 依据：第三阶段验收通过后的改进建议（用户已批准）  
> 状态：**第四阶段 4A（广告位管理闭环 + 四轮验收反馈）、4B（投放控制/频控/广告位报表 + 真实兴趣标签下拉反馈）、4C（浏览失败补报/幂等、自动化测试与 3→4 迁移收尾）均已完成并获用户验收通过（2026-12-22）；第四阶段全部完成**

## 0. 背景与判断

前三阶段已把题目硬要求的主链（四站四库、审核、浏览上报、兴趣匹配、计费结算、报表归属）打通。第四阶段重点补两类东西：自己 `PLAN.md` 里承诺过但还没实现的 **R10「广告位管理」**，以及让投放从「能演示」变成「可运营、可解释」的控制手段。

分 3 个小阶段，每段做完停下验收：

- **4A（P0，先做）**：广告位管理与媒体主入口 —— 补齐最大欠账
- **4B（P1）**：广告投放生命周期 + 频控 + 广告位报表
- **4C（P2）**：浏览失败补报 + 测试/发布收尾

## 1. 建议清单（按性价比排序）

| 优先级 | 建议 | 当前证据（缺口） |
|---|---|---|
| **P0** | 广告位管理闭环 + 媒体主入口（R10） | 每个媒体只有 1 个 seed `AdSlot`；只有 `GET /api/slots`，没有增删改；媒体没有广告位管理界面；`AdServeService.serve(uid, slotId)` 只把 slotId 写日志；provider 工作台只有结算；"广告位提供者账号属于媒体网站"在媒体站没有入口 |
| **P1** | 投放商控制：暂停 / 恢复 / 增加预算 | `AdvertiserController` 只有 `POST /ads` 和 `GET /ads`；广告没有 `PAUSED` 状态，预算花完只能新建；没有编辑/暂停/充值入口 |
| **P1** | 频次控制（防同一用户反复看同一条） | `AdServeService` 永远选分数最高的同一条；没利用已有 `AdRequestLog(uid, adId, slotId, createdAt)` 做频控/轮换 |
| **P1** | 按广告位统计 | `summary/timeseries` 只按媒体会员过滤，没有 slot 维度；provider 看不到「各广告位表现」 |
| **P2** | 浏览行为失败后自动补报 | `BrowseService.record` 同步调平台失败只 `log.warn`，本地 `BrowseEvent.synced=false`，没有重试任务；且 browse 请求没有 `requestId` 幂等键 |
| **P2** | 测试与上线交付 | 17 个测试只在 `ad-platform`；电商商品管理、信息流互动、新闻阅读没有自动化测试；线上未部署，迁移脚本仍是手工 SQL；最新代码只靠 jar 注入 |
| 暂不建议 | 视频媒体、真实推荐算法/机器学习、在线支付充值、SSO/OAuth2、CPA | 与题目和目标无关，成本高；当前应优先补 R10 与运营闭环 |

**如果时间只够做一组：选 4A。**

## 2. 阶段 4A：广告位管理闭环（P0）

**目标**：媒体主能在自己媒体站登录、创建/改名/改尺寸/启停广告位；平台登记广告位归属与尺寸，请求广告时校验 slot 真实存在、启用且属于该媒体；前端使用启用中的广告位。不改现有消费端登录与投放主链。

### 数据

- `news-media` / `feed-media` 的 `slot`（`AdSlot`）新增：`enabled`（Boolean，默认 true）、`updatedAt`（LocalDateTime）。旧数据 `enabled==null` 时 backfill 为 true。
- `ad-platform` 新增 `platform_slot` 表（实体 `PlatformSlot` + Repository）：`id`、`slotKey`（唯一，等于媒体的 `platformSlotId`）、`mediaMemberId`（归属媒体会员）、`name`、`size`、`enabled`、`updatedAt`。
- `news-media/application.yml` 加 `site.owner-member-id: 2`，`feed-media` 加 `3`（用来校验媒体主账号的归属）。

### 媒体主入口与鉴权

- 新闻/信息流消费者登录页新增「我是媒体主，前往广告位管理」入口（仿电商商家入口），进入独立的 **媒体主登录页**：调用平台 `POST /api/auth/login`，只接受 `role=SLOT_PROVIDER` 且 `memberId` 等于本站 owner-member-id 的账号。
- 媒体主 token 单独存 `news_provider_token` / `feed_provider_token`（不碰读者 `news_token` / `feed_token`）；刷新时调用平台 `GET /api/auth/me` 校验；退出只清对应 provider key。现有 `provider / 123456`（新闻）与 `provider_feed / 123456`（微光）直接使用，不新增账号、不加第四种角色。
- 媒体站新增 provider 管理界面：广告位列表（名称 / 尺寸 / platformSlotId / 启用状态）、新增、编辑、启停；无路由新增（状态切换或 `?provider=1`）。
- 媒体后端新增 provider 接口（要求 `X-Token`，经平台 `/api/auth/me` 校验 `SLOT_PROVIDER` 且 memberId 匹配本站）：
  - `GET /api/provider/slots`：本媒体全部广告位（含停用）。
  - `POST /api/provider/slots`：body `{name,size}`；校验 name 1–40、size 1–20；生成 `platformSlotId = news-slot-<uuid8>` / `feed-slot-<uuid8>`，默认 `enabled=true`。
  - `PUT /api/provider/slots/{id}`：body `{name,size,enabled}`；只能改本媒体 slot。
  - 不做删除（用停用代替，保留历史事件口径）。
- 公共 `GET /api/slots` 改为只返回 `enabled=true` 的本媒体广告位（字段只增不减）；前端广告组件继续取第一个启用广告位。没有启用广告位时正常不渲染广告、不报错。

### 平台登记与 serve 校验

- 媒体后端在广告位创建/更新后，用 `CrossSiteClient` 以签名调用平台新接口 `POST /api/media/slots/sync`（把该路径加入平台 `SignatureFilter.PROTECTED_PATHS`，继续走 HMAC + X-Api-Key）。body `{slotKey,name,size,enabled}`；`mediaMemberId` 从 X-Api-Key 对应的 Member 取，**不信任请求体里的归属**。
- 媒体启动时（seed/backfill 之后）把本媒体全部 slot 同步一次；平台不可达则记日志，等下次启动/更新重试，不阻断启动。
- 平台 `AdServeController.serve`：先按 slotKey 查 `PlatformSlot`；不存在或 `enabled=false` 返回 200 `{ad:null, uid, identifiedBy, reason:"slot_unavailable"}`（前端已有 `ad:null` 隐藏逻辑）；广告位归属的 mediaMemberId 与 X-Api-Key 所属媒体不一致 → 403。空 slotId 仍 400。`AdServeService` 的现有兴趣匹配算法不变。
- 平台新增 `GET /api/admin/slots`（admin 只读查看全部已登记广告位），管理端只用现有导航下加一张简单列表，不在本轮做广告位投放策略。

### 验收（4A）

1. `provider / 123456` 在新闻站媒体主入口登录，能看到广告位列表，新增「首页右栏 300x250」成功；`GET /news/api/slots` 出现新 slot（platformSlotId 自动生成）；平台 `platform_slot` 有对应的 `mediaMemberId=2` 记录。
2. 编辑名称/尺寸、停用后消费者页不再请求该 slot（无广告且无 500）；重新启用后恢复。
3. `provider_feed` 登录微光只能看到微光广告位；用新闻 provider token 调微光 provider 接口 403；用消费者 token 调 provider 接口 403/401；不带 HMAC 调 `/api/media/slots/sync` 401。
4. 传入不属于本媒体的 slotId 调平台 serve 返回 403；停用 slot 返回 `ad:null`；现有浏览→匹配→曝光/点击→结算主链不变。
5. 四站构建/相关后端 package/`docker compose config --quiet` 通过，浏览器 console error 0，390 不溢出。

## 3. 阶段 4B：投放控制、频控与广告位报表（P1）（已完成，2026-12-22，待用户验收；验证记录见 §9）

**目标**：广告主能真正「运营」投放；用户不会反复看到同一条；媒体主能看到每个广告位的效果。

### 广告生命周期与预算

- `Ad.status` 增加 `PAUSED`。新增广告主接口（均校验广告属于当前 ADVERTISER 的 memberId，非本人 403）：
  - `POST /api/advertiser/ads/{id}/pause`：仅 `APPROVED → PAUSED`。
  - `POST /api/advertiser/ads/{id}/resume`：仅 `PAUSED → APPROVED`。
  - `POST /api/advertiser/ads/{id}/topup`：body `{amount}`（1–1,000,000，两位小数内），只允许 APPROVED/PAUSED；把 `ad.budget` 加上金额并返回最新预算。
  - 已完成广告不能通过改标题/标签/出价绕过审核：**不支持编辑已提交广告内容**（需新建广告）。
- `AdServeService` 已用 `findByStatus("APPROVED")` 取候选，因此 PAUSED 自动不投放；`AdvertiserWorkbench` 广告列表新增操作列「暂停 / 恢复 / 加预算」；电商站同步到的状态显示补 `PAUSED=已暂停`，其余不变。
- 验收：暂停后 serve 不返回该广告，恢复后重新出现；预算为 0 的广告加预算后可重新被 serve。

### 用户频次控制

- 利用现有 `AdRequestLog(uid, adId, slotId, createdAt)`：`AdServeService` 在候选过滤阶段跳过「最近 N 分钟内同一 uid 已看到同一 ad >= K 次」的广告；默认 `N=30 分钟, K=3`，写成 `application.yml` 可调配置（如 `ad.serve.freq-window-minutes: 30`、`ad.serve.freq-max-per-user-ad: 3`）。
- 有匹配广告被频控过滤后继续在剩余候选中按原分数选；通用回退也只能从过滤后的候选中选，全部被过滤则返回 `ad:null`（前端隐藏，不报错）。
- 验收：同一 uid+slot 连续请求，前 3 次返回原最优广告，第 4 次改投次优/通用广告，不出现同一广告无限重复；换 uid 不受影响。

### 广告位效果报表

- 新增 `GET /api/report/slots`（ADMIN / SLOT_PROVIDER）：按 `(mediaMemberId, slotId)` 分组汇总 `impressions`、`clicks`、`ctr`（沿用 Impression/Click 的 `mediaMemberId` 归属；provider 只返回本媒体；admin 全部）；返回 `[{slotId, slotName, impressions, clicks, ctr}]`，slotName 从平台 `platform_slot` 查（查不到显示 slotId）。
- `ProviderWorkbench` 在「结算单明细」下新增「广告位表现」表格；数据来源为现有事件，不新建聚合表。
- 验收：新闻和微光 provider 的广告位行互不包含；同一广告跨媒体、跨 slot 的曝光/点击归属正确；admin 看到全部。

## 4. 阶段 4C：浏览补报、测试与交付收尾（P2）（已完成，2026-12-22，待用户验收；验证记录见 §10）

### 浏览行为失败补报（幂等）

- ecommerce：给 `BrowseEvent` 增加同步状态相关字段（如 `syncAttempts`、`lastSyncAttemptAt`）；新增 `@Scheduled`（每 60 秒）扫描 `synced=false` 事件重发，成功后 `synced=true`；不重复上报已成功事件。
- 幂等：给平台 `/api/events/browse` 请求体增加可选 `requestId`（电商用 `shop-browse-<eventId>`），平台新增处理记录表（或唯一键字段）去重，重复 requestId 返回 `duplicate:true` 且**不再累加兴趣权重**；保留空 requestId 的旧演示路径兼容。
- `record()` 首次同步失败只记录，不阻断本地浏览；重试时不保存/不使用用户 token，用已确认的 platformUid 走现有无 token 路径（平台仍按 uid 更新兴趣）。
- 验收：停止平台 → 电商浏览一条 → 本地 `synced=false`；启动平台后 ≤60 秒自动变 true、兴趣只加一次；重复重试不重复累加。

### 测试与发布

- 补自动化测试（复用现有 H2/test 依赖，不新增框架）：
  - ad-platform：slot 校验/跨媒体归属、暂停/恢复/加预算、频控、slot 报表、browse 幂等；
  - 媒体（feed/news）：点赞/转发/评论幂等与评论计数一致、新闻阅读 views 递增；
  - ecommerce：商品写接口 401/403/400 与 CRUD。
- 发布收尾：补「3→4 升级迁移」文档/脚本（新字段、新表、slot 同步、旧数据不回填归属的约定），`docker compose config --quiet`，四站 build；线上部署仍由用户执行并回贴结果。
- 不做：全量 Docker 生产构建验证（网络受限，仍用 jar 注入）、线上自动部署。

## 5. 跨阶段约束（继续遵守）

- 四站四库独立；跨站只走 HTTP；平台签名只对服务端路径生效（4A 新增 `/api/media/slots/sync` 走签名）；浏览器 `identity/*`、`auth/login` 不要求签名。
- 接口只增不减（无 `page` 仍返回旧 List 形状）；新列用 `ddl-auto:update`，seed/backfill 只填 `null` 值，不覆盖真实数据。
- 固定演示账号/密码不变；不新增角色；不改 `base:'./'`、`platformApiBase()`、token 决定 uid、各站 localStorage key 约定；共享前端改动必须跑 `node scripts/sync-frontend-shared.mjs`。
- 不改现有计费/幂等/签名/媒体归属逻辑；不 `docker compose down -v`，不清库，不重复执行本地时间 +8h/归属回填/评论数对齐。
- 每段完成：构建/真实 HTTP/浏览器验证 → 更新 `PHASE3_PLAN.md`（新增第四阶段记录）与 `AGENT_HANDOFF.md` → `git commit` + `git push origin main` → 停下来请用户验收。**未获验收不进入下一段。**

## 6. 推荐执行顺序

先做 **4A 广告位管理**（最大缺口、独立可见、低风险）；验收通过后做 **4B 投放控制/频控/报表**；最后做 **4C 补报与测试收尾**。

## 7. 进度记录

| 阶段 | 状态 | 提交 | 验收 |
|---|---|---|---|
| 4A 广告位管理闭环 | 已完成（用户验收通过，2026-12-22） | `8adf44f` 起 + §8.6–§8.9 反馈提交（`15aec98`/`1e01438`/`63240bc`/`32393ce`） | §8 |
| 4B 投放控制/频控/广告位报表 | 已完成（用户验收通过，2026-12-22） | `b3ddf0b` + 标签下拉反馈 `cbc3f46` | §9 |
| 4C 浏览补报/测试收尾 | 已完成（用户验收通过，2026-12-22） | `8827c65` | §10 |

## 8. 4A 验证记录（2026-12-22，待用户验收）

> **2026-12-22 首轮验收反馈已修复（以 §8.6 为准）**：用户反馈 ① 全站商品图片消失；② 广告位编辑应在广告平台、不应在媒体网站。已重建并注入当前电商 jar 恢复图片；已移除媒体站媒体主入口/独立登录页，媒体主在广告平台登录并进入「广告位管理」。§8.1–8.3 保留首轮实现记录，其中「媒体站提供媒体主后台」的部分已被 §8.6 取代（媒体后端 provider API 保留，平台前端调用它）。**第二轮反馈（右栏广告位不显示）见 §8.7：广告位现在绑定真实展示位置并在新闻/信息流页面对应位置实际渲染。第三轮反馈（右栏下移/紧凑小卡/信息流空白处小广告位）见 §8.8。第四轮反馈（同页多版位重复同一广告/现实做法）见 §8.9。**

### 8.1 后端改动

- **平台**：新增 `entity/PlatformSlot.java`、`repository/PlatformSlotRepository.java`、`controller/MediaSlotController.java`（`POST /api/media/slots/sync`：只信任 X-Api-Key 解析出的 MEDIA 会员；按 `slotKey` upsert；跨媒体抢占 403）、`controller/AdminSlotController.java`（`GET /api/admin/slots`，仅 ADMIN）。`SignatureFilter.PROTECTED_PATHS` 增加 `/api/media/slots/sync`。`SeedData` 预置 `news-banner-1→media 2`、`feed-card-1→media 3` 两条已登记广告位。`AdServeController.serve` 校验调用媒体与广告位归属：广告位未知/停用返回 200 `{ad:null,reason:"slot_unavailable"}`，跨媒体 403；`ad:null` 改用 `LinkedHashMap`（`Map.of` 不允许 null）。`AdRequestLog` 仍记录请求。
- **新闻 / 信息流媒体**：`AdSlot` 新增 `enabled`（旧数据 null 视为启用）与 `updatedAt`；`SeedData` 为旧 slot 补空值；`SlotController` 公共 `GET /api/slots` 只返回启用广告位。新增 `config/ProviderAuth.java`（经平台 `GET /api/auth/me` 校验平台 token，要求 `SLOT_PROVIDER` 且 `memberId == site.owner-member-id`；401 无/失效/读者 token，403 其它媒体主或非媒体主角色）、`config/SlotPlatformSync.java`（启动 `ApplicationReadyEvent` 同步全部广告位，平台不可达记警告等待下次启动/更新重试）、`controller/ProviderSlotController.java`：
  - `GET /api/provider/slots`（X-Token）本媒体全部广告位含停用；
  - `POST /api/provider/slots` `{name,size}`（1–40 / 1–20 字），生成 `news-slot-<8hex>` / `feed-slot-<8hex>`，默认启用；
  - `PUT /api/provider/slots/{id}` `{name,size,enabled}`，仅本媒体；
  - 创建/更新后立即签名同步平台；不做删除（用停用保留历史）。
  - `application.yml` 增加 `site.owner-member-id`（news=2，feed=3）。

### 8.2 前端改动

- 新增共享 `shared/frontend/ProviderSlots.jsx`：`useProviderSession(storageKey, site)`（单独 `news_provider_token`/`feed_provider_token`；`/auth/me` 校验角色与 memberId；退出只清本站 provider key）、`ProviderLoginPage`（媒体主登录页）、`ProviderSlotsPanel`（广告位列表、新增/编辑 Modal、启用 Switch、修改尺寸/名称、中文反馈；平台不可用/401 提示返回登录）。
- `IdentityLoginPage` 新增 `providerEntry` prop，新闻/信息流消费者登录页显示「我是媒体主，前往广告位管理」（电商商家入口仍为独立 prop，互不影响）。
- `news-media/frontend/src/App.jsx` / `feed-media/frontend/src/App.jsx`：本地 `news_portal` / `feed_portal` 状态切换读者/媒体主；`portal==='provider'` 时渲染 `ProviderLoginPage` 或 `ProviderSlotsPanel`，读者登录页 `providerEntry={() => setPortal('provider')}`；媒体主登录页「我是读者，前往读者登录」切回读者（`news_portal='consumer'`/`feed_portal='consumer'`）。
- 平台：新增 `pages/SlotAdmin.jsx`，`App.jsx` 管理端导航新增「广告位」(/slots，图标 `AppstoreOutlined`)，`Guard` 仅 ADMIN 可访问；只读列出全部登记广告位（ID / 平台广告位 ID / 所属媒体 / 名称 / 尺寸 / 启用状态 / 最近同步）。
- `shared/frontend/site-styles.css` 新增 `body[data-site="news|feed"]` 作用域的 `.idp-merchant`、`.provider-slots*` 样式（含 640px 换行与 390 无横向溢出）。
- 共享同步：`node scripts/sync-frontend-shared.mjs` 输出 8 个文件已同步四站；桌面表格列宽收紧（`scroll={{x:720}}`、列宽 56/176/100/148/82），修复首版 1440 下「操作」列被裁切问题。

### 8.3 构建、部署与测试

- `ad-platform`、`news-media`、`feed-media` 前端 `npm run build` 通过；三个后端 `mvn -q -DskipTests package` 通过（电商未改，无需重建）。
- 本地首次部署遇到 Docker Desktop 引擎失响应（`docker cp`/`docker ps` 卡住，且 DB/电商/nginx 容器约 11 小时前已退出）；重启 Docker Desktop 进程并用 `docker compose up -d`（未 `down -v`）恢复 9 容器、四站 200。重新按「先注入/重启平台 → 等待 ready → 注入并重启 news/feed」完成部署；最终三站均加载 4A jar。
- 既有后端自动化测试：`mvn -f ad-platform/backend/pom.xml test` 退出码 0（原 17 例全部通过，未新增测试框架/依赖）。
- 真实 HTTP 验收（`node .tmp-verify/verify4a.mjs`，**28/28 PASS**）关键证据：
  - provider/feed provider 仅列出自己广告位；news provider token 调 feed provider API 403、feed provider token 调 news 403；消费者 token 401；无 token 401。
  - news provider 创建 `阶段4A-右栏广告位` → id=2、slotKey=`news-slot-f9d858a7`、enabled=true；空名称 400；平台 `/api/admin/slots` 立即出现 `{mediaMemberId:2, enabled:true}`；advertiser 调 admin 列表 403。
  - 无签名 `POST /platform/api/media/slots/sync` 401 `missing api key`；用 feedmedia-key/secret 合法签名同步 news 的 slotKey → 403（不能改写别的媒体广告位）。
  - 编辑为 `阶段4A-右栏广告位-已改名 / 300x600`，平台同步为同名同尺寸；公共 `/news/api/slots` 含新 slot；经 news 代理 serve 新 slot 200（adId=1, identifiedBy=token）。
  - 平台直连：用 feed key 签名请求 news slot → 403 `该广告位不属于当前媒体`；用 news key 签名请求同一 slot → 200 adId=1。
  - 停用：PUT enabled=false 后平台同步 false；公共 `/news/api/slots` 只剩 `news-banner-1`；经 news 代理 serve 该 slot → `{ad:null,reason:"slot_unavailable"}`；重新启用后公共列表恢复、seed `news-banner-1` 与 `feed-card-1` 原 serve 链路仍返回广告。
- 真实浏览器验收（无头 Chrome/CDP，临时 profile，两轮脚本，`console error=0`）：
  - 新闻：消费者登录页出现「我是媒体主，前往广告位管理」→ 媒体主登录页（h2 媒体主登录、演示账号 `provider / 123456`、`provider-switch`）→ 登录后广告位管理显示 2 条已有广告位；UI 新增 `阶段4A-UI右栏位`（slotKey=`news-slot-612af0fd`）→ 编辑为 `阶段4A-UI右栏位-已改 / 320x100` → Switch 停用后平台管理员页显示该条 `停用`。
  - 布局修复复验：provider 表格 `tableScrollWidth=798 == tableClientWidth=798`，编辑按钮 right=1103 < 卡片 right=1144（未裁切）；news/feed provider 390 下 `innerWidth=390, documentElement.scrollWidth=390, overflow=false`。
  - 微光：消费者登录页同样有媒体主入口；登录页提示 `provider_feed / 123456`；登录后只显示微光 `feed-card-1`（用户 `provider_feed`）；用微光 provider token 浏览器 fetch 新闻 provider API 返回 403。
  - 平台管理员：导航包含「广告位」，进入 `#/slots` 显示 4 条（#1 news-banner-1 启用、#3 news-slot-f9d858a7 启用、#4 news-slot-612af0fd 停用、#2 feed-card-1 启用）；390 无横向溢出。
  - 实机截图：`design-proposals/final/stage4a-news-provider-login.png`、`stage4a-news-provider-slots.png`、`stage4a-feed-provider-slots.png`、`stage4a-platform-admin-slots.png`。

### 8.4 本地测试残留（勿当 bug / 勿重置）

- news `slot`：id=1 `news-banner-1` seed 启用；id=2 `news-slot-f9d858a7` 名称「阶段4A-右栏广告位-已改名」尺寸 `300x600` 启用；id=3 `news-slot-612af0fd` 名称「阶段4A-UI右栏位-已改」尺寸 `320x100` 停用。
- feed `slot`：id=1 `feed-card-1` seed 启用。
- `platform_slot`：4 行（#1 news-banner-1、#2 feed-card-1、#3 news-slot-f9d858a7、#4 news-slot-612af0fd），归属分别 2/3/2/2，名字/尺寸均同步最新。
- 测试过程中 provider/feed provider/admin 登录轮换过 token；所有测试请求未新增曝光/点击/结算，只新增了 `ad_request_log` 若干 serve 请求记录。

### 8.5 4A 已知边界与回滚

- 广告位停用后消费者页面只选择第一个启用广告位（公共接口按 id 升序，当前默认仍是 `news-banner-1`/`feed-card-1`）；没有启用广告位时前端隐藏广告（`ad:null`）不报错。没有按 slot 差异化投放策略，属于 4B 范围。
- 不做广告位删除；停用保留历史事件归属与结算口径。
- 上线注意：4A 仅新增表/列/接口，不改旧接口形状；旧接口只增字段（`AdSlot` 增加 enabled/updatedAt，`serve` 可返回 `reason`）。回滚直接 `git revert <4A提交>`；本地/线上 DB 新表可保留不迁移。
- 注：上面「消费者页面只选择第一个启用广告位」是 4A 初版行为，已按第二轮反馈改为按 `placement` 版位渲染，见 §8.7。

### 8.6 首轮验收反馈修复（2026-12-22，待用户复验）

#### 8.6.1 反馈一：所有商品图片消失

- **根因（不是代码回退）**：本地 Docker Desktop 引擎失响应后，`docker compose up -d` 于 12:18 左右把容器**按镜像重新创建**（`docker inspect` Created 时间 `2026-12-22T04:18:33Z` = 北京时间 12:18）。nginx 配置是 bind mount 的当前版本，`/products/` 路由正常；但 `ad-system-ecommerce-1` 的 `/app/app.jar` 回到 2026-12-16 的旧镜像 jar（55.7MB，缺 `/products/real/*`），`/shop/products/real/gadget-01.jpg` 等全返回 404 JSON，商品列表接口仍 200，所以界面显示占位色块。
- **修复**：从当前源码重建 `ecommerce/frontend`（`npm run build`）+ `ecommerce/backend`（`mvn -q -DskipTests package`，62.7MB 当前 jar）→ `docker cp` 注入 `ad-system-ecommerce-1:/app/app.jar` → `docker restart ad-system-ecommerce-1`，等 `/shop/` 200。
- **验证**：`/shop/products/real/gadget-01.jpg`、`:8081/products/real/gadget-01.jpg`、`/products/real/gadget-01.jpg` 均 200 `image/jpeg` 47036 字节；无头浏览器未登录登录页 `/shop/` 3/3 张图片 `naturalWidth>0`（367/550/800）；以 `stage1_62n9o / Test123456` 登录后商品列表 **18/18 张图片加载成功、0 broken**；`GET /shop/api/products?page=0&size=200` 前 100 条共 48 个不同 `imageUrl` 全部 200 且 `content-type=image/*`（0 失败）；浏览器 console error 0。截图 `design-proposals/final/stage4a-shop-images-restored.png` 已替换为登录后的商品列表。当前电商容器已注入当前源码重建的 jar（`/app/app.jar` 启动时间/大小已更新，`/shop/` 200）。
- **后续提醒**：`docker compose up -d` 后必须确认 `ad-system-ecommerce-1:/app/app.jar` 是当前 jar（时间/大小与 `ecommerce/backend/target/ecommerce-0.0.1-SNAPSHOT.jar` 一致）；如被旧镜像替换，按上面重建注入。当前四个后端 jar 均已是重建后的最新版本。

#### 8.6.2 反馈二：广告位编辑应在广告平台

- **媒体网站移除媒体主入口/后台**：删除 `shared/frontend/ProviderSlots.jsx` 及四站 `src/shared/ProviderSlots.jsx` 副本；`shared/frontend/IdentityLogin.jsx` 移除 `providerEntry` prop 与「我是媒体主，前往广告位管理」按钮；`news-media/frontend/src/App.jsx` / `feed-media/frontend/src/App.jsx` 移除 `news_portal`/`feed_portal`、`useProviderSession`、`ProviderLoginPage`、`ProviderSlotsPanel` 相关代码；`shared/frontend/site-styles.css` 移除我们加的 `.idp-merchant`/`.provider-slots*`（news/feed 作用域）。新闻/信息流消费者登录页只有读者入口。
- **广告平台新增媒体主广告位管理页**：`ad-platform/frontend/src/pages/ProviderSlotAdmin.jsx`。
  - 平台 `App.jsx`：`SLOT_PROVIDER` 导航组新增「广告位管理」(`/slots`)，`HOME.SLOT_PROVIDER` 改为 `/slots`（登录后直接进广告位管理；结算中心仍在导航）；路由 `/slots` 按角色分流：`ADMIN → SlotAdmin`（只读），`SLOT_PROVIDER → ProviderSlotAdmin`（可编辑）。
  - 页面先调同源 `/auth/me` 取得 `memberId`（2=新闻头条 / 3=微光信息流；刷新后 localStorage 没有 memberId 也能解析），再以平台 token `X-Token` 调对应媒体后端的 `/api/provider/slots`。API base 兼容三种模式：直连端口（8082 → 8083/8084）、路径（`/news/api`、`/feed/api`）、子域（`news.<domain>` / `feed.<domain>`）。
  - 媒体后端 `ProviderSlotController`/`ProviderAuth`/`SlotPlatformSync` 未改：仍要求 SLOT_PROVIDER 且 `memberId == site.owner-member-id`，创建/编辑后同步 `platform_slot`；广告位数据仍存在各自媒体库（四站四库不破）。跨域请求依赖控制器 `@CrossOrigin(origins="*")`，浏览器实测 CORS 通过。
  - 管理员 `#/slots` 仍是只读 `SlotAdmin`（无 Switch、无新增/编辑按钮）。
- **验证（无头 Chrome，两轮脚本；console error 0）**：
  - 新闻/信息流消费者登录页均无 `idp-provider-entry`、无「我是媒体主」文案。
  - 路径模式 `http://localhost/platform/#/login` 用 `provider` 登录 → `#/slots` 显示标题「广告位管理」、3 条新闻广告位、导航 `["广告位管理","结算中心"]`；Switch 将 `阶段4A-右栏广告位-已改名` 停用（aria-checked false，updatedAt 13:01）再启用；编辑为 `阶段4A-右栏广告位-平台验证 / 300x250` 成功并回读，随后通过 UI 改回 `阶段4A-右栏广告位-已改名 / 300x600`（最终与测试残留一致）；390px 无横向溢出（inner=scroll=390）。
  - 直接端口 `http://localhost:8082/#/login` 用 `provider` 登录 → 3 条新闻 slot、无加载错误；用 `provider_feed` 登录 → 仅 1 条 `feed-card-1`，描述含「管理微光信息流的广告位」；390px 无溢出；跨域无 console error。
  - 管理员 `admin` 登录 `#/slots` → 4 条、标题区域仍为「媒体站登记到平台的广告位及其归属…」、无 `.ant-switch`，导航为管理员 7 项。
  - 数据还原核对：platform `GET /api/admin/slots` 仍 4 行，`news-slot-f9d858a7` `阶段4A-右栏广告位-已改名 / 300x600 / enabled=true`，`news-slot-612af0fd` `阶段4A-UI右栏位-已改 / 320x100 / enabled=false`。仅 news slot#2 的 updatedAt 更新为 13:01（UI 开关/编辑造成）；未新增曝光/点击/结算。
- **截图（旧媒体站入口截图已移除）**：`design-proposals/final/stage4a-platform-provider-slots.png`（平台新闻媒体主广告位页）、`stage4a-platform-provider-feed-slots.png`（平台微光媒体主广告位页）、`stage4a-platform-admin-slots.png`（管理员只读）、`stage4a-shop-images-restored.png`（电商图片恢复）。
- **构建/部署**：该反馈同时修改 platform/news/feed 前端；四站前端均 `npm run build`（含 ecommerce），四站后端均 `mvn -q -DskipTests package`，四 jar 重新 `docker cp` + restart（platform/ecommerce 先 ready，news/feed 后）。此前 4A 的 28 项 HTTP 与 17 例测试不受这次纯前端/重建改动影响（后端 Java 无改动）；浏览器回归已在上面列出。

### 8.7 第二轮验收反馈：广告位必须绑定真实展示位置（2026-12-22，待用户复验）

**用户反馈**：“这个新增广告位的话，实际上是你想让它在哪就在哪吗，那个右栏广告位新闻平台也看不到”。

**问题确认**：4A 初版只有 `name/size/enabled`，新增的广告位只是登记数据；新闻前端只取第一个启用广告位渲染在顶部，所以名为“右栏”的广告位即使启用也不会出现在新闻右栏——名称不是真实位置，这是实现缺口。已修复：广告位必须选择媒体页面真实存在的版位，页面按版位实际渲染。

**改动**：
- 数据：`AdSlot` 与 `PlatformSlot` 均新增 `placement`。新闻可选 `home-top`（首页顶部横幅）/ `home-right`（首页右栏）；信息流可选 `feed-inline`（首条动态后原生卡片）。seed 自动补（news-banner-1→home-top，feed-card-1→feed-inline），平台 seed 同步补；已有本地测试 slot id2/id3 通过新闻 provider API 补为 `home-right`。
- 媒体后端（news/feed）：`ProviderSlotController` POST/PUT 校验 placement（非法 400；创建缺省兼容旧客户端，默认 home-top/feed-inline；PUT 省略则保留原值）；`SlotPlatformSync` 同步带 placement；`SlotController` 公共列表只返回启用的 slot，字段新增 placement。`AdRequestLog` 等计费/上报逻辑不改。
- 平台后端：`PlatformSlot` 新增 placement；`MediaSlotController /api/media/slots/sync` 接收 placement（old media 不发则保留原值）；`AdminSlotController` 列表返回 placement。
- 平台前端 `ProviderSlotAdmin`：列表新增「展示位置」列；新增/编辑 Modal 增加必选「展示位置」Select（新闻 2 项/信息流 1 项），提交和开关切换都带上 placement；名称/尺寸输入加 `autoComplete="off"`。管理员 `SlotAdmin` 列表新增只读「展示位置」列。无自由坐标、无任意位置选项。
- 新闻前端：App 统一读 `/api/slots`，`AdBanner` 接收具体 slot；所有启用且 `home-top` 的 slot 渲染在顶部横幅区，所有 `home-right` 渲染在右侧栏（新 `.news-ad-rail` 竖向卡片样式，300px 宽、上图下文）；不再由组件“取第一个”。保留无 placement 旧数据的 first-enabled 顶部兜底。
- 信息流前端：App 统一读 `/api/slots`，`AdCard` 接收具体 slot；启用且 `feed-inline` 的 slot 全部渲染在首条动态后；保留旧数据 first-enabled 兜底。

**验证**：
- API：`POST /news/api/provider/slots` 带 `placement:"nowhere"` → 400（提示可选 home-top/home-right）；PUT `/news/api/provider/slots/2`、`/3` 设 `home-right` → 200 且平台同步；公共 `/news/api/slots` 返回 id1 `home-top` + id2 `home-right`（id3 停用不返回）；`/feed/api/slots` 返回 id1 `feed-inline`；管理员 `/api/admin/slots` 5 行均带 placement。
- 浏览器（CDP，console error 0）：新闻读者登录 `stage1_62n9o` → 页面 `.news-ad` 顶部横幅 1 张 + `.news-ad-rail` 右侧栏 1 张（侧栏内，300×322，位于 x=1024,y=502，图片自然宽度>0）。平台 `provider` 的表格表头含「展示位置」，id2/id3 行均显示「首页右栏」；新增 Modal 默认「首页顶部横幅」，可展开选择「首页右栏（新闻页右侧栏）」；UI 新建 `阶段4A-右栏新增验证 / 300x250` → 平台生成 #4 `news-slot-eebeaff7`、展示位置「首页右栏」。
- 新建后新闻页：右侧栏 `.news-ad-rail` 变为 2 张（y=502 与 841，都是 300×322，图片正常）；平台 Switch 停用新 slot 后新闻右栏回到 1 张；信息流登录后 `.feed-ad` 仍 1 张；390px `innerWidth=390 / scrollWidth=390` 无溢出。管理员 `/slots` 表头含「展示位置」，5 行，无 Switch（只读）；`provider_feed` 平台页仅 `feed-card-1`，展示位置「信息流原生卡片」。
- `mvn -f ad-platform/backend/pom.xml test` 退出码 0（17 例通过）。四站前端/后端重新 build、四 jar 重新注入重启。平台/news/feed/电商四站 200。

**本地测试残留（更新，勿清库）**：news `slot` id=4 `news-slot-eebeaff7`「阶段4A-右栏新增验证」300x250、`placement=home-right`、**停用**；`platform_slot` 现 5 行（#5 对应）。news id2/id3 已补 `home-right`（id2 启用，页面当前右栏展示 1 张；id3 停用）；news id1 `home-top`，feed id1 `feed-inline`。当前显示：新闻顶部 1 张 + 右栏 1 张，信息流首条动态后 1 张。

**截图（更新）**：`design-proposals/final/stage4a-news-right-rail.png`（右栏广告实拍）、`stage4a-news-two-right-rail-ads.png`（新增后 2 张右栏广告）、`stage4a-platform-placement-modal.png`（版位选择弹窗）、`stage4a-platform-provider-slots.png`（带展示位置列的媒体主后台）、`stage4a-platform-provider-feed-slots.png`（微光版位页）、`stage4a-platform-admin-slots.png`（管理员只读带展示位置列）。

**备注**：截图/文档 §8.1–8.3 的初版「前端取第一个启用广告位」描述已被本节取代；`§8.5` 对应边界说明同样过时。4B 的 `slot 差异化匹配` 仍未开始（当前同一版位多个 slot 会按 id 顺序分别请求广告，但投放匹配仍是旧兴趣算法）。

### 8.8 第三轮验收反馈：降低广告密度、样式多样化、信息流空白处小广告位（2026-12-22，待用户复验）

**用户反馈**：“右侧栏可以往下点，感觉这样广告太密集了，广告不用都是一张图片，多样化点。信息流页面的一些空白页面可以增加一个小小的广告位”。

**改动**：
- **新闻右栏**：右栏广告从侧栏顶部移到「今日热榜」之后（顺序为 今日热榜 → 右栏广告 → 编辑推荐 → 关于本刊）；同一 slot 的样式由竖向大图改为**紧凑横向小卡**：300×166，左侧文字（15px 标题/匹配理由/CTA），右侧 76×76 小缩略图，隐藏 sponsor 小字；顶部横幅仍保持大横图 banner。两个版位视觉明显不同，信息密度下降。
- **信息流新真实版位 `feed-spot`（发现页故事栏右侧小广告位）**：
  - feed `SeedData` 幂等新增种子 `feed-spot-1`（名称「发现页故事栏小广告」，尺寸 `320x120`，`placement=feed-spot`，启用）；平台 `SeedData` 同步登记该 seed（mediaMemberId=3）。已有库也补（不重置）→ feed 现在 2 个 slot：id1 `feed-inline`、id2 `feed-spot`。
  - `feed ProviderSlotController` 允许 `feed-spot`；`ProviderSlotAdmin` 的 feed 展示位置 Select 增加「发现页故事栏右侧小广告位」，列表/管理员标签包含该版位。
  - 信息流 App 把故事栏与 `.feed-spot` 放进 `.feed-stories-row`；`AdCard variant="spot"` 渲染小型横向卡：`推广 · 小卡`、14px 标题、短匹配理由、64×64 缩略图、小 CTA（区别于首条动态后的高图 `feed-ad` 大卡）。`inlineSlots` 与 `spotSlots` 分开渲染；无 slot 时不占位。
  - 新增 CSS：新闻 `.news-ad-rail` 紧凑卡、信息流 `.feed-stories-row/.feed-spot/.feed-ad-spot`、响应式（≤900px 故事栏与 spot 纵向排列、spot 占满宽）。
  - 修复移动端 390 溢出：`.feed-stories` 原有 `margin-left/right:-8px` 在 flex 行内把宽度撑到 398px；在 `.feed-stories-row .feed-stories` 重置为 0，390 下恢复 `inner=scroll=390`。
- **无新增数据列/接口**：`feed-spot` 复用新增的 `placement` 列；`AdCard` 的 spot 变体与 `feed-inline` 都调用既有 `/api/ads/serve`、曝光/点击上报，计费口径不变。

**验证（CDP，无头 Chrome 1440/390，console error 0）**：
- 新闻：侧栏顺序 `["今日热榜","news-ad news-ad-rail","编辑推荐","关于本刊"]`；rail top=858 > 热榜 bottom=842；rail 300×166；缩略图 76×76 且 naturalWidth=900；顶部横幅 1 张；390 `innerWidth=390, scrollWidth=390, overflow=false`。
- 信息流：`.feed-stories-row` 存在；storiesRight=946，spotLeft=964（在故事圈右侧空白处并排）；spot 300×134；inlineAds=1（`.feed-ad:not(.feed-ad-spot)`），spotAds=1；缩略图 64×64 naturalWidth=900；spot 文案「推广 · 小卡 | 精选商城 | 旗舰手机 Pro 限时特惠 | 兴趣标签: 手机 | 立即选购 →」；390 `innerWidth=390, scrollWidth=390, overflow=false`，spotW=374。
- 平台 `provider_feed`：2 条 slot 行 `feed-card-1`（信息流原生卡片）/ `feed-spot-1`（发现页小广告位）；新增 Modal 展示位置选项 `["信息流原生卡片（首条动态后）","发现页故事栏右侧小广告位"]`。
- 四站前端/后端重新 build（`npm run build` ×4、`mvn -q -DskipTests package` ×4）、四 jar 注入重启（platform/ecommerce 先 ready，再 news/feed），四站 200。`mvn -q -f ad-platform/backend/pom.xml test` 退出码 0（17 例通过）。

**最新测试数据残留（本地，勿清库）**：feed `slot` 现有 id1 `feed-card-1`（feed-inline，启用）+ id2 `feed-spot-1`（发现页故事栏小广告，320x120，feed-spot，启用）；`platform_slot` 现 6 行（新增 #6 feed-spot-1，mediaMemberId=3）。新闻不变（id1 home-top、id2 home-right 启用、id3/id4 home-right 停用）。未新增曝光/点击/结算。

**截图（更新）**：`design-proposals/final/stage4a-news-right-rail.png`（已替换为下移后的紧凑小卡）、`stage4a-feed-small-spot.png`（信息流故事栏右侧小广告）、`stage4a-platform-feed-spot-option.png`（feed 展示位置选项）；`stage4a-news-two-right-rail-ads.png` 是第二轮历史样式（旧大图卡，仅历史证据）。旧 `stage4a-news-right-rail` 版式已被本节取代。

### 8.9 第四轮反馈：同页两个版位不要重复同一广告（2026-12-22，待复验）

**用户反馈**：“两个位置的广告现在图片一样感觉不是很好，你觉得是改成两张不一样的图片还是第二个广告位展示兴趣标签第二的广告，现实中是怎么做的”。

**结论**：不按“兴趣第 2 名硬绑第 2 个版位”。现实中每个版位独立请求/竞价，通常按相关性 × 出价/eCPM、预算 pacing、频控和版位素材兼容来选广告；同一页面通常做**同页去重/频控**，同一 campaign/素材尽量不在同页多处重复，不同尺寸版位还需不同比例素材。演示里最贴切且改动小的做法：第一个版位取当前最高分广告，后续版位请求携带已展示 `adId`（`excludeAdIds`），平台排除这些广告后选下一候选 → 两张图片不同且仍与兴趣相关；不改变出价与计费。若选“兴趣第二”会受兴趣权重并列/多标签广告影响（例如数码/办公/拍照同权重），不是稳定的广告分配逻辑。

**实现**：
- 平台 `AdServeService` 新增 `serve(uid, slotId, excludeAdIds)` 重载（原二参保留、委托空集）；候选按 id 稳定排序，跳过 excluded；候选不足返回 null（不再为了填充重复同一广告）；兜底也跳过 excluded。过滤脏数据：`user_interest.tag` 含 `?` 不参与权重；广告 title/targetTags 含 `?`、title/creative 空则不进入候选。U009 的 `????` 脏兴趣和 ad9 乱码测试广告因此不再影响匹配（**不删库**）。
- 平台 `AdServeController.serve` 新增可选查询参数 `excludeAdIds`（逗号分隔 Long，非法项忽略），调 3 参 serve；旧调用不传行为不变。媒体 news/feed `AdProxyController` 新增同名参数并透传；**不能预先 `URLEncoder.encode`**（逗号编成 `%2C` 被 RestTemplate 再次编码，导致媒体→平台签名 401 `invalid signature`，媒体只返回 `degraded`），改为只保留 `[0-9,]` 后原样拼 query。修复后 `excludeAdIds=1,2` 正常 200 并返回 ad3。
- news/feed 前端 App 模块级维护同页请求队列：`serveSlotAd(params)` 串行请求，把 `pageUsedAdIds.join(',')` 作为 `excludeAdIds` 传给下一次，并把返回的 `adId` 收集；`AdBanner`/`AdCard` 的 serve 都改用它。视图切换重置队列（news: `uid|token`；feed: `uid|token|q|tag|page|size`），避免跨页面污染或无限耗用候选。同页 `home-top→home-right`、`feed-spot→feed-inline` 串行，spot 拿第一个广告、inline 拿下一个；feed 登录后内容二次加载会因临时挂载多耗一个候选（inline 得 ad3，刷新后得 ad2），两者都是不同且健康广告。

**验证**：
- API（U009 token）：`news-banner-1` → ad1「旗舰手机 Pro 限时特惠」；`news-slot-f9d858a7&excludeAdIds=1` → ad2「轻薄笔记本 开学季」；`excludeAdIds=1,2` → ad3（不再 `degraded`）；`feed-spot-1` → ad1；`feed-card-1&excludeAdIds=1` → ad2；`excludeAdIds=1,2` → ad3。
- 无头 Chrome 1440：新闻顶部「旗舰手机 Pro 限时特惠 / gadget-01」，右栏「轻薄笔记本 开学季 / gadget-02」，标题与图片都不同且图片 `naturalWidth>0`；信息流 spot「旗舰手机 / gadget-01」，inline「无线耳机 音质之选 / gadget-03」，不同且图片正常；两站 390 `inner=scroll=390`；console error 0。截图 `design-proposals/final/stage4a-news-distinct-ads.png`、`stage4a-feed-distinct-ads.png`。
- `mvn -q -f ad-platform/backend/pom.xml test` exit 0（17 例）；平台/news/feed 后端 rebuild/deploy（电商未动），四站 200。此前 feed/spot 版位、右栏紧凑卡、平台列表等均保留。

**现实差异与后续**：当前仍是演示级匹配（兴趣加权得分，无真实出价竞价/eCPM，无 per-slot 素材比例适配；`Ad` 只有一个 `creativeUrl`）。本轮只做同页去重 + 脏数据过滤，让两个位置显示不同健康广告；“出价/eCPM、频控、版位素材变体”等仍是 4B/后续方向。用户如果希望同一个 campaign 在不同版位展示不同比例素材，需要新增 creative 变体字段/表并对接上传/审核；本轮未做。

## 9. 4B 验证记录（2026-12-22，待用户验收）

### 9.1 投放生命周期与预算

- 平台 `AdvertiserController` 新增三个广告主接口（均 `ADVERTISER` 角色 + 广告 `memberId` 归属校验；非本人 403，不存在 404）：
  - `POST /api/advertiser/ads/{id}/pause`：仅 `APPROVED → PAUSED`，否则 409。`AdServeService` 继续只取 `findByStatus("APPROVED")`，所以暂停广告自动不参与分发（同页去重/频控的候选里也消失）。
  - `POST /api/advertiser/ads/{id}/resume`：仅 `PAUSED → APPROVED`，否则 409；不能把 PENDING/REJECTED 改回 APPROVED。
  - `POST /api/advertiser/ads/{id}/topup`：body `{amount}`，1–1,000,000 元、最多两位小数；仅 `APPROVED`/`PAUSED`；非法金额 400、状态不符 409；`ad.budget` 加金额并返回最新 Ad（前端读 `budget`）。不加新表/列；不提供改标题/素材/标签/出价接口，已提交内容不可编辑（需新建投放）。
- 平台 `AdStatus` 增加 `PAUSED=已暂停`；`AdvertiserWorkbench` 广告列表新增操作列（已通过：暂停/加预算；已暂停：恢复/加预算；其余 `—`），加预算弹窗默认 100 元、校验 1–1,000,000、两位小数，成功后刷新列表。电商站 `App.jsx` 状态标签补「已暂停」且筛选加 PAUSED；电商本地 `Ad` 仍由原有 `syncFromPlatform()` 同步平台状态。

### 9.2 用户频次控制

- `ad-platform/backend/.../application.yml` 新增 `ad.serve.freq-window-minutes: 30`、`ad.serve.freq-max-per-user-ad: 3`（可用环境变量 `AD_SERVE_FREQ_*` 覆盖）；`AdServeService` 用 `@Value` 读取。
- `AdRequestLogRepository` 新增 `findByUidAndCreatedAtAfter`；`AdServeService.serve` 每次请求先按 `uid` + 窗口时间取 `AdRequestLog`，聚合 `adId → 次数`。主候选循环和通用兜底都跳过“窗口内已展示次数 ≥ K”的广告（同时仍跳过 `excludeAdIds`）；全部被过滤返回 `null`，不会重复同一广告。每次实际返回广告后仍保存一条 `AdRequestLog`（沿用原逻辑）。频控是跨 slot 按 `uid+adId` 计数（同一 uid 在任何版位看到同一广告都计入），比“同 slot”更严格，也符合“同一 uid 已看到同一 ad”。
- 不新增表；`ad_request_log` 的既有数据在重启后也计入窗口（验收注意：先前的测试请求会让 U001/U009 在 30 分钟内提前达到阈值）。

### 9.3 广告位效果报表

- 新增 `SlotReportController`：`GET /api/report/slots`，需要 `ADMIN` 或 `SLOT_PROVIDER`（其它 403）。按 `(mediaMemberId, slotId)` 汇总 `Impression` / `Click` 的 `count`，`clicks/impressions` 为百分比、四舍五入两位小数（`0` 曝光时 ctr 0）；provider 只统计 `mediaMemberId = 当前会员`，admin 全部。`slotName` 从 `platform_slot.slotKey` 查，缺失回退 `slotId`。**只统计 `mediaMemberId != null` 的事件**（旧的无归属测试事件不计入；避免 admin 的 `slotId` 重复行）；未建聚合表。
- `ProviderWorkbench` 在「结算单明细」下新增「广告位表现」Panel/表格（广告位 ID、名称、曝光、点击、CTR），`GET /api/report/slots`；刷新按钮同时刷新两张表；有加载/错误/空态。`admin` 打开同一页面时看到全部媒体行；`provider` 只本媒体。

### 9.4 验证、截图与残留

- **构建/部署**：平台、电商前端 `npm run build`；平台、电商后端 `mvn -DskipTests package`；`docker cp` jar 到 `ad-system-ad-platform-1` / `ad-system-ecommerce-1` 并重启（news/feed 本轮未改，未动容器）；四站 200。`mvn -q -f ad-platform/backend/pom.xml test` 通过（17 例）。
- **真实 HTTP**（`.tmp-verify/verify4b.mjs`，38 项全 PASS）：新 uid 连续请求 `news-banner-1` 返回 `[1,1,1,2]`（前 3 次旗舰手机，第 4 次换下一候选），换新 uid 仍为 ad1；暂停广告 ad1 后新 uid 得 ad2，恢复后得 ad1；非 owner 角色（provider_feed/admin）操作 403；PENDING 广告 pause/topup 409；新建自有的零预算广告（approve 后）成立、加预算非法值（0/1.234/1000001/缺省/非数字）均 400，+3.5 后 budget=3.5 且对匹配 uid 可被 serve（之前 budget0 不可被 serve）；PAUSED 状态仍可 topup +1.5 到 5.0，恢复后 APPROVED。ad1/7 测试后均已恢复 APPROVED。
- **浏览器**（无头 Chrome，console error 0，截图 `design-proposals/final/stage4b-*.png`）：
  - 新闻 `provider` 登录 → `#/settlements`：「广告位表现」3 行（`news-banner-1` 1,156/17/1.47%、`news-slot-eebeaff7` 1/0/0%、`news-slot-f9d858a7` 20/0/0%），不含 `feed-card-1`；`admin` 同页 5 行（再加 `feed-card-1` 185/15/8.11%、`feed-spot-1` 11/0/0%）；浏览器数值与 SQL 汇总一致。对应截图 `stage4b-provider-slot-report.png`、`stage4b-admin-slot-report.png`。
  - 平台 `merchant` 登录 → 「投放工作台」对 ad1 实际点击：暂停 → 行显示「已暂停」→ 恢复 →「已通过」→ 加预算（输入 1）→ 预算 `¥966.00 → ¥967.00`；截图 `stage4b-advertiser-paused.png`、`stage4b-advertiser-topup.png`。
  - 平台暂停 ad7 后，电商站用 `merchant` 登录 → 商家后台广告投放「我的广告」：`Docker Test Ad` 状态显示「已暂停」（电商本地 ad1/platformAdId7 同步为 PAUSED）；恢复平台 ad7 后刷新电商列表，本地状态回到 APPROVED；截图 `stage4b-ecommerce-paused-status.png`。
- **本地残留（勿当 bug/勿清库）**：新增测试广告 id15「阶段4B-零预算投放验证」（memberId 1，APPROVED，测试后 budget 5.00，targetTags=`zzz-4b-topup`，用于零预算→topup→频控验证）；ad1 因浏览器 UI 加预算测试 budget 966 → 967；平台/电商 ad7 均已恢复 APPROVED；测试 ad11–14 仍为原先 `memberId` 为空的历史测试数据（未被改动，merchant 对其操作 403 属归属校验正确）。新建测试消费者账号若干（`4bfreq_*`/`4bpause_*`/`4bresume_*`/`4btopup_*`，约 U013–U022；U022 有 `zzz-4b-topup` 兴趣权重 50）；`ad_request_log` 新增频控测试请求记录；未新增 Impression/Click 事件。报告汇总数因此与 4A 结束时相同（admin 5 个有归属 slot 行）。

### 9.5 4B 验收反馈：创建广告的定向标签改为真实兴趣标签多选下拉（2026-12-22，待用户验收）

用户问“创建广告的标签和真实数据绑定吗”并确认后要求“这种标签写成下拉框选择吧”。此前创建表单的 `targetTags` 是普通必填 `<Input placeholder="手机,数码,拍照">`（占位符不是真实选项，也与兴趣库无下拉绑定）；现改为从真实 `user_interest` 聚合的多选下拉。

- **平台只读标签选项接口**：新增 `AdvertiserTagsController` → `GET /api/advertiser/tags`，仅 `ADVERTISER`/`ADMIN`（无 token 或 `SLOT_PROVIDER` 403）。聚合 `user_interest` 为 `[{tag,userCount}]`，按 `userCount` 降序、权重和降序、tag 升序；过滤空白、长度>20、含 `?` 的脏标签、`weight<=0` 以及本地历史测试前缀 `stage2-`/`zzz-`（不删库、不改兴趣/匹配逻辑、不暴露用户）。当前返回 18 个真实可用标签（数码 6、手机 5、拍照 5、文学 3……手表 1）。
- **电商代理**：电商后端 `AdService.tagOptions()` 用既有缓存的投放商 token 调平台 `/api/advertiser/tags`；`AdvertiserController` 新增 `GET /api/ads/tags`，前端通过 `api/ads/tags` 获取同一列表（平台不可用时返回空列表）。
- **前端**：平台 `AdvertiserWorkbench` 与电商 `App.jsx` 的创建广告弹窗，把 `targetTags` 从手输 `Input` 改为 `Select mode="multiple" showSearch`（选项 label 带“N 位用户”）；必填规则改为至少选 1 项；无自由输入、可搜索、可清除、多选不重复；loading/空选项/失败提示（平台有“重试加载”）。创建提交前把 `values.targetTags` 数组 `join(',')` 回旧逗号字符串，payload/DB/serve 的 `targetTags` 契约不变，旧广告完全兼容。提示文案写明“选项来自真实用户兴趣标签库，共 N 个可用标签”。
- **验证**：平台/电商前端 `npm run build`、平台/电商后端 `mvn -DskipTests package` → 注入 jar 并重启（四站 200）。`GET /api/advertiser/tags` 与电商 `/api/ads/tags`：24/24 项断言通过（18 个、唯一、降序、真实 `userCount` 与 SQL 一致、包含手机/数码/拍照/文学等、排除 `????`/`zzz-*`/`stage2-*`、admin/merchant 200、provider/无 token 403、电商同列表）；`mvn -q -f ad-platform/backend/pom.xml test` 17 例通过。
- **浏览器**：平台 `merchant` 创建弹窗打开下拉，可见 `数码（6 位用户）`/`手机（5 位用户）`/`拍照（5 位用户）`…，多选手机+数码提交 → SQL `target_tags='手机,数码'`、PENDING；电商商家后台同样下拉多选提交 → `target_tags='手机,数码'`、PENDING，电商本地 `platform_ad_id=17` 映射 PENDING；两端都无自由文本输入，电商 console error 0。截图 `design-proposals/final/stage4b-tag-select-platform.png`、`stage4b-tag-selected-platform.png`、`stage4b-tag-select-ecommerce.png`、`stage4b-tag-selected-ecommerce.png`。
- **本地残留（勿清库）**：验收创建了两条测试广告 `id16`「阶段4B验收反馈-标签下拉平台验证」（平台创建，PENDING→REJECTED）与 `id17`「阶段4B验收反馈-标签下拉电商验证」（电商创建，PENDING→REJECTED；电商本地对应 ad 状态同步 REJECTED），均以 `reason=4B验收反馈-标签下拉验收测试广告` 拒绝，不再被投放；无其他新增/修改数据、无新表/列/迁移。平台/电商最新 jar 均包含本次标签下拉修复。

## 10. 4C 验证记录（2026-12-22，用户验收通过）

用户验收通过 4B 并说“好的，完成下一阶段任务”后，按 §4 完成 4C；用户于 2026-12-22 验收通过 4C，第四阶段全部完成，无后续子阶段。

### 10.1 浏览失败补报与平台幂等

- **电商事件字段**：`BrowseEvent` 新增 `syncAttempts`（Integer，代码按 0/null 处理）与 `lastSyncAttemptAt`（LocalDateTime）；`browse_event` 新列 `sync_attempts`、`last_sync_attempt_at` 可空，旧行保持 NULL、不回填。`BrowseReportRequest` 新增 `requestId`。
- **首次上报**：`BrowseService.record()` 仍先落本地 `BrowseEvent`（本地浏览不失败），统一 `sendReport` 上报；payload 带 `requestId=shop-browse-<eventId>` 和事件 `createdAt` 的 epoch；每次尝试（首次也计）`syncAttempts++`、写 `lastSyncAttemptAt`；2xx 才置 `synced=true`。失败只 WARN，不抛给 `/api/browse`，响应仍 200 返回 `synced=false`。
- **自动补报**：`EcommerceApplication` 加 `@EnableScheduling`；新增 `BrowseSyncScheduler`，`@Scheduled(fixedDelayString="${browse.sync.retry-ms:60000}")` 默认每 60 秒调用 `BrowseService.retryUnsynced()`。只查 `findBySyncedFalseOrderByIdAsc()`（不扫已成功事件）；重发用事件里已保存的 `platformUid`、**不带用户 token**（无 token query）、同一固定 `requestId`、同一 `eventId` 推导 payload；成功置 `synced=true`，之后不会被扫到；`syncAttempts/lastSyncAttemptAt` 每次尝试更新（含失败）。
- **平台幂等**：`BrowseEventRequest` 增加可选 `requestId`；新增 `BrowseRequestLog` 实体/表 `browse_request_log`（`request_id varchar(128) NOT NULL` 唯一约束 `uk_browse_request_id`、`platform_uid`、`created_at`）和 repository/service `BrowseIngestService`。`requestId` 非空时用 `TransactionTemplate`：先 `saveAndFlush` 唯一占位记录，再同一事务 `interestService.addTags`；重复 requestId 直接返回重复标记，**不调用 addTags**。并发唯一约束冲突事务整体回滚，捕获后若记录已存在返回重复；空 requestId 走旧 `interestService.addTags` 原路径（每次累加）。
- `EventController.browse` 仍按 token 有效→`identityService.resolveUid`→401；空 token→`platformUid` manual；响应保留原 `ok/uid/tags/identifiedBy`，重复时额外 `duplicate:true`。不保存/不新增使用用户 token 的补报路径。

### 10.2 自动化测试与构建

- **平台（24 例，原 17 + 7）**：新增 `AdServeFrequencyTest`（1：同一 uid 前 3 次原最优、第 4 次下一候选；另一 uid 不受影响；日志计数 4/3/1）；`AdvertiserLifecycleTest`（2：暂停→不投/恢复→回归、归属与状态校验、非法金额 400、PAUSED 加预算、PENDING 409、越权 403）；`BrowseIdempotencyTest`（2：同 requestId 首次权重 +1、重复 `duplicate:true` 不再加、不同 requestId 再加；空 requestId 两次仍累加）；扩展 `SignatureAndIdentityTest`（跨媒体 slot 403 / 未登记 slot 200 `slot_unavailable`）与 `ReportOwnershipTest`（`/api/report/slots` provider/admin 行、slotName、CTR、advertiser 403）。原有 `BillingServiceTest` 6、`ApiSignerTest` 3、其余原样通过。
- **新闻（1 例）**：`ContentViewControllerTest` 用 `@MockBean PlatformIdentity` 验证有 token 每次 view +1、两次=2、无/无效 token 401 不加、未知内容 404。
- **信息流（2 例）**：`FeedInteractionTest` 验证同 uid 点赞/转发切换计数与明细一致、两个 uid 点赞=2、未登录 401；评论两条后 `content.comments = countByContentId = 2`、列表 total/条数/正文一致；空/超长评论 400 且不改计数。
- **电商（2 例）**：`ProductManagementTest` 用本地 JDK `HttpServer` 桩 `/api/auth/me`（不依赖运行中的平台）：merchant CRUD（创建/读取/改/删）；无/无效 token 401、有效非商家 provider/consumer 403、缺名称/负价格 400、越权与失败不改商品。顺带把商品写接口鉴权从“非商家统一 401”细分为：无/无效 token 或平台不可达 `401`，有效平台身份但非精选商城商家 `403`，消息“仅商家账号可管理商品”；商家行为不变。
- **总量**：四站合计 **29 例，0 failures / 0 errors / 0 skipped**（ad-platform 24、news 1、feed 2、ecommerce 2；surefire XML 统计）。四个后端 `mvn package`、四个前端 `npm run build` 全部成功；构建后四站入口均 200。
- **配置检查**：`docker compose config --quiet` 退出 0（无输出）。4C 涉及平台/电商生产代码与测试、news/feed 增加测试；运行中平台/电商 jar 为已含 browse 幂等/补报与商品鉴权细分的版本，news/feed 生产代码本轮未改（仅补测试并构建通过）。

### 10.3 迁移文档/脚本与幂等验证

- 新增 [`UPGRADE_3_TO_4.md`](UPGRADE_3_TO_4.md)：3→4 结构增量（平台新表 `platform_slot`、`browse_request_log`；电商 `browse_event` 两列；新闻/信息流表名 `slot` 三列）、备份命令、四个 SQL 执行、上线后的 slot 同步/种子/调度、旧数据不回填归属约定（含不重跑第三阶段 +8h/媒体归属回填/评论对齐、旧事件 NULL 保持/旧 requestId 不补写、旧 `enabled=null` 视为启用、placement 不猜值）、验证与回滚。
- 新增 `scripts/migrate-3-to-4.sh`：`bash ... --apply` 先提醒确认/备份，然后 `docker compose exec -T <db服务> psql -U postgres -d <库>` 逐个执行 `scripts/migrations/3_to_4/{platform,ecommerce,newsmedia,feedmedia}.sql`；只 `CREATE TABLE IF NOT EXISTS`、`ADD COLUMN IF NOT EXISTS`、缺失唯一约束补建，`ON_ERROR_STOP=1`；不含 UPDATE/DELETE/DROP。
- **本地幂等重放**：四个 SQL 对已升级的本地库再次执行成功（psql 提示已存在、跳过；唯一约束 `DO` 块无变化）；迁移前后 `platform_slot` 6 行、`browse_request_log` 2 行、`ad` 17 行保持一致；未改任何旧业务数据。`UPGRADE_3_TO_4.md` 明确线上部署仍由用户执行、本地不视作线上已升级。

### 10.4 真实故障演练与本地残留

- **演练（`.tmp-verify/retry4c.mjs`，最终 13/13 通过）**：新注册消费者 `U024`（token 仅加第一次请求）→ `docker stop ad-system-ad-platform-1`（平台 502）→ 电商 `POST /shop/api/browse`（productId 1，tags `手机,数码,拍照`，token 有效）返回 `{ok:true,eventId:67,synced:false}`；本地 `browse_event` 行 `synced=false, sync_attempts=1, last_sync_attempt_at` 有值，`user_interest` 无新记录、权重零。`docker start` 平台 ready 后自动调度在观察 **17.7 秒**内把事件补报成功（`synced=true, sync_attempts=2`，≤60 秒），U024 仅 `手机/数码/拍照` 各 +1（权重各 `1.00`）；平台 `browse_request_log` 1 行 `request_id=shop-browse-67, platform_uid=U024`（幂等记录）。之后把同事件 `synced=false` 强制让调度再发同一 requestId，约 59.8 秒后 `synced=true, sync_attempts=3`，三个标签权重仍 `1.00`、`browse_request_log` 仍 1 行（重复不再加）。首轮 U023/event66 同样验证过（已在库）。
- **本地残留（勿清库）**：新增用户 `U023`/`U024`（各有 `手机`/`数码`/`拍照` 权重 1.00，来自补报验收）；`browse_event` 新增事件 66、67（均 `synced=true`，`sync_attempts=3`；此前 65 条已成功事件未改，新增列 NULL）；平台 `browse_request_log` 2 行（上述 requestId），无其它请求记录；标签选项真实人数因两位新用户从 4B 的 数码6/手机5/拍照5 变为 数码8/手机7/拍照7（仍 18 个唯一标签，接口/下拉自动反映，无需手工改数据）；无新增曝光/点击/结算、无新增广告/素材；4B/4A 的本地残留（ad15、ad1 预算 967、ad16/17 REJECTED 等）保持原样。`.tmp-verify` 提交前删除。

## 11. 排序 v2：兴趣+上下文+出价、无命中公平轮播、档案评分试算（2026-12-23，本地验证通过，待用户验收）

用户在第四阶段后确认简化改进：不再只做“兴趣权重和 + 最小 ID 兜底”，采用 `0.6 × 兴趣 + 0.2 × 上下文 + 0.2 × 出价因子`，增加同分轮播、新用户注册兴趣引导，并在广告平台用户档案页展示候选广告评分试算。**不做**质量因子、CTR/CVR 模型、真实 eCPM 竞价、预算 pacing、新数据表或迁移；本轮改动为增量，不改变 4A/4B/4C 既有验收行为。

### 11.1 排序口径与实现

- **候选池**：健康、`APPROVED`、预算 `>0`（标题/素材/定向标签非空且无 `?`）；`excludeAdIds` 同页去重和频控是选择过滤，不参与分数/出价基线。候选池与评分逻辑抽到纯计算类 `AdScoreCalculator` / `AdScoreBreakdown`，投放与后台试算共用。
- **兴趣 I**：`interestRaw = 命中的正向兴趣权重和`；`I = interestRaw ÷ 用户全部有效正向权重和`（分母为 0 时 I=0，限制 0–1）；忽略空标签、含 `?` 和非正权重。
- **上下文 C**：`contextRaw = 广告 targetTags 与请求 contextTags 交集标签数`；`C = 交集 ÷ 并集`（Jaccard，任一集合为空则 0）；标签 trim 后精确匹配；请求最多取前 20 个有效标签，忽略空白/`?` 标签。
- **出价 B**：候选池内按计费类型分别取最高 `bidPrice`，`B = clamp(bidPrice ÷ 同类型最高 bidPrice, 0, 1)`；无正向出价/未知类型为 0；CPC 与 CPM 分开归一化，不把原始出价直接混算；仅排序，不改扣费/结算。
- **总分**：`totalScore = 0.6I + 0.2C + 0.2B`，比较/分档四舍五入到 6 位小数；原始分仅后台展示，实际排序使用归一化值。
- **相关性门槛与公平轮播**：先过滤同页 `excludeAdIds` 和频控得到 eligible；其中存在 `interestHit || contextHit` 的候选时，只在这些命中候选中按综合分排序（同分档轮播）；若没有任何命中，忽略分数与出价，对全部 eligible 按广告 ID 升序轮播/探索。轮播偏移为 `floorMod(Objects.hashCode(uid) + 该 uid 历史成功投放总数, 候选档大小)`；`AdRequestLogRepository.countByUid` 计数；无 eligible 返回 null、不写日志。旧“bestScore>0 否则最小 ID 兜底”删除。
- **匹配原因**：`兴趣标签: <最高权重命中标签>` / `上下文匹配: <命中标签>` / `通用推荐`（不再出现“兴趣标签: 通用”）。

### 11.2 上下文透传、新用户引导与档案页试算

- **上下文透传**：`GET /api/ads/serve` 新增可选 `contextTags`（UTF-8 逗号分隔，最多 20 个有效）；新闻/信息流 `AdProxyController` 接收并转发；两媒体 `CrossSiteClient.getExact` 用精确 URI 发送并签同一 raw query，避免 `%` 二次编码导致 401；旧调用不传时上下分为 0。旧 `excludeAdIds` 保持原逻辑。
- **前端来源**：新闻 `category !== '全部'` 传栏目，信息流 `tag !== '全部'` 传话题；未选/全部不传。`contextTags` 加入 `AdBanner`/`AdCard` 请求参数、effect 依赖及 `resetPageAdDedupe` key，切换栏目/话题会重新取广告并清空同页排除列表。新闻详情是列表弹窗、不另挂广告，不取文章标签；单测与真实 HTTP 均验证。
- **新用户引导**：新增 `GET /api/identity/interest-options`（公开读）返回与 `/api/advertiser/tags` 同源同序的真实标签聚合（18 个，过滤脏/测试标签）；标签聚合从 `AdvertiserTagsController` 抽到 `InterestTagCatalogService`，广告主接口输出不变。`POST /api/identity/onboarding`（body `{token,tags}`）：无/无效 token 401；tags 必须 1–10 个去重真实标签（400）；仅有账号当前没有任何 `user_interest` 时允许，每个标签权重 1.0，写入现有审计（operator=`onboarding`、reason=`新用户引导标签`）；已有画像 409 不覆盖、重复提交不累加。
- **共享注册 UI**：修改 `shared/frontend/IdentityLogin.jsx` 的 `IdentityLoginPage` 仅注册成功路径：先展示「选择你感兴趣的话题」Modal，支持多选搜索真实标签（1–10 个）、重试/跳过；提交成功/409 按已完成处理并进入，网络失败可重试或跳过，选项加载失败不阻塞。普通登录不弹；老账号/跳过后不再弹。运行 `node scripts/sync-frontend-shared.mjs` 同步四站副本，重新构建三消费者前端与平台前端。
- **广告平台档案试算**：`GET /api/admin/users/{uid}/score-preview?contextTag=<可选>`（仅 ADMIN，否则 403）；返回 `{uid,contextTag,scoringMode,candidates}`，每条含 `adId/title/billingType/budget/bidPrice`、`interestRaw/interestNorm/matchedInterests`、`contextRaw/contextNorm/matchedContextTags`、`bidRaw/bidNorm/totalScore`、`interestHit/contextHit/relevant/matchReason`；`scoringMode` 有命中为 RELEVANT、无命中为 EXPLORATION，候选按有效排序展示（相关在前按综合分，其余在后按 id）。试算只读，不写投放日志，不模拟同页去重/频控。
- **档案页 UI**：`InterestAdmin.jsx` 增加「广告评分试算」面板：可选上下文标签下拉（清空为 0）、原始/归一化分列与加权总分、命中标签明细与排序池标签；EXPLORATION/RELEVANT 明确提示；保留原用户选择、标签权重表与人工校准/审计功能不变。

### 11.3 自动测试、构建与真实验收

- **自动测试（合计 43 例全过，0 failures/errors/skipped）**：ad-platform **38 例**（原 24 + 新 `AdScoreCalculatorTest` 4、`AdServeRankingTest` 5、`AdminScorePreviewTest` 2、`InterestOnboardingTest` 2、`AdServeContextApiTest` 1；并更新 `AdServeFrequencyTest`/`AdvertiserLifecycleTest` 用不同出价保留确定性）。新增测试覆盖归一化公式/CPC-CPM 分开、Jaccard 上下文、同分轮播/同页排除/无命中探索、探索不按高出价、无候选不写日志、档案原始/归一化/总分与权限、引导 1.0/审计/409/401/400、中文 `contextTags` 签名。news 1、feed 2、ecommerce 2 原有测试均通过。
- **构建**：四个前端 `npm run build` 通过（共享 `IdentityLogin.jsx` 已同步四副本）；四个后端重新 `mvn -DskipTests package` 通过（ecommerce jar 含 40 张 `products/real` 图片）；平台全量 `mvn test` 38 例通过，news/feed/ecommerce 测试通过；`docker compose config --quiet` 通过。Docker Desktop 恢复后 `docker compose up -d` 启动旧容器（未 `down -v`、4 数据卷保留），按 §4.3 注入四站当前 jar 并依次重启；容器内 jar 大小/时间与本地 target 一致，9 容器 Up，四站入口 200，`/shop/products/real/gadget-01.jpg` 与 `/products/real/gadget-01.jpg` 200 image/jpeg。
- **真实 HTTP**：
  - 新注册 `rank_verify_20261223191510`（U025）：未引导空兴趣时管理员试算 `EXPLORATION`；新闻两次无上下文返回 ad7、ad12（均为通用推荐，存在轮播）；带中文 `contextTags=手机` 经新闻代理返回 ad1「上下文匹配: 手机」、200 非降级；引导选择手机/数码成功后，再试算 `RELEVANT`（10 个候选、3 个相关），首条 ad1 为 `interestRaw=2, interestNorm=1, contextRaw=0, contextNorm=0, bidRaw=2, bidNorm=0.666667, totalScore=0.733333`；再次引导 409。
  - 新注册无兴趣 `rank_verify_ctx_20261223111536`（U026）：试算 `EXPLORATION` 且全部候选无命中；新闻无上下文两次依次 ad12、ad14（通用推荐、不按出价固定）；带中文 `contextTags=手机` 经新闻与信息流代理均返回 ad1「上下文匹配: 手机」、200、非降级；混合脏参 `????, ,手机,不存在测试标签` 容错返回上下文 ad1；`GET /identity/interest-options` 与管理员 `/advertiser/tags` 均为 18 个且 JSON 一致。
- **浏览器（无头 Chrome CDP，1440px，console error 0）**：
  - 新闻站注册新账号 `ui_verify_20261223111901`（U029）→ 弹出兴趣引导 Modal → 真实选「手机」「数码」→ 保存并进入（interest-options 200、onboarding 200，随后 `/news/api/ads/serve` 与两个版位正常调用）；管理员试算该 UID 为 `RELEVANT`，首条 ad1 兴趣原始 2/归一化 1、总分 0.733333。
  - 跳过链路：新账号 `ui_verify_skip_20261223111953`（U031）注册 → 点「跳过」进入新闻站（无兴趣记录）；管理员试算 `EXPLORATION` 且全部不相关。
  - 平台 admin 登录 → 兴趣档案页「广告评分试算」显示 10 条候选和原始/归一化/总分列与命中/探索提示，无 JS 异常；截图 `design-proposals/final/stage4d-new-user-onboarding.png`、`stage4d-admin-score-preview.png`。

### 11.4 本地残留与边界

- **本地新增残留（勿清库/勿当 bug）**：新消费者 U025–U031 共 7 个（`rank_verify_*` U025/U026、`ui_verify_*` U027/U028/U029、`ui_verify_skip_*` U030/U031；其中 U027/U030 是浏览器自动化中途超时留下的未引导账号）。U025/U028/U029 各有 `手机`/`数码` 权重 1.0（`source=MANUAL`、审计 operator=`onboarding`、reason=`新用户引导标签`），其余无兴趣；当前平台库计数：ad 17、ad_request_log 466、impression 1394、click 34、settlement 35、user_interest 63、interest_audit 15；真实标签目录仍 18 个（数码 11 / 手机 10 / 拍照 7 使用人数，接口自动反映）。无新表/列/迁移、无清理旧数据；4A/4B/4C 残留保持原样。临时 Chrome/CDP 脚本与 profile 已清理；未提交的本地测试痕迹仅保留本页记录。
- **边界**：无兴趣且无上下文命中时全部候选公平轮播（不按出价）；有相关命中时无命中候选不参与竞争，只有相关候选也被排除/频控后才回退到剩余候选探索。CPC/CPM 分开归一化只是简化相对因子，不是真实 eCPM；质量分/CTR/CVR/预算 pacing 未做；新闻详情不展示广告（无文章标签上下文）；普通登录与老账号不弹新引导；线上部署仍未收到成功验证回贴，本轮无上线库结构变化。

## 12. 种子广告图文与引导标签覆盖修复（2026-12-23，本地验证通过，待用户验收）

用户反馈“有些广告和图片不匹配”，并要求“既然能让新用户选的标签，就一定要有广告，所以检查一下还有什么标签没有广告，没有则补充上”。**本节覆盖 §11 中当时的测试数（43）、`interest-options` 与广告主目录全等以及旧数据快照。**

### 12.1 审计结果

- **正式种子广告（初始 6 条，逐张查看 `ecommerce/frontend/public/products/` 原图）**：ad1 手机（`gadget-01.jpg` 智能手机）匹配；ad2 笔记本（`gadget-02.jpg` 笔记本实拍）匹配；**ad3「无线耳机 音质之选」错配**为 `/products/real/gadget-03.jpg`（带线的头戴式耳机）；ad4 咖啡豆（`food-03.jpg`）匹配；ad5 登山包（`outdoor-03.jpg`，背包者实拍）匹配；ad6 好书（`books-01.jpg`，读书实拍）匹配。`/products/3-earbuds.jpg` 才是白色真无线耳机+充电盒，作为 ad3 正确素材；`/products/real/gadget-04.jpg` 是手腕智能运动手表（跑步界面）。
- **种子覆盖审计**：全部可选标签 18 个中，16 个已有可投广告，**健康、手表 两个标签无任何 `APPROVED` 且预算 >0 的健康广告定向**（两者统一由新增 ad18 定向；其它 16 个为手机/数码/拍照/电脑/办公/耳机/音乐/咖啡/食品/饮品/户外/运动/旅行/文学/图书/阅读）。历史测试广告/阶段二残留保持原样不清库；用户上传素材不覆盖。

### 12.2 代码与数据修复

- `SeedData.java`：空库初始 ad3 改用 `/products/3-earbuds.jpg`；已有库启动时仅当标题=`无线耳机 音质之选` 且素材=`/products/real/gadget-03.jpg` 时修正素材（用户上传不动）；`creativeFor` 的耳机/手表/健康映射同步更新；新增 `ensureSeedAd`，按“标题 + memberId=1”只补缺：`NOVA 智能运动手表 健康监测` / `手表,健康,运动` / CPC / 预算 500 / 出价 1.8 / `/products/real/gadget-04.jpg` / APPROVED。新库初始 6 条 + 1 条手表广告 = 7 条正式种子；旧库重启不重复插入。无新表/列/迁移。
- `InterestTagCatalogService`：新增 `onboardingTagOptions()`，先取完整 `tagOptions()`，再按当前 `AdScoreCalculator.candidatePool(APPROVED)` 的可投广告 `targetTags` 白名单过滤；“至少有可投广告覆盖”由代码保证，后续出现的标签若暂无广告不会被新用户选项暴露，补上广告后自动出现。`/api/advertiser/tags` 不变（仍完整目录）。
- `IdentityController`：`GET /api/identity/interest-options` 改用 `onboardingTagOptions()`；`POST /api/identity/onboarding` 的可选标签白名单也改用 `onboardingTagOptions()`（手工提交无广告覆盖标签亦 400）。

### 12.3 测试、注入与实测

- **平台测试 41 例全过**（原 38 + `InterestOnboardingTest` 新增未覆盖标签隐藏/补广告后出现 1 例 + `SeedDataTest` 2 例：空库种子素材/手表广告、旧库仅修正 ad3 且重启不重复）。`InterestOnboardingTest` 改为独立造覆盖标签/广告，不依赖共享 H2 的种子广告；`SeedDataTest` 用 Mockito 验证种子映射与重复启动幂等。其余三后端既有 1/2/2 例不受影响，四站合计 **46 例**；`mvn package` 生成平台 jar 59,570,271B 并注入 `ad-system-ad-platform-1:/app/app.jar`、重启等待 `/platform/` 200；ecommerce 当前 jar 已含 `/products/3-earbuds.jpg` 与 `/products/real/gadget-04.jpg`，HTTP 均 200 image/jpeg。
- **本地库实测**：ad3 素材变为 `/products/3-earbuds.jpg`；新增 ad18「NOVA 智能运动手表 健康监测」`target_tags=手表,健康,运动`、`creative_url=/products/real/gadget-04.jpg`、CPC、出价1.8、预算500、APPROVED、memberId1。覆盖查询 `健康|18`、`手表|18`，无 `NONE` 标签；`GET /identity/interest-options` 18 个标签（含健康/手表），与 `/advertiser/tags` 集合一致。
- **功能实测**：`demo3`（U032，兴趣 `手表`）的档案试算 `RELEVANT`，首条 ad18「NOVA 智能运动手表 健康监测」，`interestRaw=1, interestNorm=1, bidRaw=1.8, bidNorm=0.6, totalScore=0.72, matchReason=兴趣标签: 手表`；其新闻请求返回该手表广告与 `gadget-04.jpg`。无兴趣账号 U026 在新闻上下文「耳机」下返回 **ad3「无线耳机 音质之选」**、`creativeUrl=/products/3-earbuds.jpg`、`上下文匹配: 耳机`，素材 HTTP 200 image/jpeg 15,534B；准确验证了换图后的正式广告。

### 12.4 本地残留（勿清库）

- 本轮未新建消费者；使用现有 U026/U029/demo3 做接口/上下文核验，新增 ad_request_log 多次并因用户验收期浏览正常增长。修复写库时快照：**ad=18**（新增 ad18；ad3 creative 修正）、`ad_request_log=530`、`user_interest=65`、`interest_audit=17`、`impression=1455`、`click=35`、`settlement=35`；4A/4B/4C 及 §11 旧残留不清理、不重置。真实标签目录仍 18 个，`interest-options` 自动反映覆盖。无新表/列/迁移，无线上部署回贴。
