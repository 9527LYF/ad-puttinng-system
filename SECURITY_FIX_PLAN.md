# 阶段 7：API 安全与可靠性修复清单

> 本文档记录本轮安全审查后确定要修复的问题与验收方式。
> 按需求，**本轮不改动**：
> - 演示用默认账号密码（如 `admin / 123456`）及登录页提示（便于演示）；
> - 登录/注册频率限制与失败锁定（后续单独处理）。
>
> 其余问题在本轮一次性修复。

## 修复项总览

| 编号 | 级别 | 问题 | 修复方案 | 状态 |
|---|---|---|---|---|
| 1 | 高 | `.env.example` 的 `change-me-*` 占位密钥可通过生产校验 | 生产 `SecretConfigValidator` 拒绝 `change-me*`、历史演示密钥、长度不足 32 的密钥、与 API Key 相同的密钥；平台同时校验会员密钥与服务账号密码 | ✅ |
| 2 | 高 | `SignatureFilter` 用原始 `getRequestURI()` 精确匹配，可被 `/api/ads/serve;x=1` 等矩阵参数/编码路径绕过签名 | 统一规范化路径（URL 解码、去矩阵参数、去重复斜杠与尾部斜杠）后判断受保护路由；异常原始路径直接 401 | ✅ |
| 3 | 高 | 已签名请求在 5 分钟内可原样重放（如重复写投放日志） | 跨站签名新增 `X-Nonce` 随机数（参与 HMAC 计算），`SignatureFilter` 同时按签名去重并定时清理过期记录 | ✅ |
| 4 | 中 | 消费者/平台 token 仍可通过 URL query 传递（`?token=`），易进入历史记录/代理日志 | 移除 `/api/identity/resolve`、`/api/identity/me` GET、`/api/ads/serve`、媒体代理 `/api/ads/serve`、事件代理 query token 支持，统一从 `X-Token` 请求头读取（POST 请求体 token 兼容保留） | ✅ |
| 5 | 中 | 电商站 `GET /api/ads` 未鉴权，泄露全部广告预算/定向/拒绝原因等 | 改为仅商家账号可访问；电商前端广告管理列表补带 `X-Token` 请求头 | ✅ |
| 6 | 中 | 四个服务 Swagger/OpenAPI 在生产匿名可访问，暴露完整接口地图 | 生产默认关闭 `springdoc.api-docs` 与 `swagger-ui`，仅 `dev` profile 开启，便于本地调试 | ✅ |
| 7 | 低 | 媒体事件限流器 key 含未校验的 `adId`，可被登录用户用随机值撑大内存 | 事件代理校验 `adId` 为正整数；`EventRateLimiter` 增加过期窗口清理 | ✅ |
| 8 | 低 | 广告素材 URL 允许 `data:image/svg+xml` 与任意外链 | `safeCreativeUrl` 仅放行 `data:image/(png|jpeg|jpg|gif|webp);base64,`，不再放行 SVG | ✅ |
| 9 | 低 | 报表接口在 `memberId` 为空时退化为返回全站数据 | `ReportController`（广告报表、结算单、总览）与 `AdvertiserController.myAds` 改为失败关闭：非管理员且无 `memberId` 一律返回空数据/403 | ✅ |
| 10 | 低 | `AuthService.requireRole` 对 `tokenExpiresAt == null` 视为永不过期 | 过期时间为空一律判为无效 token | ✅ |
| 11 | 低 | `/api/admin/members` 直接回显完整 `apiKey` | 会员列表对 `apiKey` 做掩码展示（仅保留首尾 4 位） | ✅ |
| 12 | 低 | CORS 默认允许 `http://localhost:*` 任意端口 | `docker-compose.yml`、各站 `CorsConfig` 默认值收敛为显式本地端口；`.env.example` 同步明确端口列表，生产仍以环境变量覆盖为准 | ✅ |
| 13 | 低 | 消费者注册 `count()+1` 生成 uid，并发下可能撞唯一约束 | 注册生成 uid 段加进程内互斥锁并使用 `saveAndFlush`，避免并发重复 | ✅ |

## 部署注意

- 生产容器启动时会校验密钥：`.env` 中所有 `*_SECRET` / `IDENTITY_SECRET` 必须至少 32 位且不能包含 `change-me`，否则对应服务会启动失败并打印明确原因；请先执行 `openssl rand -hex 24` 重新生成并同步更新平台 `member` 表（可参考 `scripts/rotate-secrets.sh`）。
- Swagger/OpenAPI 仅在 `dev` profile 下开启；生产 `docker compose` 默认端口访问 `/swagger-ui.html`、`/v3/api-docs` 将返回 404。
- 演示账号与密码（`admin / 123456` 等）按需求保留，未在本轮改动。

## 验收方式

1. 生产配置密钥为占位值时，服务启动失败并给出明确错误；
2. `GET /api/ads/serve;x=1` 未带合法签名返回 401；合法签名重复提交第二次返回 401 `replayed request`；
3. 任意后端接口不再从 query 读取 token；前端与跨站调用统一走 `X-Token`；
4. 未登录访问电商 `GET /api/ads` 返回 401，商家登录后正常返回列表；
5. 生产 `docker compose` 下 `/swagger-ui.html`、`/v3/api-docs` 不可访问，`dev` profile 本地仍可访问；
6. 既有单元测试与接口测试全部通过（已同步更新受影响的用例）；
7. `docker compose up --build -d` 后 9 个容器正常启动，四站首页与核心流程可访问。

## 2026-12-28 补记

- 用户明确要求保留第 2 条中“演示账号与弱口令”的现有行为，本轮未修改 `SeedData` 默认账号密码或登录页提示。
- 原“登录/注册频率限制与失败锁定（后续单独处理）”已在本轮补齐：登录 15 分钟内连续失败 5 次锁定 15 分钟，注册每 IP 每小时限制 100 次，并限制消费者用户名/密码长度；完整修复清单见 `REVIEW_FIX_PLAN_2026-12-28.md`。
