# 精准广告投放系统

一个模拟「电商商家 → 广告平台 → 媒体网站」三方生态的期末项目。核心效果：**同一个用户在电商网站浏览了什么，访问媒体网站时就看到相关广告**。

## 技术栈

- 后端：Spring Boot 3.2.5 + Java 17 + Spring Data JPA
- 数据库：PostgreSQL（生产/Docker）/ H2 内存库（本地 dev profile）
- 前端：React 18 + Vite 5 + Ant Design 5
- 部署：Docker Compose（4 个应用容器 + 4 个 PostgreSQL 容器 + Nginx）

## 四个相互独立的站点

| 站点 | 目录 | 端口 | 数据库 | 职责 |
|---|---|---|---|---|
| 电商 | `ecommerce/` | 8081 | ecommerce | 商品、浏览行为上报、商家创建广告 |
| 广告平台 | `ad-platform/` | 8082 | adplatform | 会员、角色、审核、画像、广告分发、计费结算、报表 |
| 新闻媒体 | `news-media/` | 8083 | newsmedia | 新闻内容 + 横幅广告位 |
| 图文媒体 | `feed-media/` | 8084 | feedmedia | 信息流 + 原生广告卡片 |

四个站点各有独立数据库，彼此**不共享后台数据库**，跨站通信一律通过带 API Key/HMAC 签名的 HTTP 接口（后端调后端，规避浏览器跨域）。

## 一键启动（Docker Compose）

国内网络拉不动 Docker Hub 时，需先给 Docker Desktop 配镜像加速（设置 → Docker Engine，加入 `registry-mirrors`；本机已配置 `docker.m.daocloud.io` 与 `docker.1ms.run`），然后：

```bash
docker compose up --build
```

该命令会拉起 4 个应用容器 + 4 个 PostgreSQL 容器 + 1 个 Nginx，共 9 个容器。首次构建需拉取基础镜像并编译四个前后端，耗时较长。

启动后访问：

- 电商：`http://localhost/shop/`
- 广告平台：`http://localhost/platform/`
- 新闻媒体：`http://localhost/news/`
- 图文媒体：`http://localhost/feed/`

也可直接用各站端口访问（如 `http://localhost:8081/`）。Swagger 文档：`http://localhost:8081/swagger-ui.html`（其余站点端口同理）。

## 本地 PostgreSQL（无 Docker 时）

本项目已在本地用**免服务的 PostgreSQL 16.4** 验证通过，数据存放于工作区 `.pgdata/`，不注册系统服务、不需要管理员权限。

### 准备二进制

winget 安装的 PostgreSQL 在本机因 UAC 交互未完成（`lib/` 目录为空），因此采用官方二进制 zip：

1. 下载 `https://get.enterprisedb.com/postgresql/postgresql-16.4-1-windows-x64-binaries.zip`（约 324MB）
2. 解压到 `.tools/pgsql/`，使路径为 `.tools/pgsql/pgsql/bin/postgres.exe`
3. 初始化并启动（两个终端）：

```bash
# 终端 1：启动数据库（首次会自动 initdb 并设置密码 postgres）
bash scripts/start-local-pg.sh

# 终端 2：建四个库
bash scripts/init-dbs.sh
```

数据库：`localhost:5432`，用户 `postgres`，密码 `postgres`，四个库 `ecommerce`/`adplatform`/`newsmedia`/`feedmedia`。

### 用 PostgreSQL 启动四个站点

去掉 `--spring.profiles.active=dev`（dev profile 用 H2），直接启动 jar 即连 PostgreSQL：

```bash
java -jar ecommerce/backend/target/ecommerce-0.0.1-SNAPSHOT.jar --platform.url=http://localhost:8082
java -jar ad-platform/backend/target/adplatform-0.0.1-SNAPSHOT.jar
java -jar news-media/backend/target/newsmedia-0.0.1-SNAPSHOT.jar --platform.url=http://localhost:8082
java -jar feed-media/backend/target/feedmedia-0.0.1-SNAPSHOT.jar --platform.url=http://localhost:8082
```

### Docker 说明

Windows 家庭版的 Docker Desktop 依赖 WSL2。若本机 WSL 被安全策略禁用，Docker 无法安装/启动，用上面的本地 PostgreSQL 方式即可完成同等验证；`docker-compose.yml` 配置本身保持可用，在支持 Docker 的环境一键启动。

## 本地开发启动（H2 内存库，无需 PostgreSQL）

逐个站点启动后端（使用 H2 内存库）：

```bash
# 在项目根目录，先构建
.tools/apache-maven-3.9.9/bin/mvn -q -DskipTests package -f ecommerce/backend/pom.xml
# 启动（dev profile 启用 H2）
java -jar ecommerce/backend/target/ecommerce-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

广告平台、新闻站、信息流站同理，分别使用各自 `target/` 下的 jar。媒体站启动时需要加 `--platform.url=http://localhost:8082`。

前端开发模式（可选）：进入各站 `frontend/`，执行 `npm install && npm run dev`；Vite 会把 `/api` 代理到本站点后端。

## 演示步骤（核心：精准投放）

四站都是整页登录门，**同一个消费者账号在每站分别登录**（登录态按站隔离：`shop_token` / `news_token` / `feed_token` / `platformToken`）。推荐用直接端口访问，浏览器不会把四站密码混在一起保存。

1. **注册/登录消费者**：打开电商站（`http://localhost:8081/`），点「注册」创建会员（如 `demo1 / Test123456`），或登录已有账号。页面不再有手填 uid 的「演示用户」。注册成功后会出现「选择你感兴趣的话题」引导（1–10 个真实标签，可搜索、可跳过）；不选时广告按页面上下文/公平探索展示。
2. **浏览商品（自动上报）**：点开「旗舰智能手机 Pro」，进入详情后无需再点按钮，页面自动上报浏览并显示「已自动上报浏览」；再浏览一次「无线蓝牙耳机」。
3. **看精准广告**：分别打开新闻站（`http://localhost:8083/`）和图文站（`http://localhost:8084/`），用同一消费者账号登录。两站广告位都会展示与浏览兴趣相关的广告，并标注匹配理由（如「兴趣标签: 手机」）。
4. **曝光与点击**：点击媒体站广告，会回传曝光和点击，平台按 CPC/CPM 生成结算单；媒体主只看到所属媒体的结算与报表，管理员看全部。
5. **改画像看变化**：登录广告平台（`http://localhost:8082/`），用 `admin / 123456` 进入「兴趣档案」，调整该用户标签权重，媒体站推荐随之变化。
6. **对照实验**：换一个没有浏览记录的新账号登录媒体站：既无兴趣也未选栏目/话题时进入公平探索轮播（不再固定按最小 ID 或最高出价）；注册后选兴趣标签，或在新闻选栏目/信息流选话题提供上下文，即进入相关候选按综合分排序；回到原账号又变成兴趣相关广告。
7. **真实互动**：在信息流对动态点「赞」「转发」「评论」，按钮数字会实时变化并写入数据库（同一账号可再次点击取消赞/转发；评论弹窗展示真实评论，发布后评论数 +1）；在新闻打开文章详情，「阅读」数 +1，返回列表同步更新。刷新页面或重启服务后计数保持。演示内容的初始点赞/转发为种子基线，真实操作在基线上增减；评论数等于真实评论明细条数。

## 媒体主：广告位管理（第四阶段 4A）

- **广告位编辑在广告平台**：用平台媒体主账号登录广告平台（`http://localhost:8082/` 或 `http://localhost/platform/`），登录后默认进入「广告位管理」（`#/slots`）；平台也提供「结算中心」。
  - 新闻头条：`provider / 123456`（member 2）
  - 微光信息流：`provider_feed / 123456`（member 3）
- 媒体主后台可查看本站全部广告位，新增/修改名称与尺寸、启用或停用；**新增/编辑时必须选择真实「展示位置」**：
  - 新闻头条：`首页顶部横幅`、`首页右栏`
  - 微光信息流：`信息流原生卡片`（首条动态后）、`发现页小广告位`（发现页故事栏右侧）
  新增时自动生成平台广告位 ID（`news-slot-…` / `feed-slot-…`）并立即签名同步到广告平台。停用后消费者端不再展示该广告位，历史投放数据保留；不提供删除。
- 消费者页面按广告位绑定的展示位置渲染所有已启用的广告位：新闻顶部横幅（大图横卡）与首页右侧栏（在「今日热榜」之后，紧凑小缩略图卡）；信息流首条动态后的原生广告卡（大卡）与发现页故事栏右侧的小广告卡（紧凑小卡）。不是“随便想把广告放哪就放哪”，也不能用任意坐标。某版位没有启用的广告位时该位置不显示广告、不报错。
- 同页不会重复同一张广告：页面内多个广告位串行请求，已展示广告 id 通过 `excludeAdIds` 传给平台，平台跳过已展示广告后按新综合分取下一候选（见下方「广告排序 v2」；同分/无命中按轮播，例如新闻顶部为手机广告、右栏为轻薄笔记本；信息流大卡与小卡分别为不同广告）。仍不接入 CTR/CVR 模型、质量分、真实 eCPM 竞价或每版位素材比例。
- 新闻/信息流消费者登录页只保留读者入口，不再放媒体主入口（广告位管理统一在广告平台）。
- 平台管理员在广告平台「广告位」页（`#/slots`）只读查看全部已登记广告位及所属媒体；媒体主在 `#/slots` 看到的是可编辑的「广告位管理」。

## 投放控制、频控与广告位报表（第四阶段 4B）

- **投放控制**：平台「投放工作台」（`#/ads`，用 `advertiser / 123456` 或平台 `merchant / 123456` 登录）每条已通过审核的广告新增操作列「暂停 / 加预算」；已暂停的显示「恢复 / 加预算」。暂停为 `APPROVED → PAUSED`，暂停的广告不再被 `/api/ads/serve` 选中；恢复为 `PAUSED → APPROVED`。待审核/已拒绝的广告不能暂停、恢复或加预算；越权操作返回 403，状态不符返回 409。
- **加预算**：`POST /api/advertiser/ads/{id}/topup`，`{ amount }` 为 1–1,000,000 元、最多两位小数，只允许 `APPROVED`/`PAUSED`；成功后预算立即增加。新增 `PAUSED` 状态在平台和电商站同步显示为「已暂停」；**已提交的标题/素材/标签/出价不可编辑**，调整需新建投放，不能靠改内容绕过审核。
- **频控与防自锁兜底（双窗口）**：`eligible0` 为健康候选池仅排除本页 `excludeAdIds`；正常路径 `eligible` 再过滤「最近 1 小时正常下发 >= 2 次」或「最近 24 小时正常下发 >= 5 次」的广告（任一满足即过滤）。配置为 `ad.serve.freq-max-per-hour`（`${AD_SERVE_FREQ_MAX_PER_HOUR:2}`）和 `ad.serve.freq-max-per-day`（`${AD_SERVE_FREQ_MAX_PER_DAY:5}`），旧 `freq-window-minutes` / `freq-max-per-user-ad` 已替换。`eligible` 有相关候选时按综合分选优，无相关候选时公平探索；若 `eligible` 为空，则从 `eligible0` 选择**最久未下发**的广告（从未下发优先，同时间按 ad id 升序），不再看相关性或综合分；`eligible0` 非空就绝不返回空位，只有其为本页去重后为空才返回 `ad:null`。`ad_request_log` 的 `fallback`（boolean、默认 false）标记兜底日志；**1 小时与 24 小时两个频控窗口都只统计 `fallback=false`**，避免兜底计数自锁；最后下发时间仍统计全部日志，因此兜底自身也持续轮换。旧库由 JPA 启动升级列并为历史行补 false，无需手工 SQL。
- **广告位表现**：平台「结算中心」（`#/settlements`，`provider` / `provider_feed` 或 `admin`）在结算单明细下新增表格。`GET /api/report/slots` 返回 `[{slotId, slotName, impressions, clicks, ctr}]`，按事件写入时的 `mediaMemberId + slotId` 汇总曝光/点击并计算 CTR（百分比两位小数）；媒体主只返回本媒体，管理员返回全部。`slotName` 从 `platform_slot` 查，查不到显示 `slotId`；无 `mediaMemberId` 归属的旧测试事件不计入。
- **创建广告的真实兴趣标签下拉**：平台「投放工作台」和电商站「创建广告」弹窗里的「定向标签」改为从真实用户兴趣标签库读取的多选/搜索下拉（显示“标签（N 位用户）”，不能自由手输）。平台接口 `GET /api/advertiser/tags`（ADVERTISER/ADMIN），电商经 `GET /api/ads/tags` 代理；聚合 `user_interest` 的可用标签并过滤脏/历史测试标签（含 `?`，以及本地测试前缀 `stage2-`/`zzz-`）。提交时仍合成为旧的 `targetTags` 逗号分隔字符串，旧广告/分发逻辑不变；下拉带 loading、空选项、失败重试状态。

## 浏览失败补报、测试与迁移（第四阶段 4C）

- 电商浏览事件 `browse_event` 新增 `sync_attempts`、`last_sync_attempt_at`。`POST /api/browse` 首次仍立即上报；平台不可用时本地事件保留 `synced=false`，不阻断浏览。新增定时任务每 60 秒（`browse.sync.retry-ms`，默认 60000，可用 `BROWSE_SYNC_RETRY_MS` 覆盖）扫描 `synced=false`，用事件原 `platformUid`（不再带用户 token）、固定 `requestId=shop-browse-<eventId>` 重发；2xx 后置 `synced=true`，以后不再扫到。
- 平台 `POST /api/events/browse` 支持可选 `requestId`。非空时把 `browse_request_log.request_id` 唯一记录与兴趣权重写入放在同一事务：首次成功累加，重复请求返回 `duplicate:true` 且不再累加兴趣；空 `requestId` 保留旧演示路径。旧数据不补写 requestId/幂等记录。
- 自动化测试：平台 24 例（新增生命周期、频控、slot 归属/报表、浏览幂等），新闻 1 例（阅读 views），信息流 2 例（点赞/转发切换与评论计数一致），电商 2 例（商品写接口 401/403/400 与 CRUD），共 29 例通过。商品写接口无/无效 token 为 401，有效非商家平台身份为 403，参数错误为 400。
- 3→4 迁移见 [UPGRADE_3_TO_4.md](UPGRADE_3_TO_4.md)：`bash scripts/migrate-3-to-4.sh --apply` 幂等执行四个数据库 SQL（只新增表/可空列，不更新旧数据，旧事件归属不回填）；不重跑旧时间 +8h/归属回填；`docker compose config --quiet` 通过。

## 广告排序 v2：兴趣 + 上下文 + 出价（2026-12-23，本地验证通过，待用户验收）

- **实际排序公式**：`总分 = 0.6 × 兴趣归一化分 + 0.2 × 上下文归一化分 + 0.2 × 出价归一化因子`；三项都先归一到 0–1 再排序，原始分仅在后台展示。
  - 兴趣分：`命中正向兴趣权重和 ÷ 用户全部有效正向兴趣权重和`；忽略空标签、含 `?` 的脏标签和非正权重。
  - 上下文分：广告 `targetTags` 与请求 `contextTags` 的 Jaccard（交集数量 ÷ 并集数量）；未传上下文时为 0。新闻取当前选中的栏目（`全部` 不传），信息流取当前选中的话题 `tag`（`全部` 不传）；新闻详情弹窗不另挂广告，不取文章标签。
  - 出价因子：在健康、APPROVED、预算 > 0 的候选池内，CPC 与 CPM **分别**用各自类型最高 `bidPrice` 做相对归一化（`bidPrice ÷ 同类型最高价`，限制 0–1）；无出价/未知类型为 0；只影响排序，不改变 CPC/CPM 扣费与结算。
- **候选池测试残留隔离**：`AdScoreCalculator.candidatePool` 在原有健康过滤之上，排除 `targetTags` 中任一标签以 `zzz-` 或 `stage2-` 开头的整条广告（标签先 trim，与兴趣标签目录的残留前缀口径一致）；不是仅删掉该标签，其余过滤、出价归一化和排序公式不变。
- **相关优先、耗尽探索、按广告位独立轮播**：正常 eligible 中有兴趣命中或上下文命中的候选时，只在相关候选中按综合分选优；没有相关候选时忽略分数/出价并公平探索，允许无关广告补位。同分档与探索均使用 `rotationBase = Objects.hashCode(uid + "|" + slotId) + countByUidAndSlotId(uid, slotId)`，每个广告位独立步进，避免双 slot 每次 +2 且候选数为偶数时只轮到一半；探索在完整候选环上步进并跳过被频控项，避免 eligible 缩短后取模造成饥饿。全部正常候选被频控后改用「最久未下发」兜底，不再执行相关优先/综合分；只要 eligible0 非空就不留空位。
- **上下文透传**：`GET /api/ads/serve` 新增可选 query `contextTags`（逗号分隔 UTF-8，最多取 20 个有效标签；非法/脏标签忽略）；新闻/信息流代理转发该参数，并用 `CrossSiteClient.getExact` 按精确 URI 发送、签同一 raw query，避免 UTF-8/`%` 二次编码导致 401；旧调用不传参数完全兼容。
- **新用户兴趣引导**：注册成功后（新闻/信息流/电商共享注册页）弹出「选择你感兴趣的话题」多选，1–10 个真实标签、可搜索/重试/跳过；普通登录与老账号不弹。新增 `GET /api/identity/interest-options`：目录来源与广告主标签接口相同（过滤脏/历史测试标签），但**只返回当前至少有一条可投广告（APPROVED、预算>0、健康）覆盖的标签**；后续新增真实标签若没有广告不会展示，补上广告后自动出现。当前 18 个真实标签全部有广告覆盖。和 `POST /api/identity/onboarding`（body `{token,tags}`，只接受当前引导选项集中的标签）：每个标签权重 1.0、写入现有审计（operator=`onboarding`、reason=`新用户引导标签`）；仅当账号还没有任何 `user_interest` 时允许，已有兴趣返回 409 不覆盖；无 token 401、非法/重复/超过 10 个标签 400。不新增表/列/迁移。
- **用户档案评分试算**：广告平台 `admin` 的「兴趣档案」页新增「广告评分试算」面板。选中用户后可选择一个上下文标签（清空为 0），查看每条可投候选广告的：兴趣原始分与归一化分/命中标签、上下文原始命中数与归一化分、出价原始值（CPC 元/点击，CPM 元/千次）与归一化因子、加权总分、命中与排序池。数据来自只读管理员接口 `GET /api/admin/users/{uid}/score-preview?contextTag=`；试算不模拟同页去重/频控、不写投放日志；无命中时标明公平探索轮播、相关分只用于观察。
- **已知边界**：质量因子、CTR/CVR 预测、真实 eCPM 竞价和预算 pacing 仍未实现；出价因子是各自计费类型内的相对排序因子，CPC 与 CPM 不构成真实收益可直接比较。
- **频控与轮播回归（2026-12-26，双窗口最新口径）**：平台共 **51 例通过**，覆盖 1 小时内第 3 次过滤、跨过 1 小时但 24 小时内累计第 6 次仍过滤、fallback 日志不占双窗口额度、单相关广告耗尽后探索、兜底最久未下发且不优先相关、全被本页排除才返回空，以及双 slot 各 `2×N` 次覆盖全部 N 条候选。Docker 实测新图书/阅读用户 **U047** 连续 15 次双广告位刷新：30 个响应全部非空且同页不重复，每广告最多出现 2 次，全部为正常日志（无测试残留、无超额频控）；库内 1 小时/24 小时单广告超限数均为 0。

### 种子广告图文与标签覆盖修复（2026-12-23）

- 修正正式种子广告 ad3「无线耳机 音质之选」的素材：从误配的有线头戴式耳机 `/products/real/gadget-03.jpg` 改回真正无线耳机 `/products/3-earbuds.jpg`。已有库启动时仅在标题为「无线耳机 音质之选」且素材仍是旧 `gadget-03.jpg` 时替换，不覆盖用户上传素材。
- 新增正式种子广告「NOVA 智能运动手表 健康监测」：`targetTags=手表,健康,运动`、CPC、预算 500、出价 1.8、素材 `/products/real/gadget-04.jpg`（手腕上的智能运动手表）。补齐此前没有任何可投广告的 **健康** 与 **手表** 两个标签；其余 5 条正式种子广告已逐张核对图文一致（手机、笔记本、咖啡豆、登山包、读书）。种子初始化与已有库升级只补缺，不重复插入、不删除旧数据。
- 当前 `GET /api/identity/interest-options` 的 18 个标签仍全部返回且每个都有可投广告覆盖；`/api/advertiser/tags` 仍返回完整真实标签目录供广告主定向。`POST /api/identity/onboarding` 与引导选项共用“有可投广告覆盖”校验，平台自动化测试增至 41 例（新增覆盖过滤用例与 SeedData 2 例）。

### 七大类广告扩充：每类 10 条（2026-12-26）

- `SeedData.ensureRichSeedAds()` 在原有 7 条正式种子之外幂等补齐 **63 条**，形成手机、电脑、耳机、咖啡、户外、图书、手表 **各 10 条、合计 70 条可投广告**。按“标题 + memberId=1”判重，只补缺、不删旧、不覆盖已有广告；新广告 APPROVED、预算 500–1000，同类与既有种子保持相同 billingType/bidPrice，使同类 10 条综合分一致并走同分轮播。
- 70 条标题与 creativeUrl 均不重复；新增 33 张新闻/信息流实拍素材复制到电商 `products/real`，加上现有商品图后，70 张图片文件内容哈希也全部不同。电商前端重新 build、后端重新 package 并注入 jar，新旧 `/products/...` 图片均可访问。
- `GET /api/identity/interest-options` 仍返回 18 个标签，每标签至少 10 条可投广告覆盖（共享标签更多）；管理端实测每类 10 条、70 个 URL/标题唯一。历史测试广告 ad7/9/12/14/15 继续 PAUSED，不进入候选池。

## 演示账号（广告平台）

| 账号 | 密码 | 角色 | 能看到什么 |
|---|---|---|---|
| admin | 123456 | 系统管理员 | 数据总览、会员管理、广告审核、兴趣档案 |
| advertiser | 123456 | 广告投放商 | 投放工作台、投放报表 |
| provider | 123456 | 广告位提供者（新闻头条） | 新闻头条的收益结算单与报表 |
| provider_feed | 123456 | 广告位提供者（微光信息流） | 微光信息流的收益结算单与报表 |
| merchant | 123456 | 电商商家（在电商站登录） | 商品管理、广告投放 |

## 广告创建与审核流程

1. 在电商站「我的广告」页点击「创建新广告」，填写标题、从真实兴趣标签库多选定向标签、计费方式（CPC/CPM）、预算、出价，可上传素材图片。
2. 广告提交后状态为 `PENDING`，并同步到广告平台。
3. 管理员在平台「广告审核」页通过或拒绝（拒绝可填原因）。
4. 电商站「我的广告」页点击「刷新状态」可看到 `APPROVED` / `REJECTED` 及拒绝原因。
5. 只有 `APPROVED` 的广告才会被分发到媒体站。

## 计费与结算

- **CPC**：每次有效点击按出价扣广告预算，并生成一条媒体收益结算单。
- **CPM**：每累计 1000 次曝光按出价扣费，并生成结算单。
- 曝光/点击上报通过 `requestId` 做幂等去重，重复上报不会重复扣费；预算不足只扣剩余预算，永不为负。
- 投放商在「投放报表」查看曝光、点击、CTR、剩余预算；广告位提供者在「收益结算单」查看结算记录，报表按事件归属的媒体会员过滤。
- 跨站后端调用（浏览上报、广告请求、曝光/点击）必须带 `X-Api-Key` / `X-Timestamp` / `X-Signature`：HMAC-SHA256 覆盖 method、path、规范化 query、时间戳与 body，时间窗 ±5 分钟；未知 Key、篡改或过期一律 401。浏览器直连的 `identity/*` 接口不要求签名。
- 消费端入口必须登录：电商 `POST /api/browse`、新闻/信息流 `GET /api/ads/serve` 都要求有效的消费者 token（`X-Token` 头或请求体/query 的 `token`），uid 只取 token 验签结果，不接受匿名或请求体直传 uid（未登录、无效 token 返回 401）。
- 平台内部签名接口（`/api/events/browse`、`/api/ads/serve` 等，只有带合法 `X-Api-Key`/`X-Signature` 的会员后端能调用）仍保留“空 token → 请求里的 uid”的兼容路径，供电商浏览补报（重试不带用户 token）等内部场景使用。
- 消费者身份 token 的 HMAC 签名密钥由环境变量 `IDENTITY_SECRET` 注入：`application.yml` 中 `identity.secret: ${IDENTITY_SECRET}` 没有默认值，缺失时平台启动失败；生产 profile 的 `SecretConfigValidator` 还会拒绝空值及历史默认值。`docker-compose.yml` 对平台容器强制校验该变量，`.env.example` 已列出。轮换密钥后所有已签发消费者 token 失效，需要重新登录。dev profile 使用 `application-dev.yml` 的独立测试密钥。

## 阶段6 安全与可靠性修复（2026-12-26，本地验证通过）

- **身份 token 签名密钥**：移除 `IdentityService` 里写死的默认密钥 `ad-system-demo-secret`，改为 `${identity.secret}` ← 环境变量 `IDENTITY_SECRET`；`SecretConfigValidator` 校验生产环境非空且非历史默认值；`docker-compose.yml` 平台容器注入 `IDENTITY_SECRET`；`.env.example` 增加说明与示例。dev profile 用 `dev-identity-secret-only`。
- **电商浏览上报必须登录**：`POST /api/browse` 先经平台 `/api/identity/me` 验签，uid 只取 token 解析结果，忽略请求体 `uid`（防止匿名代任意用户刷兴趣）；未登录/无效 token 返回 401。
- **媒体站取广告必须登录**：新闻/信息流 `GET /api/ads/serve` 先验签消费者 token 再用该 uid 转发平台；不再接受匿名传 `uid`（401）。
- **管理员可管理全部投放**：平台 `pause / resume / topup` 允许 `ADMIN`，管理员可操作任意广告（包括管理员新建的 `memberId` 为空的广告）；投放商仍只能操作自己名下广告。
- **电商广告提交校验与重试上限**：电商 `AdService.create` 的定向标签校验与平台一致（单个 1–20 字、不含 `?`）；平台返回 400 时把本地广告标为 `REJECTED` 并写回原因；网络类失败最多重试 `ads.sync.max-attempts`（默认 20）次后标记失败并停止重试。
- **浏览补报队头阻塞修复**：`BrowseEventRepository.findRetryable(maxAttempts, pageable)` 在查询层排除已达重试上限的事件，补报每次只扫描未耗尽的 `synced=false` 事件。
- **标签目录冷启动**：`InterestTagCatalogService.tagOptions()` 除聚合 `user_interest` 外，还纳入当前可投广告的定向标签（`userCount` 可为 0）。全新库下 `/api/advertiser/tags` 与 `/api/identity/interest-options` 仍有 18 个种子标签可选，新用户兴趣引导可正常提交。
- **电商报表/标签接口鉴权**：电商 `GET /api/ads/report`、`GET /api/ads/tags` 需要商家 token（与创建/上传同口径），电商前端 `AdManage` 已带 `X-Token`。
- **测试**：四站合计 55 例（平台 47：新增管理员操作 1 例、冷启动标签目录 1 例；电商 5：新增 `BrowseFlowTest` 2 例（浏览鉴权与 uid 取 token、耗尽事件不阻塞补报）；新闻 1；信息流 2）。四后端 `mvn test`、电商前端 `npm run build`、四后端 `mvn -DskipTests package` 均通过；dev H2 实测匿名 browse/serve 401、旧默认密钥伪造 token 401、管理员 pause/topup/resume 200、非法标签 400、报表无 token 401、全新库引导选项 18 个并可提交。
- **上线注意**：生产 `.env` 需新增 `IDENTITY_SECRET`（随机长字符串）；旧密钥签发的消费者 token 会失效，用户需重新登录。无数据库结构变更。

## 项目设计文档

完整的需求分析、架构设计、数据模型与实施计划见 `PLAN.md`；前两轮进度与验证证据见 `PHASE2_PLAN.md`，第三轮计划与阶段三验收记录见 `PHASE3_PLAN.md`（§12）；Agent 协作用交接说明见 `AGENT_HANDOFF.md`。

## 2026-12-28 全面检查修复

本轮修复项、明确排除项（按用户要求保留演示弱口令账号）与验证结果见 [`REVIEW_FIX_PLAN_2026-12-28.md`](REVIEW_FIX_PLAN_2026-12-28.md)。主要包括：部署脚本保留 `.env` 并支持失败回滚、Docker 全链路统一 `Asia/Shanghai` 时区、媒体广告事件本地持久队列与自动重试、分发按 UID 数据库行锁与聚合频控查询、实体索引与 CPM 累计器、浏览接口电商会员限权、内置会员删除保护、token 去 URL、管理员上传权限、平台/商家退出与 401 处理、评分试算刷新、data 图片展示、显式 CORS 端口、登录失败锁定/注册限流，以及 React Router 依赖安全升级。
