# 第三轮改良计划：题目缺口补齐 → 可信加固 → 验证交付

> 更新日期：2026-12-19　基准提交：`7e22aa9`  
> 依据：期末题目原文（截图）、`PLAN.md` R1–R13、`PHASE2_PLAN.md`、`AGENT_HANDOFF.md`  
> 状态：阶段一、阶段二已完成并修完验收反馈；**阶段三已完成 + 本地验证通过，待用户验收**（记录见 §12）。最近业务提交见 §12。

## 0. 目标与判断

前两轮完成了核心功能、四站生产化、平台深色→墨线 Focus 改版，以及电商/新闻/信息流的独立登录页。当前项目“能演示”，但严格按题目原文对照，仍有**明确的题目缺口**和几处**表面有、实际上不牢的功能**。

第三轮分三个阶段推进：

| 阶段 | 主题 | 核心目标 |
|---|---|---|
| **阶段一** | 题目缺口补齐 | 商品可管理、浏览自动上报、素材跨站可见、平台端可新建投放、广告位真正参与请求 |
| **阶段二** | 可信计费与接口边界 | 让“按媒体上报结算”“按用户标识返回相关广告”经得起伪造、重复、并发与越权追问 |
| **阶段三** | 自动化回归与交付 | 把验收固化为可重复执行的测试，更新文档并完成本地交付 |

## 1. 严格审题后的不足清单

| 题目要求 | 当前实现 | 判定 |
|---|---|---|
| 至少三类独立网站、媒体至少 2 个、各自独立数据库 | 电商、广告平台、新闻、信息流 4 站，4 个应用容器 + 4 个独立 PostgreSQL | 达标 |
| 电商是广告平台会员，**管理商品** | `ProductController` 只有 GET；`ProductService` 只有 seed/query/get；商家视图只有 `AdManage`，无商品新增/编辑/删除 | **明确缺口** |
| 创建广告（素材、预算）提交平台审核 | 电商商家可创建、上传图片、填预算/出价/标签；平台管理员可审核 | 达标（服务端校验偏弱） |
| **实时**上报商品浏览行为 | 进详情后要用户再点一次「浏览此商品（上报平台）」；失败只记 `synced=false`，无重试 | **偏弱：不是自动实时上报** |
| 三角色、管理员管理会员/审核广告/维护兴趣档案 | 三种角色与三个管理模块均有页面和接口 | 达标 |
| 媒体网站提供广告位；广告位提供者账号属于媒体网站 | 两个媒体各有一个 seed `AdSlot`；provider 的 memberId=2（新闻头条）；但 provider 只有结算页，没有广告位管理；media 请求里 `slotId` 硬编码（news-banner-1 / feed-card-1）；`AdServeService` 收到 slotId 后只写日志 | **偏弱：广告位仅停留在种子数据** |
| 媒体带用户标识请求广告，平台根据浏览内容返回相关广告 | 兴趣权重→匹配→`matchReason` 主链已通；但 token 无效时静默回退请求里的 uid，所有 slot 同池 | 主体达标，边界有漏洞 |
| 按媒体上报的曝光、点击结算费用 | CPC/CPM、幂等、结算单已有；但签名 Filter 只覆盖不存在的 `/api/internal/**`，`registerMember` 从未调用；可对非 APPROVED 广告记账；预算不足仍按全价结算；并发同 requestId 有竞态 | **功能有，可信度不足** |
| 广告投放商属于电商商家，可在平台投放、查询数据 | advertiser 的 memberId=1，可查自己的广告和报表；但平台「投放工作台」只读，没有新建/管理投放入口；电商创建广告是后台用固定 advertiser 账号自动取 token | **偏弱：能查，平台内不能真正投放** |
| 素材在媒体端展示 | 上传接口返回 `/uploads/<file>`，但 `/uploads/**` 静态映射只在 ecommerce 后端注册，nginx 与媒体 dev 代理未转发该路径；媒体页面引用同源 `/uploads` 很可能 404（seed 的 data URL 素材不受影响） | **高风险，需要实测** |
| 答题框写题目和内容简介 | 属于提交动作，不是代码功能 | 见文末文案 |

文档偏差：`README.md` 演示步骤仍写「顶部演示用户保持 U001」（现在是整页登录门）；README 声称跨站调用均通过 HMAC 签名，实际未校验。

## 2. 阶段一｜题目缺口补齐

**目标**：题面原文里看得见、能演示的缺口先补齐；不碰计费边界和推荐算法。

### 2.0 电商商家登录（阶段一前置项）

- **只新增 1 个商家账号**：`merchant / 123456`，`role=ADVERTISER`、`memberId=1`（精选商城）。用 `findByUsername` 判不存在再补 seed，不改原 `admin` / `advertiser` / `provider`，不新增第四种角色。
- 不复用现有 `advertiser`：平台登录每次轮换 token，两边共用会互相踢下线；`AdvertiserTokenProvider` 仍用 `advertiser`。
- 平台增加 `GET /api/auth/me`（读 `X-Token`，返回 `username/role/memberId`，无效 401），供电商恢复商家登录态及校验商家 token。
- 电商新增「商家登录门」：未登录时展示商家登录页，调用 `/api/auth/login`，只接受 `role=ADVERTISER && memberId=1`；token 存新的 `shop_merchant_token`，与消费者 `shop_token`、平台 `platformToken` 分开；退出只清商家 key。`IdentityLoginPage` 的「我是商家，直接进入商家后台」改为「前往商家登录」。
- 商品写接口 `POST/PUT/DELETE /api/products` 要求 `X-Token`（电商后端向平台 `/api/auth/me` 校验为 ADVERTISER、memberId=1）；GET 商品列表/详情保持公开，供消费者端使用。商家视图头部显示 `merchant` + 退出。
- 不做多商家隔离：暂不加 `Product.memberId`；以后要多商家时再加归属字段与按商家过滤。

### 2.1 商品管理

- 后端：`ProductController` 新增 `POST /api/products`、`PUT /api/products/{id}`、`DELETE /api/products/{id}`；`ProductService` 增加 create/update/delete 与字段校验（名称/分类必填、价格 ≥ 0、标签、品牌、描述、销量、图片地址可空）。沿用现有 `Product` 字段，不加表列；`seed()` 只在空库执行，不覆盖已有商品。
- 前端：商家视图增加 `商品管理 / 广告投放` 子页；商品管理用 Antd Table + Modal（新增/编辑/删除确认），改动后刷新消费者端商品列表。图片可复用现有上传接口或先允许素材 URL，缺图走现有分类占位。
- 验收：商家新增一个商品 → 切回消费者能看到列表与详情 → 编辑价格/标签生效 → 删除后消失；服务重启后仍存在。

### 2.2 浏览行为自动上报

- 进入商品详情后自动上报一次（`useEffect` + ref 防 StrictMode 重复触发），不再要求用户额外点按钮；上报成功/失败给可见状态，失败可重试。保留手动重试而非重复加权重。现有 `/api/browse` 与平台 `/api/events/browse` 接口不变。
- 验收：点击进入「旗舰智能手机 Pro」不做其他操作，平台兴趣标签已更新；随后新闻/信息流能看到对应投放。

### 2.3 广告位最小闭环

- 媒体站提供 `GET /api/slots`（读本媒体 `AdSlot`），前端不再硬编码 slotId，改为取当前广告位并沿请求链传到平台；平台 `serve` 校验 slotId 必填并写入请求日志。
- 不改广告位表结构、不新增广告位 CRUD/管理界面——那是 `PLAN.md` R10 的自定扩展，截图原文只要求“媒体网站提供广告位”。完整广告位管理列为下一轮。

### 2.4 平台投放商最小「新建投放」

- 复用已有 `POST /api/advertiser/ads`：AdvertiserWorkbench 增加「新建投放」Modal（标题、素材 URL、定向标签、CPC/CPM、预算、出价），提交后状态 PENDING 并刷新列表。
- 不新增后端接口；素材上传仍走电商站，平台表单先填素材 URL。

### 2.5 上传素材跨站展示（实测后修）

- 用真实上传文件走一遍：电商上传→创建广告→审核通过→在新闻/信息流查看 `<img>` 是否加载。若 `/uploads` 404，在 nginx 两个 server 块及媒体 Vite 代理中把 `/uploads/` 转发到 ecommerce:8081；保证 `products/...` 和 `uploads/...` 在 `/shop/` 与子域名模式都可用。以图片 `naturalWidth > 0` 为验收。

**阶段一退出条件**：上述 1、2、4 可用浏览器完整演示；3 的 slotId 不再硬编码；5 有结论（修好并验证，或记录已确认的失败方式与原因）。

## 3. 阶段二｜可信计费与接口边界加固

**目标**：让题目里的“按媒体上报”“按用户标识”“按浏览内容返回”在非正常输入下仍然成立。

1. **计费事件一致性（ad-platform）**
   - `BillingService.recordImpression/recordClick`：`requestId`、`slotId` 必填；仅 `APPROVED` 广告可记账；`X-Api-Key` 必须对应 MEDIA 类型会员；新增结果码 `INVALID_REQUEST / AD_NOT_ACTIVE / INVALID_MEDIA / BUDGET_EXHAUSTED`，保留 `OK / DUPLICATE / AD_NOT_FOUND`。
   - 查重 + 写事件 + 扣费 + 写结算放同一事务，单实例服务内加锁（DB `request_id` 唯一约束兜底）；同 requestId 并发只产生一条事件一笔结算。
   - 预算不足只扣剩余预算，结算金额=实扣，预算永不为负；CPM 仍每累计 1000 次曝光结算一次。
   - `Impression` / `Click` 加可空 `mediaMemberId`（`ddl-auto:update` 自动加列），由媒体 API Key 归属；旧数据保持 null，不猜归属。
2. **身份与签名真正生效**
   - `EventController.browse`、`AdServeController.serve`：token 非空但验签失败 → 401，不再回退请求 uid；token 为空保留旧 uid 演示路径。
   - 仅对服务端调用的 `POST /api/events/browse`、`GET /api/ads/serve`、`POST /api/events/impression`、`POST /api/events/click` 强制 HMAC 校验；`identity/*` 等浏览器直连接口不要求签名。
   - `SignatureFilter` 从 `MemberRepository.findByApiKey` 取 secret，未知 Key 401；不再回退 selfSecret。`ApiSigner.verify` 加 ±5 分钟时间窗；签名串加入规范化 query string（现在只签 path）；四站 `CrossSiteClient` 同步修改，保持原来的 header 名不变。
3. **报表口径修正**
   - `ReportController.timeseries` 对 SLOT_PROVIDER 按 `mediaMemberId` 过滤；`summary` 的 provider 曝光/点击/CTR 也只统计本媒体事件；admin 全量、advertiser 自身不变。`spend` 继续按本媒体 Settlement 求和。
   - 旧数据（无归属）只计入管理员全量；此口径写入文档。

**阶段二退出条件**：并发重复 requestId 不重复计费；预算≥0 且 `sum(settlement) ≤ 初始预算`；非 APPROVED 广告 / 非法媒体 Key / 空 requestId 被拒；无效 token 401（空 token 旧演示路径仍可用）；签名篡改/过期/未知 Key 401；provider 报表只含本媒体。

## 4. 阶段三｜自动化回归与交付

1. **后端测试**（`ad-platform/backend/src/test`，复用已有 `spring-boot-starter-test` + `application-dev.yml` H2，不新增依赖）：
   - 计费：同 requestId 顺序/并发重复、未知广告、非 APPROVED、缺失/未知媒体 Key、空 requestId、预算不足、预算正好用完、CPM 阈值。
   - 身份：有效 token、无效 token、空 token 三分支。
   - 签名：合法签名通过；改 query/body、过期时间戳、未知 key 返回 401；identity 接口不受过滤影响。
   - 报表：同广告跨两媒体事件下，provider 只含本媒体，admin 全量，advertiser 正常。
2. **端到端回归**：四前端 `npm run build`、`mvn test` / `mvn package`、`docker compose config --quiet`；浏览器跑核心主链：登录 → 电商浏览（无需额外点上报）→ 两媒体看到相关广告 → 曝光/点击 → 结算/报表；console error 0；390 宽无横向溢出。
3. **文档**：更新 `PHASE2_PLAN.md` 或新增本轮验收记录（改了什么、证据、回滚、交付状态）；更新 `README.md` 的演示步骤（整页登录门、同账号在各站分别登录、U001 旧说法删除）和签名说明；同步 `AGENT_HANDOFF.md`。
4. **提交**：阶段验证通过后 `git add -A && git commit && git push origin main`；线上部署不包含在本轮，仍由用户执行部署脚本或在授权 SSH 后进行。

## 5. 跨阶段约束（不得破坏）

- 四站四库独立，跨站只通过 HTTP，不允许直接共享后台库。
- R1–R13 全部保留；接口只增不减（不传 page 仍返回全量 List，传 page 返回分页对象）。
- 固定演示账号 admin/advertiser/provider 及密码 123456 不变；token 仍决定 uid，禁手选 uid。
- `base:'./'`、`platformApiBase()`、`localStorage` 按站隔离、`platformToken/platformRole/platformUsername` 退出只清本站 key。
- 不引入 OAuth2/SSO/CPA/消息队列/Spring Security/BCrypt/新图表库。
- 新增 JPA 列用 `ddl-auto:update`，seed/backfill 只填空不覆盖已有数据；不执行 `docker compose down -v`。
- 每轮改完同步 `PHASE2_PLAN.md` 的验证记录；共享前端改动后必须运行 `node scripts/sync-frontend-shared.mjs`。

## 6. 回滚与失败模式

- 全为前端/后端源码改动与文档，无破坏性 DB 操作；异常时 `git revert <本阶段提交>`。
- 新增列（`mediaMemberId`）为空时旧查询不受影响；旧数据不猜测归属。
- 签名校验若误伤前端直连接口，回退过滤器路径清单并补测试；媒体代理的 degraded / FORWARD_FAILED 降级行为保留。

## 7. 进度记录

| 阶段 | 状态 | 提交 | 验证证据 |
|---|---|---|---|
| 阶段一 题目缺口补齐 | 已完成 + 验收修复（待用户验收） | `ba7fcfd`、`3b26d32`、`0f4c1cc`、`be5014b`、`0734e72` | 见 §8–§10 |
| 阶段二 可信加固 | 已完成，待用户验收（报表归属提前于 `be5014b`，本轮复验） | `a763b0f` | 见 §9.4、§11 |
| 阶段三 回归交付 | 已完成 + 本地验证通过（待用户验收） | 见 §12 | 17 个 H2 自动化测试全绿；四前端 build / 四后端 package / compose config 通过；浏览器主链 console 0；390px 无横向溢出（含新闻站修复） |

## 8. 阶段一验证记录（2026-12-19，待用户验收）

- **构建/部署**：`node scripts/sync-frontend-shared.mjs` 成功；四前端 `npm run build` 通过；四后端 `mvn -q -DskipTests package` 通过；四个新 jar 注入容器并重启；`nginx -t` 通过并 reload；`http://localhost/platform|shop|news|feed/` 均 200。
- **商家登录**：电商消费者登录页的「我是商家，前往商家登录」→ 商家登录页（演示账号 `merchant / 123456`，ADVERTISER / memberId=1）→ 进入「商品管理」。验证了：商家 token 存在 `shop_merchant_token`、消费者 `shop_token` 为空、`/api/auth/me` 200；退出商家只清商家 key，消费者 token 与页面仍保留。`POST /shop/api/products` 不带商家 token 返回 401。
- **商品 CRUD（浏览器真实操作）**：商家新增商品「阶段一测试商品-…」（分类数码、价格 123.45、标签手机,数码,拍照、销量 7）→ 表格从 8 行变 9 行；编辑名称为「…-已改」、价格 456.78 成功；切到消费者（新注册 `stage1_62n9o`，uid U009）能看到该商品；切回商家删除后表格与消费者列表均消失。
- **自动浏览上报**：消费者点击商品卡进入详情后不点任何上报按钮，网络记录 `/api/browse` 从 0 次变 1 次，详情显示「已自动上报浏览」；随后新闻/信息流均匹配到「旗舰手机 Pro 限时特惠」，`matchReason=兴趣标签: 手机`。
- **广告位**：`GET /news/api/slots`、`GET /feed/api/slots` 返回本媒体 seed 广告位；浏览器中广告请求的资源 query 分别为 `slotId=news-banner-1` 与 `slotId=feed-card-1`（不再硬编码在请求代码里，`api/slots` 各请求 1 次）；平台 `serve` 对空 slotId 返回 400。
- **平台广告主新建投放**：广告主登录平台 → `#/ads` →「新建投放」Modal → 提交「阶段一平台投放-…」（素材 URL、标签、预算 88、出价 1.5）→ Modal 关闭，广告计划列表出现该标题，状态为待审核。
- **上传素材跨站**：`curl -F file=@…` 调 `/shop/api/ads/upload` 返回 `/uploads/1797669565684_7-watch.jpg`；`http://localhost/uploads/...`、`Host: news.liyifei22529.xyz` 子域名路由均 200 `image/jpeg` 35903 字节；管理员通过 id=9 的素材测试广告（creativeUrl=该相对路径）并给 U009 设置 `素材测试` 兴趣后，`/news/api/ads/serve` 返回该广告；浏览器 `new Image()` 加载 `naturalWidth=700, naturalHeight=700`。
- **控制台**：三组浏览器验收（商家/商品/自动浏览、新闻/信息流/平台投放、上传自然尺寸）console error 均为 0。测试产生数据：消费者账号 `stage1_62n9o / Test123456`（U009），广告 id 8（平台新建 PENDING）与 id 9（上传素材测试 APPROVED，标签「素材测试」），以及 U009 的「素材测试」权重 10；均属本轮验收用测试数据。
- **实机截图**：`design-proposals/final/stage1-merchant-login.png`、`stage1-merchant-products.png`、`stage1-detail-auto-report.png`、`stage1-news-slot.png`、`stage1-platform-new-ad.png`。

## 9. 阶段一验收反馈修复（2026-12-19）

### 9.1 微光信息流广告点击

- **复现**：Chrome 以 U009 登录微光 → 点击信息流广告（adId=9、slotId=feed-card-1）→ Network 记录 `POST /feed/api/events/click` 200；`click` 表新增 `feed-…` requestId 一行，ad 9 的预算从 50 扣到 49，确认后端已记录。
- **问题**：微光前端缺少成功提示（新闻端有），点击后页面无任何反馈；且失败时 `reported` 被提前置 true，无法重试，提示文案还错误声称「已本地记录」。
- **修复**：微光、新闻的 `onAdClick` 改为仅在 `result === 'OK'` 时提示「已记录点击」；`DUPLICATE` 单独提示；`FORWARD_FAILED` / 其他失败重置 `reported` 允许重试，文案统一为「请稍后再点击广告重试」。
- **验证**：fresh Chrome profile 以 `stage1_62n9o` 登录 → 等登录提示消失 → 点击信息流广告 → toast 显示「已记录点击」；DB `click` 新增 id=14、`feed-card-1`、`created_at=2026-12-19 17:08:44.258694`；console error 0。

### 9.2 记录时间与北京时间差 8 小时

- **根因**：四个应用容器的系统时区是 UTC，实体用无语区的 `LocalDateTime.now()` 落库（09:xx）；浏览器把 `2026-12-19T09:xx` 当作本地时间显示，比北京时间 17:xx 少 8 小时。
- **修复**：四个 `*Application.main` 在 `SpringApplication.run` 之前执行 `TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))`；已有 UTC 时区数据一次性 `+ interval '8 hours'`（adplatform：ad_request_log 237、click 12、impression 210、interest_audit 4、settlement 12、user_interest 33 行；ecommerce browse_event 39；news/feed content 各 4 行）。
- **验证**：本次修复后新生成的 ad_request_log = `2026-12-19 17:08:17.821743`（本机 17:08:17），新 click = `17:08:27.791`、`17:08:44.258`；`/platform/api/report/settlements` 最新一条 `createdAt=2026-12-19T17:08:44.260192`，与真实时间一致。
- **注意**：本次只迁移了本地开发库；线上库若已有旧数据，部署这个提交时需要执行同样的一次性时间平移（四个库的 timestamp without time zone 列，各加 8 小时）。

### 9.3 结算中心只显示新闻头条、刷新按钮看似无效

- **定位**：截图「共 9 条记录」对应的是 `provider` 账号（新闻头条，memberId=2）。`provider` 按设计只看到所属媒体的结算单，所以只有新闻头条；管理员看全部。刷新按钮 `load()` 本身正常，会重新请求 `/api/report/settlements`。
- **问题**：系统只有新闻头条的媒体主账号，没有微光信息流的媒体主账号；界面也未说明“媒体主只看所属媒体”，所以用户点完微光广告后刷新仍看不到微光结算单。
- **修复**：`SeedData` 补一个媒体主账号 `provider_feed / 123456`（SLOT_PROVIDER，memberId=3，微光信息流）；平台登录页的演示账号说明加入该账号；`ProviderWorkbench` 标题说明明确“媒体主只看到所属媒体的记录，管理员看全部”。
- **验证**：`provider`（新闻头条）仍只看到 9 条新闻头条记录；新增 `provider_feed` 登录后只看到微光信息流记录；浏览器以 `provider_feed` 登录结算中心，初始共 8 条，随后走微光 `/feed/api/events/click` 新增一条（result OK），点击「刷新数据」→ 结算请求次数 +1、列表变 9 条；管理员 API 仍返回全部 17 条（新闻 9 + 微光 8）。`console error = 0`。
- **遗留（阶段二计划内）**：该页上方 Dashboard 的汇总卡片、趋势此时仍走旧的全平台口径（阶段一未改 `ReportController.summary/timeseries`），阶段二按 mediaMemberId 修正。

### 9.4 两个媒体账号的汇总/趋势数据一样（提前修阶段二的报表口径）

- **根因**：`ReportController.summary` 对 SLOT_PROVIDER 仍用 `countByAdId` 统计该广告在全网的曝光/点击；`timeseries` 的 provider 分支没有过滤，所有媒体都看到全平台趋势；事件表也缺媒体归属字段，无法按媒体分开。
- **修复**：`Impression` / `Click` 增加可空 `mediaMemberId`；`BillingService` 用 `X-Api-Key → Member.id` 写入事件归属；历史事件按 `slotId` 回填（`news-banner-1→2`、`feed-card-1→3`；无 slotId 的 2 条曝光/1 条点击保持 null，只计入管理员）。`ReportController.summary` 的 provider 曝光/点击和 `timeseries` 的 provider 过滤都改为 `mediaMemberId == provider.memberId`；admin 全量、advertiser 自身口径不变。
- **数据迁移**：`ALTER TABLE impression/click ADD COLUMN media_member_id bigint`；回填 impression 216 行、click 19 行。
- **验证（API）**：修复后 admin imp=216 clk=20 spend=32；`provider`（新闻头条）imp=94 clk=9 spend=18；`provider_feed`（微光信息流）imp=120 clk=10 spend=14。点击日趋势：provider 12-14=2、12-18=2、12-19=5；provider_feed 仅 12-19=10；曝光日趋势也分别按媒体分开了。再走一次 `/feed/api/events/click` 后，只有 provider_feed 的 clk 从 9→10，admin 19→20，provider 不变（9），证明新事件归属也生效。
- **说明**：这是阶段二「报表口径修正」的提前修复（否则阶段一无法验收）；阶段二其余部分（计费校验/幂等/预算、签名、无效 token、自动化测试）尚未开始。

## 10. 本地多站浏览器账号隔离（2026-12-19）

- **现象**：截图里 Chrome 密码保存提示同时列出 `admin / advertiser / merchant / provider / demo` 等所有账号。四个站都从 `http://localhost/shop|platform|news|feed` 访问，同属一个 origin；Chrome 密码管理器按站点保存，无法用 URL 路径隔离。应用自身的登录状态本来就是按站 key 分开的（`shop_token`、`news_token`、`feed_token`、`platformToken`），不是账号串站。
- **本地推荐**：改用四个直接端口（不同 origin）：
  - 电商 `http://localhost:8081/`
  - 广告平台 `http://localhost:8082/`
  - 新闻媒体 `http://localhost:8083/`
  - 信息流 `http://localhost:8084/`
  已实测四个端口均能正常登录，浏览器 localStorage 互不可见：8081 只有 `shop_token`、8082 只有 `platformToken`、8083 只有 `news_token`、8084 只有 `feed_token`；console error 0。旧 `localhost`（80 端口）保存的混合账号可在 Chrome 密码管理器中删除。
- **端口模式素材修复**：原来上传素材只由电商后端提供，新闻/信息流在 :8083/:8084 直接引用 `/uploads/...` 会 404。已在新闻/信息流前端加 `mediaAssetUrl`：仅直接端口模式把 `/uploads/...` 指向同一主机的电商 `:8081`；nginx 80 路径模式与生产子域名的相对路径不变。实测 8083/8084 的已审核上传素材广告图片地址为 `http://localhost:8081/uploads/…jpg`，两个站 `naturalWidth=700`。
- **其他办法**：如果仍用 `http://localhost/shop/...` 路径模式，可用四个独立的 Chrome 用户配置（Profile）让密码库互不共享。线上若用子域名，Chrome 可能把同一可注册域的子域视为同站共享已保存凭据；需要浏览器层面隔离时用独立 Profile 或独立域名。

## 11. 阶段二验证记录（2026-12-19，待用户验收）

### 11.1 改动摘要

- **计费一致性（`BillingService`、`TrackingController`）**：
  - `requestId`、`slotId`、`adId` 必填并校验（缺失/非法 → `INVALID_REQUEST`）；新增 `AD_NOT_ACTIVE`（仅 APPROVED 可记账）、`INVALID_MEDIA`（`X-Api-Key` 必须对应 `MEDIA` 类型会员）、`BUDGET_EXHAUSTED`；保留 `OK` / `DUPLICATE` / `AD_NOT_FOUND`。
  - `BillingService` 改为单实例 `billingLock` + `TransactionTemplate`：查重、写事件、扣费、写结算在同一事务内，锁覆盖到事务提交；`impression` / `click` 的 `request_id` 唯一约束作为兜底（捕获 `DataIntegrityViolationException` 返回 `DUPLICATE`）。
  - 预算不足时按剩余预算截断 `amount`，广告预算永不为负；CPC 每次有效点击扣费，CPM 每累计 1000 次曝光触发一次结算；预算 ≤0 后拒绝新事件。事件写入 `mediaMemberId` 来自合法 MEDIA Key。
- **身份与签名（`EventController`、`AdServeController`、平台 `SignatureFilter`、四站 `ApiSigner`/`CrossSiteClient`）**：
  - `browse` 与 `serve`：token 非空但验签失败直接 `401`；空 token 保留旧 uid 演示路径。
  - 平台 `SignatureFilter` 只保护 `POST /api/events/browse`、`GET /api/ads/serve`、`POST /api/events/impression`、`POST /api/events/click`（OPTIONS 放行；`identity/*` 等浏览器直连接口不要求签名）。secret 一律从 `MemberRepository.findByApiKey` 读取，未知/缺失 Key 返回 401，不再回退 `selfSecret`。
  - `ApiSigner` 校验时间戳 ±5 分钟；签名串加入规范化 query string（参数 decode 后重新编码并按字典序排序），四站副本与四个 `CrossSiteClient` 同步。
- **报表口径**：沿用 `be5014b` 的 `mediaMemberId` 归属与 `summary` / `timeseries` 媒体过滤，本轮复验。

### 11.2 构建与部署

- 四站前端未改动；四个后端 `mvn -q -DskipTests package` 均退出码 0。
- 四个新 jar `docker cp` 注入并重启容器；`http://localhost/platform|shop|news|feed/` 均 200；应用日志无 ERROR。

### 11.3 验证证据（Node 真实 HTTP 脚本，39/39 PASS）

- **签名边界**：无签名/无 Key 调平台 serve → 401 `{error:"missing api key"}`；未知 Key → 401；过期时间戳（>5 分钟）→ 401 `{error:"invalid signature"}`；篡改 query → 401；合法签名 + 空 token → 200 `identifiedBy=manual`；`/api/identity/users` 不签名仍 200；`/api/identity/login` 不签名 200。
- **token 边界**：平台 serve 带非空无效 token → 401 `token 无效或已过期`；平台 browse 带非空无效 token → 401；空 token browse → 200 `identifiedBy=manual`；有效消费者 token（`stage1_62n9o`，U009）→ 200 `identifiedBy=token, uid=U009`。
- **计费校验**：空 requestId / 空 slotId / 非法 adId → `INVALID_REQUEST`；未知广告 999999 → `AD_NOT_FOUND`；未审核广告 → `AD_NOT_ACTIVE`；`ecommerce-key`（ECOMMERCE 会员，非 MEDIA）→ `INVALID_MEDIA`。
- **CPC 幂等 + 预算截断**：预算 10、出价 3：首点 OK，重复 requestId → `DUPLICATE` 且预算仍 7、结算 1 笔 3；后续点击预算 7→4→1→0，4 笔结算金额 `[3,3,3,1]`、合计 10；再点击 → `BUDGET_EXHAUSTED`。
- **并发幂等**：新广告预算 10 出价 3，10 个并发同 requestId 点击 → 1 个 `OK` + 9 个 `DUPLICATE`；预算 7、仅 1 条事件/1 笔结算 3。
- **CPM 阈值 + 截断**：预算 7、出价 10；前 999 次曝光均 OK 且未结算（预算 7、0 笔结算）；第 1000 次曝光触发 1 笔 `CPM amount=7 impressions=1000`，预算 0；第 1001 次曝光 → `BUDGET_EXHAUSTED`。
- **报表归属复验**：新增一条新闻媒体曝光 + 一条微光媒体点击（同一测试广告）：新闻媒体主 `impressions +1, clicks 不变`；微光媒体主 `clicks +1, impressions 不变`；管理员 `impressions +1, clicks +1`；spend 新闻 38→38、微光 14→16、管理员 52→54；两媒体主 `/report/timeseries` 均 200 且按本媒体过滤（2026-12-19：新闻 imp 1043/clk 10，微光 imp 62/clk 11，数字含本轮测试事件与后续链路测试增量）。
- **真实跨站链路**：新闻/信息流前端代理 `/news|feed/api/ads/serve` 返回实际广告且非 degraded；经新闻代理 `POST /news/api/events/impression` → `{result:"OK"}`，经微光代理 `POST /feed/api/events/click` → `{result:"OK"}` 且生成 media=3 的结算；电商 `POST /shop/api/browse`（U009，产品 1，带消费者 token）→ `{ok:true, synced:true}`，证明四站 Java `CrossSiteClient` 与平台验签一致。

### 11.4 测试残留（本地库）

- 本轮新建广告（均为管理员 token 创建、用于测试，标题以「阶段二-」开头）：`阶段二-未审核广告`（PENDING）、`阶段二-CPC预算10`（已耗尽）、`阶段二-并发幂等`（预算 7）、`阶段二-CPM预算7`（已耗尽，含 1000 条曝光）、`阶段二-报表归属`（预算减少中）。
- 额外兴趣标签：U001 增加 `stage2-manual-check`；U009 增加 `stage2-token-check`、`素材测试` 原有等；U009 新增浏览事件（productId=1）。
- 新增请求均带北京时间（`created_at` 17:5x–18:0x 左右），未重复做时间迁移；`provider` / `provider_feed` / `admin` token 已因验证登录轮换。

### 11.5 阶段二验收反馈（2026-12-19）

- **反馈**：兴趣档案的权重没有按从大到小排序。
- **复现**：`GET /api/admin/users/U009/interests` 返回顺序为 `[1.0, 2.0, 2.0, 2.0, 10.0]`；根因是 `UserInterestRepository.findAllByPlatformUid` 本身无排序，`InterestService.allInterests` 直接返回。
- **修复（`fb9d33a`）**：`InterestService.allInterests` 按 `weight` 降序排序（null 视作 0），权重相同按 `id` 升序稳定排序；接口结构与字段不变。
- **验证**：重建并注入平台 jar 后，`U009` 返回 `[10.0, 2.0, 2.0, 2.0, 1.0]`，`U001` 返回 `[18.0, 10.0, 10.0, 10.0, 7.0, 3.0, 2.0, 2.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0]`，均降序；兴趣档案表格直接按接口顺序渲染。

### 11.6 阶段二验收反馈（2026-12-19）

- **反馈**：投放工作台「新建投放」的素材字段需要同时支持填写 URL 或上传投放图片。
- **修复（`8528230`）**：`AdvertiserWorkbench.jsx` 素材项文案改为「素材（URL 或投放图片）」，新增「上传投放图片」按钮（≤5MB，jpg/png/gif/webp/bmp），经 `ecommerceApiBase()/ads/upload` 上传到电商后端（复用 `POST /api/ads/upload`，无后端改动、无新依赖），上传成功后回填素材 URL 并显示预览；`console.css` 增加上传进度条样式 `c-upload-progress`。未改动共享前端源文件。
- **验证**：`npm run build`（平台前端）+ `mvn -DskipTests package` 并注入平台 jar。API：8081 上传 200、nginx `/uploads/...` 200、跨域 OPTIONS 200。浏览器 CDP 实测：弹窗显示新文案与上传按钮；选择图片后素材输入框自动填入 `/uploads/1797675085530_pixel.png`，预览图片加载成功（naturalWidth>0），无 JS 异常。测试上传文件已删除。

### 11.7 阶段二验收反馈（2026-12-19）

- **反馈**：新建投放弹窗的「计费方式」点击 CPC/CPM 没有选中效果。
- **根因**：`console.css` 把 `.ant-segmented-thumb { display: none; }` 隐藏了；antd Segmented 依赖 thumb 的过渡动画结束来清除 `thumbShow`，thumb 被 `display:none` 后过渡结束不触发，切换后 `ant-segmented-item-selected` 选中类一直缺失，下划线和加粗都不出现（表单值其实已更新）。
- **修复（`df4a3e7`）**：不再隐藏 thumb，改为透明背景 + 底部 `2px` 墨色下划线的 thumb 样式，与选中项下划线一致，`pointer-events: none`；保留滑动动画。
- **验证**：重建平台前端与 jar 并注入。CDP 实测点击 CPM 后 1s 选中类移到 CPM（颜色 `rgb(17,17,16)`、加粗 600、下划线可见），点回 CPC 再切 CPM 均正常；截取表单提交请求确认 `POST /api/advertiser/ads` 载荷 `billingType:"CPM"`（请求经 CDP 拦截中止，未创建测试广告）；无 JS 异常。

### 11.8 阶段二验收反馈（2026-12-19）

- **反馈**：电商和新闻的前端风格没有区分度，电商平台换一个风格。
- **根因**：原电商站走「杂志感精品商城」（暖米白底、衬线标题、墨黑顶栏、朱砂红），与新闻站「报纸编辑风」（纸白底、衬线报头、经典红）在底色和衬线气质上过于接近。
- **修复（`f37be72`）**：电商改为「清新现代生活方式商城」——薄荷冷白画布 `#f2f7f4` + 翡翠绿主色 `#0f8a5f` + 暖橙点缀 `#ff7a3d`、白色轻盈顶栏、大圆角胶囊控件与柔和绿调阴影；新增 `ecommerceTheme`（AntD 绿/橙 token、圆角、胶囊 Segmented）。首页改为深绿渐变 Hero「好物，一眼心动」+ 三张渐变装饰卡 + 白色筛选工具条 + 胶囊分类；商品卡改为封面角标/分类胶囊/价格与「查看详情」底栏；详情页改为大图 + 权益胶囊 + 绿色主按钮；消费者登录页与商家登录页改为绿色渐变视觉 + 白色圆角卡片。改动仅作用于 `body[data-site="ecommerce"]` 与 `themeFor('ecommerce')`，同步脚本已更新各站 `src/shared/` 副本；新闻/信息流/平台视觉与逻辑不变。另给电商商家端表格加 `scroll={{ x: 'max-content' }}`（避免 390px 横向溢出）并修 `.shop-brand-mark` 继承顶栏 64px 行高导致的字形偏移。
- **验证**：`node scripts/sync-frontend-shared.mjs` 后共享源与四站副本哈希一致；`ecommerce/frontend npm run build` + `mvn -DskipTests package` + 注入电商 jar 并重启。CDP 实测（无头 Chrome）：
  - 消费者登录页 / 首页 / 商品详情：桌面 1440 与 390px 均无横向溢出；首页 8 张商品卡、Hero 深绿渐变、白色顶栏、商品图加载正常；详情自动上报仍显示「✓ 已自动上报浏览」，图片 `naturalWidth>0`。
  - 商家登录页 / 商品管理 / 广告投放：桌面与 390px 均无横向溢出（修复前 Tab 表格使页面 `scrollWidth` 495 > 390），表格 8 行商品正常，切换「广告投放」后表格与投放数据正常显示。
  - 两组浏览器验证 console error 均为 0；四站 HTTP 200。新闻/信息流前端未重建，其共享副本只随源同步、样式仍由各自 `body[data-site]` 隔离。

### 11.9 阶段二验收反馈（2026-12-19）

- **反馈**：① 商城顶栏的「消费者 / 商家」切换不必保留；② 首页绿色 Hero 横幅太大，有点喧宾夺主。
- **修复（`f97f070`）**：
  - 移除电商顶栏的 `Segmented` 身份切换（及对应 `.shop-header .ant-segmented` 样式）。消费者登录页的「我是商家，前往商家登录」入口保留；商家退出后回到商家登录页，仍可点「我是消费者，前往消费者登录」返回；消费者退出后回到登录页再进商家入口。两套 token 仍分开存储。
  - Hero 改为紧凑横幅：桌面 `padding: 22px 28px`、圆角 20px、标题 `clamp(24px, 2.3vw, 30px)`、说明 12.5px、权益胶囊缩小、右侧装饰卡缩为两张小卡（104×62 / 96×56，去掉第三张避免遮挡文字）；移动端 `padding: 16px`、标题 22px、隐藏权益胶囊与装饰卡。商品列表重新成为首屏主体。
- **验证**：`node scripts/sync-frontend-shared.mjs` 同步；`ecommerce/frontend npm run build` + Maven 打包 + 注入并重启电商容器。CDP 实测：
  - 桌面消费者首页：顶栏 `.shop-header .ant-segmented` 数量 0，Hero 高度 168px（原约 300px 量级），8 张商品卡正常，无横向溢出。
  - 390px 首页：Hero 高度 127px、标题 22px，无横向溢出，首屏可直接看到筛选区与第一张商品卡。
  - 流程回归：消费者退出 → 登录页仍有「我是商家，前往商家登录」→ 商家登录页 → 进入商家工作台（8 行商品，顶栏切换数量 0）→ 退出商家 → 回到商家登录页 → 点「我是消费者，前往消费者登录」→ 返回消费者登录页；全程无 JS 异常。

## 12. 阶段三验证记录（2026-12-20，待用户验收）

### 12.1 后端自动化测试（17/17 PASS）

- 命令：`.tools/apache-maven-3.9.9/bin/mvn -f ad-platform/backend/pom.xml test`（复用 `spring-boot-starter-test` + `application-dev.yml` H2，未新增依赖）。
- 结果：`Tests run: 17, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。
- 测试文件与覆盖：

| 文件 | 例数 | 覆盖 |
|---|---|---|
| `ad-platform/backend/src/test/java/com/example/adplatform/BillingServiceTest.java` | 6 | 非法输入无副作用；CPC 同 `requestId` 顺序/并发幂等；曝光幂等且 CPC 不扣费；预算截断与正好用完；CPM 每 1000 次曝光结算并封顶 |
| `ad-platform/backend/src/test/java/com/example/adplatform/config/ApiSignerTest.java` | 3 | 规范化 query（顺序/百分号/null/空串）；篡改 query/body/secret 失败；±5 分钟时间窗与非法时间戳 |
| `ad-platform/backend/src/test/java/com/example/adplatform/ReportOwnershipTest.java` | 3 | 同一广告跨两媒体事件：`summary` / `timeseries` / `settlements` 对 provider 按 `mediaMemberId` 过滤，admin 全量、advertiser 正常 |
| `ad-platform/backend/src/test/java/com/example/adplatform/SignatureAndIdentityTest.java` | 5 | 过滤器层缺 Key/未知 Key/篡改/过期 401；OPTIONS 与 `identity/*` 不受签名保护；`serve` 与 `browse` 的有效 token / 无效 token / 空 token 三分支 |

- 实现注意：MockMvc 必须用 `.queryParam()` 构造查询串，`.param()` 只写 parameter map、不写 `getQueryString()`，会让 `SignatureFilter` 验签失败（首轮 3 例 401 即此原因，已修正）。

### 12.2 构建与配置

- `node scripts/sync-frontend-shared.mjs`：四站 `src/shared/` 各同步 7 个文件。
- 三站前端（`ad-platform` / `news-media` / `feed-media`）原缺失 `node_modules`，用 `npm ci --no-audit --no-fund` 按锁文件安装（各 157 包），电商原有依赖可复用。
- 四前端 `npm run build` 均通过；四后端 `mvn -DskipTests package` 均通过；`docker compose config --quiet` 通过。构建产物只有 Vite chunk >500kB 警告，无错误。

### 12.3 浏览器主链回归（四端口独立 origin）

- 电商：新注册 `stage3_verify_20261220`（平台 uid `U010`）→ 进入「旗舰智能手机 Pro」详情，未点任何按钮即产生 `POST /shop/api/browse` 200、`{"ok":true,"eventId":50,"synced":true}`，页面显示「✓ 已自动上报浏览」。
- 新闻：同一账号登录 → `GET /news/api/ads/serve?uid=U010&token=…&slotId=news-banner-1` 200，响应 `identifiedBy=token`、广告「旗舰手机 Pro 限时特惠」、`matchReason=兴趣标签: 手机`；点击广告后 `impression` 与 `click` 均 200，click 响应 `{"result":"OK"}`。
- 信息流：同一账号登录 → 展示同一相关广告；点击后 `impression` / `click` 均 200、click `{"result":"OK"}`。
- 平台：`admin` 登录后 `/overview` 显示注册用户 10；结算单 `total=30`，最新两条为 id 29（新闻头条 / media 2 / 2.0 / 21:12:45）与 id 30（微光信息流 / media 3 / 2.0 / 21:13:28），与两次点击时间一致。
- 归属隔离：`provider` 17 条结算全为 media 2，`summary` imp=1100 / clk=15 / spend=40；`provider_feed` 13 条全为 media 3，`summary` imp=123 / clk=13 / spend=20。
- 三组浏览器验证（电商、新闻、信息流/平台）console error 均为 0。

### 12.4 390px 窄屏回归与新闻站修复

- 平台六页（`#/overview`、`#/members`、`#/review`、`#/interests`、`#/ads`、`#/settlements`）在 390px 下 `documentElement.scrollWidth == innerWidth == 390`，无横向溢出。
- 电商首页与详情页、信息流首页均无横向溢出。
- **新发现并修复**：新闻首页在 390px 下 `scrollWidth=612`，定位到 `.news-filters .ant-segmented` 宽 604px（12 个分类胶囊不换行也不滚动）。修复 `shared/frontend/site-styles.css`：给 `body[data-site="news"] .news-filters .ant-segmented` 加 `max-width:100%; overflow-x:auto`，`.ant-segmented-group` 保持 `flex-wrap:nowrap`。随后运行同步脚本、新闻前端 `npm run build`、新闻后端 `mvn -DskipTests package`、`docker cp` 注入 `ad-system-news-media-1` 并重启；复验 `innerWidth=390`、`scrollWidth=375`、`overflow=false`，Segmented 自身 `scrollWidth=602 / clientWidth=359`（内部横向滚动）。CDP 设备覆盖已清除。

### 12.5 文档、残留与回滚

- 阶段三提交：`9f33bf7`（`git push origin main` 已完成）。
- 文档：`README.md` 改为整页登录门 / 进详情自动上报 / 签名与时间窗 / 新增账号说明；`AGENT_HANDOFF.md` 同步阶段三状态；本文件新增 §12 并更新进度表。
- 本轮本地测试残留：消费者 `stage3_verify_20261220`（U010）及其浏览事件、两条新闻/微光点击结算（id 29/30）；新闻容器已注入阶段三新 jar（非完整镜像构建）。不清库、不做时间/归属二次迁移。
- 回滚：阶段三全部为源码、测试、样式与文档改动，无破坏性 DB 操作；异常时 `git revert <阶段三提交>` 即可。样式回滚仅影响新闻 390px 分类栏，其余行为不变。
- 线上部署仍不在本轮范围，由用户在服务器执行 `bash ~/deploy-update.sh` 并回贴验证结果；升级线上时仍需按 §7.2 做一次性时间迁移与媒体归属回填，且四站签名协议要求四个后端同步更新。

### 12.6 数据真实感反馈修复（2026-12-20，用户验收反馈）

- 用户反馈：图书等品类多张商品复用同一张「黄花+书」照片，要求「起码一种类型 8 个不一样」；电商查看详情后返回会回到首页，分页/筛选状态丢失。
- 根因：`ProductService.applyRealProduct`、`news-media/SeedData.applyRealArticle`、`feed-media/SeedData.applyRealPost` 都用 `i % 8 + 1` 选图，而品类/栏目也由 `i % 8`（或 `i % TOPICS.length`）决定，导致同一品类永远取同一张；同时 `App.jsx` 在详情渲染时条件卸载 `ProductList`。
- 修复：
  - 图片索引改为按「同一品类第几件」循环：电商 `i / CATALOG.length % 8 + 1`，新闻/信息流 `i / TOPICS.length % 8 + 1`。
  - 重新下载并替换 120 张 Pexels 本地照片；电商数码 8 张覆盖手机/笔记本/耳机/手表/相机/平板/键盘/音箱，图书 8 张为不同阅读场景；新闻/信息流各栏目同样按主体差异重选。
  - 电商 `ProductList` 保持挂载，详情显示时仅 `display:none` 隐藏列表，返回后页码/筛选状态不重置。
- 验证：三站前端 `npm run build`、三个后端 `mvn -DskipTests package` 均通过；jar 注入并重启 `ad-system-ecommerce-1` / `ad-system-news-media-1` / `ad-system-feed-media-1`；接口复核三站各 500 条，电商每类 8 张新图、新闻 6 栏目各 8 张、信息流 6 主题各 8 张；120 张图片 HTTP 200，文件哈希每类 8/8 唯一、无跨目录重复。CDP 实测：从第 2 页进入图书详情后点击「返回精选」，分页仍为 `2 / 42`，商品列表未重置；图书分类首屏 4 张图片明显不同；console error 0。
- 本轮提交：`5379eb2`（`git push origin main` 已完成）。
- 线上仍未部署；按用户服务器流程 `bash ~/deploy-update.sh` 执行后再回贴验收结果。

### 12.7 阶段三验收反馈：真实互动与阅读计数（2026-12-22）

- **用户反馈**：页面上的转发、评论、赞和新闻阅读数都是种子数据，真实用户操作后这些数据不会变化。
- **根因**：
  - 信息流 `PostCard` 的「转发/评论/赞」按钮没有任何 `onClick` 处理，且「转发」错误地显示 `item.likes`；后端没有互动接口、没有互动表，也没有持久化字段区分 `shares`。
  - 新闻 `views` 只读种子值，打开详情不发任何请求。
  - 两站 `SeedData.upgradeLegacyGenerated` 的条件 `legacy || cover.startsWith("covers/real/")` 会在每次启动时重写已真实化的行，重置 `likes/comments/publishedAt`（新闻还有 `views`）。
  - 评论按钮此前显示的是种子伪造评论数，与真实评论明细不一致。
- **修复**：
  - **信息流后端**：新增表/实体 `content_like`、`content_share`、`feed_comment` 及对应 Repository；`Content` 新增 `shares` 列（真实转发数）与 `@Transient likedByMe/sharedByMe`；新增 `FeedInteractionService` 与 `PlatformIdentity`（调用平台 `/api/identity/me` 校验登录 token 取得可信 `uid/username`）。`ContentController` 新增：
    - `POST /api/content/{id}/like`、`POST /api/content/{id}/share`：同一用户可切换，`content_id+uid` 唯一约束防重复；计数在事务内用原子 JPQL 增减（`likes`/`shares`）。
    - `GET /api/content/{id}/comments`、`POST /api/content/{id}/comments`：评论 1–500 字；`comments` 计数改为等于真实 `feed_comment` 行数（`ContentRepository.setComments` + `FeedCommentRepository.countByContentId`）。
    - 列表接口接收 `token`，返回当前用户 `likedByMe/sharedByMe`；无效 token 调写接口返回 401，空评论 400。
  - **信息流前端**：`PostCard` 接入赞/转发切换（加载态、`.is-active` 选中态）、评论弹窗（加载列表、空态、发布评论、toast）；所有操作成功后通过 `patchItem` 更新当前列表；点赞/转发/评论与点赞图标使用真实值。
  - **新闻**：后端 `ContentRepository.incrementViews`（原子 `views+1`）与 `POST /api/content/{id}/view`（`@Transactional`、平台身份校验、401/404）；前端 `openDetail` 在所有入口（列表、热榜、编辑推荐）打开详情时上报一次，并把最新 `views` 同步回详情与列表。
  - **种子数据**：两站 `upgradeLegacyGenerated` 改为只在 `legacy` 旧模板行命中时改写，不再每次启动重写 `covers/real/` 真实行（真实计数重启保留）；信息流 `backfill()` 首次给老库补 `shares` 演示基线（10..269），`applyRealPost` 给新行设置 shares 种子、comments 初始 0；新闻 `applyRealArticle` 保留演示 views 初始值。
  - **本地数据一次性对齐**：`UPDATE content c SET comments = (SELECT count(*)::int FROM feed_comment f WHERE f.content_id = c.id);`（本地只执行一次；线上部署时也需按 §7.2 执行）。
- **验证（真实 HTTP）**：
  - 用 `stage1_62n9o / Test123456`（U009）经 `/api/identity/login` 取 token。
  - 信息流 content 12：点赞 `50→51`，再点回到 `50`；转发 `217→218`；新增评论 id=1（作者 `stage1_62n9o`）；无效 token 401，空评论 400。
  - 新闻 content 5：`views 800→801→802`；无效 token 401。
  - 持久化：重启 feed/news 容器后 content 12 仍 `51 赞 / 1 条真实评论 / 218 转发`，`likedByMe/sharedByMe=true`；新闻 5 `views=802`（再次浏览器操作后为 804）保持不变，确认种子不再覆盖真实计数。
- **验证（真实浏览器，无头 Chrome，新 profile）**：
  - 微光信息流第 3 张卡（content 14，初始 `108 赞 / 0 评论 / 251 转发`）→ 点「赞」变 `109 赞`（active）；点「转发」变 `252 转发`（active）；点「评论」弹窗初始为空 → 输入并发布 → 弹窗显示 1 条评论、卡片变 `1 评论`、toast「评论已发布」。
  - 新闻首条打开详情：列表与详情「阅读」均由 `803→804`；控制台 0 error。
  - 实机截图：`design-proposals/final/stage3-feedback-feed-interaction.png`、`design-proposals/final/stage3-feedback-news-view.png`。
- **口径说明**：`likes`/`shares` 仍保留演示基线（种子/回填初值），真实点赞/转发在基线上增减并持久化；`comments` 已完全等于真实评论明细条数（现存 500 条演示动态评论起点均为 0，除测试触发的真实评论）。
- **本地测试残留**：`content 12`（51 赞/1 评论/218 转发）、`content 13`（80 赞/1 评论/235 转发）、`content 14`（109 赞/1 评论/252 转发）；`feed_comment` id 1/2/3 均为 U009 的测试评论；news content 5 `views=804`。均只在本地库，不清库、不重置。

## 第四阶段（4A–4C）记录索引

第四阶段独立计划、验收反馈与验证记录在 `PHASE4_PLAN.md`：§8（4A 广告位管理 + 四轮反馈）、§9（4B 投放控制/频控/报表 + 真实兴趣标签下拉反馈）、§10（4C 浏览补报/幂等、29 例自动化测试、3→4 迁移）。3→4 线上迁移步骤见 `UPGRADE_3_TO_4.md`。截至 2026-12-22：4A、4B、4C 均已用户验收通过（2026-12-22），第四阶段全部完成；线上尚未部署最新代码。

## 附：答题框可直接使用的题目和内容简介

**题目：多站点广告精准投放生态圈的设计与实现。**

本项目基于 Spring Boot、React 与 PostgreSQL，实现电商网站、广告平台、新闻媒体与信息流媒体四个相互独立的站点，各站独立数据库、通过 HTTP 接口协作。电商商家可管理商品并创建广告（素材、预算）提交审核；管理员可管理会员、审核广告并维护用户兴趣档案；平台按用户浏览兴趣完成精准分发并按 CPC/CPM 计费结算。媒体网站携用户标识请求广告并回传曝光、点击，用户在电商浏览商品后可在媒体站看到相关广告，形成完整可演示、可验证的精准投放闭环。
