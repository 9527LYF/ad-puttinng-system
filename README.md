<div align="center">
  <img src="ad-platform/frontend/public/favicon.svg" width="88" alt="项目 Logo" />
  <h1>多站点广告精准投放生态圈</h1>
  <p><strong>电商商家 × 广告平台 × 媒体网站</strong> —— 从用户行为采集、兴趣画像到精准推荐、计费结算的完整闭环</p>
  <p>
    <img src="https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17">
    <img src="https://img.shields.io/badge/Spring_Boot-3.2.5-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot">
    <img src="https://img.shields.io/badge/React-18-61DAFB?style=flat-square&logo=react&logoColor=20232A" alt="React 18">
    <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL 16">
    <img src="https://img.shields.io/badge/Docker_Compose-9_containers-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker Compose">
    <img src="https://img.shields.io/badge/Tests-71_passed-2EA043?style=flat-square" alt="71 tests passed">
    <img src="https://img.shields.io/badge/npm_audit-0_vulnerabilities-2EA043?style=flat-square" alt="0 vulnerabilities">
  </p>
</div>

> **项目命题：** 多站点广告精准投放生态圈的设计与实现。
>
> 电商商家在电商网站管理商品并创建广告，广告平台负责会员、审核、画像、分发和结算，两个独立媒体网站提供广告位。同一个用户在电商网站浏览了什么，访问媒体网站时就应当看到相关广告。

## 在线体验

| 站点 | 线上地址 | 主要能力 |
|---|---|---|
| 精选商城（电商） | [https://shop.liyifei22529.xyz/](https://shop.liyifei22529.xyz/) | 商品浏览、商家商品管理、广告创建 |
| 广告平台 | [https://platform.liyifei22529.xyz/](https://platform.liyifei22529.xyz/) | 会员、审核、兴趣画像、投放控制、结算报表 |
| 新闻头条（媒体） | [https://news.liyifei22529.xyz/](https://news.liyifei22529.xyz/) | 新闻阅读、顶部横幅/右栏广告位、阅读计数 |
| 微光信息流（媒体） | [https://feed.liyifei22529.xyz/](https://feed.liyifei22529.xyz/) | 图文信息流、原生广告卡片、点赞/转发/评论 |

本地启动后对应访问：`http://localhost/shop/`、`http://localhost/platform/`、`http://localhost/news/`、`http://localhost/feed/`。

## 项目亮点

- **真正独立的多站点架构**：四个后端、四个前端、四个 PostgreSQL 数据库，独立构建、独立部署，不共享后台数据库。
- **完整业务闭环**：商家商品管理 → 广告提交 → 平台审核 → 用户行为采集 → 精准分发 → 曝光/点击 → 预算扣减 → 媒体结算 → 多方报表。
- **可解释的精准推荐**：`0.6 × 兴趣 + 0.2 × 上下文 + 0.2 × 出价`，无命中时公平探索轮播，并支持双窗口频控与最久未投兜底。
- **广告位真实可运营**：媒体主可在平台新增、编辑、启停广告位；消费者页面按真实版位渲染，不硬编码位置。
- **计费可靠**：CPC 按点击结算、CPM 按媒体维度每千次曝光结算；预算并发锁与 `@Version` 防超支，曝光/点击使用 `requestId + serveId` 幂等。
- **跨站安全设计**：会员后端使用 API Key + HMAC-SHA256 签名（含时间戳、随机 nonce、路径、规范化 query、body）和重放防护；消费者使用带版本号和过期时间的 HMAC 身份 token。
- **可恢复与可观测**：浏览器广告事件本地持久重试队列、电商浏览失败补报、广告提交失败重试、自动回填历史 `version`、数据库索引和全链路 `Asia/Shanghai` 时区。
- **面向演示的丰富内容**：500 条商品、70 条覆盖 7 大类的广告素材、多篇新闻与信息流内容、真实点赞/转发/评论和阅读量。

## 系统架构

```mermaid
flowchart LR
    Consumer["消费者"] --> ECOM
    Merchant["电商商家"] --> ECOM
    Admin["系统管理员"] --> PLAT
    Provider["广告位提供者"] --> PLAT

    subgraph ECOM["电商站点 :8081"]
        EApp["商品 / 商家后台 / 广告提交 / 浏览上报"]
    end
    subgraph PLAT["广告平台 :8082"]
        PApp["身份 / 会员 / 审核 / 画像 / 排序分发 / 计费结算 / 报表"]
    end
    subgraph NEWS["新闻媒体 :8083"]
        NApp["新闻内容 / 阅读 / 横幅与右栏广告位"]
    end
    subgraph FEED["信息流媒体 :8084"]
        FApp["图文动态 / 互动 / 原生与小广告位"]
    end

    EApp --- EDB[("ecommerce 数据库")]
    PApp --- PDB[("adplatform 数据库")]
    NApp --- NDB[("newsmedia 数据库")]
    FApp --- FDB[("feedmedia 数据库")]

    EApp -. "HMAC 签名 API" .-> PApp
    NApp -. "HMAC 签名 API" .-> PApp
    FApp -. "HMAC 签名 API" .-> PApp

    Consumer --> NEWS
    Consumer --> FEED
    NGINX["Nginx :80 · 子域名/路径路由"] -.-> EApp
    NGINX -.-> PApp
    NGINX -.-> NApp
    NGINX -.-> FApp
```

四个服务各自连接独立数据库；跨站数据交换只通过签名 HTTP API，后端互调对浏览器透明。

### 精准投放时序

```mermaid
sequenceDiagram
    participant U as 消费者
    participant E as 电商站
    participant P as 广告平台
    participant M as 媒体站

    U->>E: 注册/登录并浏览商品
    E->>P: POST /api/events/browse（HMAC + 用户 token）
    P-->>P: 幂等记录行为并更新 user_interest
    U->>M: 用同一账号登录媒体站
    M->>P: GET /api/ads/serve（slotId + X-Token + HMAC）
    P-->>M: 返回相关广告、匹配理由、serveId
    M-->>P: 上报曝光 / 点击（requestId + serveId）
    P-->>P: 校验归属与幂等，扣减预算并生成结算单
    U->>P: 管理员 / 投放商 / 媒体主查看各自报表
```

## 技术栈

| 层次 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.2.5、Spring MVC、Spring Data JPA、Spring Security Crypto（BCrypt） |
| 前端 | React 18、Vite 5、Ant Design 5、Axios、React Router 7 |
| 数据库 | PostgreSQL 16（Docker/生产）、H2（dev 测试） |
| 安全 | HMAC-SHA256 请求签名、时间戳 + nonce 防重放、消费者 HMAC 身份 token、角色/资源归属校验 |
| 部署 | Docker Compose：4 应用 + 4 PostgreSQL + Nginx，共 9 容器；支持子域名与本地路径模式 |
| 测试 | JUnit 5、MockMvc、Mockito；后端 71 个自动化测试；四前端生产构建与依赖审计 |

## 核心业务流程

### 1. 精准广告主链

1. 消费者在电商站注册/登录，打开「旗舰智能手机 Pro」等商品详情，页面自动上报浏览行为。
2. 平台将商品标签写入用户兴趣档案，并可增加对应权重。
3. 消费者使用同一账号分别登录新闻站、信息流站。
4. 媒体站后端携带用户 token 向平台请求广告；平台根据兴趣、媒体上下文、出价和频控排序，返回最相关广告及 `matchReason`。
5. 页面展示广告并上报曝光；点击广告上报点击，平台按 CPC/CPM 扣减广告预算并生成媒体结算单。

### 2. 商家投放与平台审核

1. 商家在电商站「创建新广告」，选择真实兴趣标签，填写素材、CPC/CPM、预算和出价。
2. 电商本地落库后同步到广告平台，平台状态为 `PENDING`。
3. 管理员审核通过（`APPROVED`）或拒绝（`REJECTED`，返回拒绝原因）；仅 `APPROVED` 广告进入投放池。
4. 投放商可暂停、恢复、追加预算；已提交的标题、素材、标签和出价不可修改，避免绕过审核。

### 3. 媒体广告位与结算

- 媒体主登录广告平台，在「广告位管理」新增/编辑/启停所属媒体广告位；变动自动同步平台台账。
- 新闻站提供 `home-top`、`home-right` 版位；信息流提供 `feed-inline`、`feed-spot` 版位。
- 媒体主在结算中心只看到所属媒体结算与广告位表现；管理员可查看全部。

## 快速开始

### 环境要求

- Docker 24+ 与 Docker Compose v2
- 可选：JDK 17、Maven 3.9+、Node.js 20+（本地开发）

### Docker Compose 一键启动

```bash
git clone https://github.com/9527LYF/ad-puttinng-system.git ad-system
cd ad-system
cp .env.example .env
```

将 `.env` 中的 `change-me-*` 占位密钥替换为随机值，例如在 Linux / macOS / Git Bash 中：

```bash
rand() { openssl rand -hex 24; }
sed -i -E \
  -e "s|^ECOMMERCE_API_SECRET=.*|ECOMMERCE_API_SECRET=$(rand)|" \
  -e "s|^NEWS_API_SECRET=.*|NEWS_API_SECRET=$(rand)|" \
  -e "s|^FEED_API_SECRET=.*|FEED_API_SECRET=$(rand)|" \
  -e "s|^PLATFORM_API_SECRET=.*|PLATFORM_API_SECRET=$(rand)|" \
  -e "s|^ECOMMERCE_SERVICE_PASSWORD=.*|ECOMMERCE_SERVICE_PASSWORD=$(rand)|" \
  -e "s|^IDENTITY_SECRET=.*|IDENTITY_SECRET=$(rand)|" .env
```

启动全部服务：

```bash
docker compose up --build -d
docker compose ps
```

首次构建会编译四个前端和后端，耗时取决于网络与机器性能。构建完成后访问：

| 站点 | 地址 |
|---|---|
| 电商 | `http://localhost/shop/` |
| 广告平台 | `http://localhost/platform/` |
| 新闻媒体 | `http://localhost/news/` |
| 信息流媒体 | `http://localhost/feed/` |

也可直接访问各站端口：`8081` / `8082` / `8083` / `8084`。

> 国内网络可先在 Docker Desktop / `/etc/docker/daemon.json` 配置镜像加速。详细说明见 [DEPLOY.md](DEPLOY.md)。

### 本地开发

```bash
# 构建后端（示例：广告平台）
.tools/apache-maven-3.9.9/bin/mvn -q -DskipTests package -f ad-platform/backend/pom.xml

# 使用 H2 内存库启动
java -jar ad-platform/backend/target/adplatform-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev

# 启动前端
cd ad-platform/frontend && npm install && npm run dev
```

四个站点开发配置均提供 H2 profile；媒体站启动时需指定 `--platform.url=http://localhost:8082`。

## 演示账号

| 账号 | 密码 | 角色 | 进入位置与权限 |
|---|---|---|---|
| `admin` | `123456` | 系统管理员 | 平台：数据总览、会员管理、广告审核、兴趣档案、全部报表 |
| `advertiser` | `123456` | 广告投放商 | 平台：投放工作台、投放报表 |
| `provider` | `123456` | 广告位提供者（新闻头条） | 平台：新闻广告位管理、新闻媒体结算 |
| `provider_feed` | `123456` | 广告位提供者（微光信息流） | 平台：信息流广告位管理、信息流媒体结算 |
| `merchant` | `123456` | 电商商家（精选商城） | 电商站：商品管理、广告投放 |

消费者账号无需预置，可在电商/新闻/信息流任一登录页注册；**同一消费者账号需分别在四个站点登录一次**（各域名登录态独立）。

> 以上弱口令仅用于课程答辩演示，生产使用必须更换。

## 推荐演示步骤

1. **商家登录**电商站（`merchant / 123456`），新增或编辑商品，创建一个 CPC/CPM 广告并提交审核。
2. **管理员登录**平台（`admin / 123456`），在「广告审核」通过或拒绝刚提交的广告；在「会员管理」「兴趣档案」查看会员与用户画像。
3. **注册新消费者**，进入电商站浏览「旗舰智能手机 Pro」，确认详情页自动提示浏览已上报。
4. **同一消费者登录新闻站与信息流站**，查看顶部横幅、右栏或信息流广告卡，页面会显示如 `兴趣标签: 手机` 的匹配理由。
5. **点击广告**，分别用 `provider` / `provider_feed` 登录平台「结算中心」，查看各自结算单与广告位 CTR；用 `advertiser` 查看投放报表中的曝光、点击与剩余预算。
6. **管理员调整画像**：在「兴趣档案」修改该用户标签权重并填写理由，查看审计记录与「广告评分试算」变化。

## 功能清单

| 模块 | 已实现能力 |
|---|---|
| 身份中心 | 消费者注册/登录、HMAC 身份 token、退出失效、新用户兴趣引导、登录失败锁定、注册限流 |
| 电商站 | 商品分页/筛选/搜索、商家商品 CRUD、广告创建与素材上传、浏览自动上报、失败补报 |
| 广告平台 | 管理员/投放商/媒体主角色、会员管理、广告审核、暂停恢复、追加预算、标签目录 |
| 用户画像 | 行为自动累加兴趣、管理员人工校准、权重 0.1–10、变更审计、广告评分试算 |
| 广告分发 | 相关优先排序、上下文 Jaccard、公平探索、同分独立轮播、同页去重、频控、兜底最久未投 |
| 广告位 | 4 类真实展示版位、媒体主新增/编辑/启停、平台台账同步与失败重试 |
| 事件与计费 | 曝光/点击幂等、serveId 校验、30 分钟有效期、CPC/CPM 扣费、预算乐观锁 + 行锁、CPM 累计器 |
| 报表 | 管理员/投放商/媒体主汇总、7 日趋势、广告维度报表、媒体结算单分页、广告位表现 |
| 内容与互动 | 新闻阅读量、信息流点赞/转发/评论、正文与封面、真实计数持久化 |
| 工程保障 | 参数校验、统一异常处理、敏感字段脱敏、显式 CORS、索引、时区统一、健康检查与日志 |

## 关键实现说明

### 广告排序与频控

```text
总分 = 0.6 × 兴趣归一化分 + 0.2 × 上下文归一化分 + 0.2 × 出价归一化因子
```

- **兴趣分**：命中的正向兴趣权重和 ÷ 用户全部有效兴趣权重和。
- **上下文分**：广告定向标签与媒体当前栏目/话题标签的 Jaccard 相似度。
- **出价因子**：CPC 与 CPM 在各自类型内按最高出价归一化，仅用于排序；实际扣费仍按各自出价。
- **相关优先**：有相关候选时只在相关候选中排序；无相关候选时公平探索轮播。
- **频控**：同一用户同一广告 1 小时最多正常下发 2 次、24 小时最多 5 次；全部受限时从可用候选中选择最久未投的广告兜底，不空置广告位。

### 跨站安全

- 受保护的后端接口必须携带 `X-Api-Key`、`X-Timestamp`、`X-Nonce`、`X-Signature`。
- HMAC 签名载荷包含方法、路径、规范化 query、时间戳、nonce 和请求体；时间窗 ±5 分钟，并拒绝重复签名。
- 消费者 token 由平台 HMAC 签发并绑定 `tokenVersion`，退出登录递增版本使旧 token 失效。
- 媒体事件由媒体后端代理：服务端校验用户身份并覆盖请求中的 uid，客户端无法伪造用户归属。
- 管理员、投放商、媒体主分别校验角色及所属 `memberId`，防止越权查看结算或操作他人广告。

### 数据一致性与可靠性

- 曝光/点击使用 `requestId` 与 `serveId` 唯一约束；重复或并发上报不会重复计费。
- 广告预算通过数据库行锁 + `@Version` 控制；广告分发按用户加数据库行锁，防止并发绕过频控。
- CPM 使用 `cpm_progress` 累计器，避免每次曝光都全量 `COUNT`；历史曝光首次自动初始化。
- 媒体前端使用 `localStorage` 事件重试队列（5 秒轮询、指数退避、25 分钟有效）；电商浏览与广告同步均有服务端补偿。
- 历史数据库 `ad.version IS NULL` 会在启动时自动回填，兼容旧库无损升级。

## 项目结构

```text
ad-system/
├── ad-platform/            # 广告平台：Spring Boot 后端 + React 控制台
├── ecommerce/              # 电商站：商品、商家后台、浏览上报
├── news-media/             # 新闻媒体站：内容、阅读、广告位
├── feed-media/             # 信息流媒体站：图文互动、广告位
├── shared/frontend/        # 跨站共享登录/组件/事件队列源文件
├── nginx/nginx.conf        # 子域名 + 本地路径双模式路由
├── scripts/                # 部署更新、密钥轮换、数据库迁移
├── docker-compose.yml      # 4 应用 + 4 数据库 + Nginx
├── .env.example            # 环境变量样例
└── DEPLOY.md / PLAN.md ... # 部署与阶段设计文档
```

## 测试与验收

### 自动化检查

| 项目 | 结果 |
|---|---|
| 广告平台后端测试 | 62 passed |
| 电商后端测试 | 6 passed |
| 新闻后端测试 | 1 passed |
| 信息流后端测试 | 2 passed |
| 后端合计 | **71 passed，0 failed / 0 errors** |
| 四个前端生产构建 | 全部成功 |
| 四前端 `npm audit --omit=dev` | **0 vulnerabilities** |
| `docker compose config --quiet` | 通过 |
| Git Bash `bash -n scripts/deploy-update.sh` | 通过 |

测试覆盖：排名算法、上下文透传、同分轮播、双窗口频控与兜底、浏览/事件幂等、CPM 跨媒体结算、预算并发、角色越权、内置会员删除保护、登录锁定、注册限流、媒体广告事件校验与幂等、管理员上传、历史版本自动修复等。

### 线上业务验收

已在部署环境实测：

- 四站点首页、JS/CSS、favicon 均 `200`，平台“会员管理/广告审核/兴趣档案”页面资源正常。
- 新用户浏览手机商品后，新闻站与信息流站均返回手机相关 CPC 广告并标注 `兴趣标签: 手机`。
- 曝光/点击首次返回 `OK`，重复 `requestId` 返回 `DUPLICATE`。
- 新闻媒体主、信息流媒体主各自只看到所属媒体结算；管理员看到全部结算。
- 投放商报表同步显示曝光、点击、CTR 与预算扣减。
- 管理员调整兴趣权重后，来源变为 `MANUAL` 并生成审计记录。
- 商家创建广告 → 平台待审核 → 管理员拒绝 → 电商侧自动同步拒绝状态。

## 部署与运维

- 线上使用 Docker Compose，四个应用 + 四个 PostgreSQL + Nginx 共 9 个容器。
- `scripts/deploy-update.sh` 采用 GitHub ZIP 更新：保留 `.env` 与日志、校验新配置、失败自动回滚；服务器没有 Git 仓库也可一键更新。
- 仓库提供 `docker-compose.https.yml` 与 `nginx/nginx-ssl.conf`，可按 [DEPLOY.md](DEPLOY.md) 使用阿里云 DNS + `acme.sh` 自动申请并续期通配符 HTTPS 证书。
- 已有数据库升级可执行 `scripts/migrate-3-to-4.sh --apply` 与 `scripts/migrate-4-to-5.sh`，SQL 可重复执行且不会删除业务数据。
- **禁止** 使用 `docker compose down -v`，否则会删除四个数据库 volume。
- `.env` 中的任何密钥都不要提交到 Git；生产部署请更换演示密码、API Key 和全部 Secret，并配置 HTTPS。

详细步骤见 [DEPLOY.md](DEPLOY.md)、[UPGRADE_3_TO_4.md](UPGRADE_3_TO_4.md) 与 [REVIEW_FIX_PLAN_2026-12-28.md](REVIEW_FIX_PLAN_2026-12-28.md)。

## 已知边界与后续方向

- 本项目定位为课程设计/演示系统，保留了便于答辩的 `123456` 演示账号；生产使用必须替换。
- 登录失败锁定与注册限流为单平台实例内的内存实现；横向扩容需改用 Redis 或数据库共享计数。
- 当前排序不使用 CTR/CVR 预估、质量分、真实 eCPM 竞价或预算 pacing；出价仅是各自计费类型内的相对排序因子。
- 当前线上演示环境使用 HTTP；生产部署建议配置 HTTPS 与安全响应头。
- 前端以构建检查和接口联调为主，后续可补充 Playwright/Cypress 端到端浏览器测试。

## 文档导航

| 文档 | 内容 |
|---|---|
| [DEPLOY.md](DEPLOY.md) | 服务器部署、子域名、HTTPS、镜像加速与运维 |
| [PLAN.md](PLAN.md) | 需求分析、总体架构、数据模型与实施规划 |
| [PHASE2_PLAN.md](PHASE2_PLAN.md) / [PHASE3_PLAN.md](PHASE3_PLAN.md) / [PHASE4_PLAN.md](PHASE4_PLAN.md) | 各阶段设计、实现与验证记录 |
| [UPGRADE_3_TO_4.md](UPGRADE_3_TO_4.md) | 旧数据库升级、迁移与回滚说明 |
| [SECURITY_FIX_PLAN.md](SECURITY_FIX_PLAN.md) | 阶段安全加固清单 |
| [REVIEW_FIX_PLAN_2026-12-28.md](REVIEW_FIX_PLAN_2026-12-28.md) | 全量检查修复方案与 71 项测试验收记录 |
| [FIX_PLAN.md](FIX_PLAN.md) | 历史四批问题修复计划 |
| [AGENT_HANDOFF.md](AGENT_HANDOFF.md) | 开发交接与阶段状态记录 |

---

<div align="center">
  <sub>如果这个项目对你有帮助，欢迎点一个 Star ⭐</sub>
</div>
