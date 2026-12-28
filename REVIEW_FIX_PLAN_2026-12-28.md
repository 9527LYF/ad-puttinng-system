# 2026-12-28 全面检查问题修复方案

> 范围：上一轮代码检查发现的全部问题。
> 明确排除：用户指定第 2 条“生产环境仍会自动创建 123456 弱口令账号”暂不修改，演示账号与登录页提示保持不变。

## 修复清单

| 编号 | 级别 | 问题 | 修复方案 | 状态 |
|---|---|---|---|---|
| 1 | 高 | `deploy-update.sh` 替换目录时丢失 `.env`，且失败无法回滚 | 更新前把旧 `.env` 复制到临时保留文件并预校验新 Compose 配置；切换代码时保留 `.env` 和宿主日志；使用带时间戳备份目录，构建/启动失败自动恢复旧目录并拉起旧容器；成功后清理临时文件 | 完成 |
| 2 | 高 | 生产自动创建 `123456` 弱口令账号 | **按用户要求排除，不修改** `SeedData`、演示账号与登录页提示 | 排除 |
| 3 | 高 | Docker 容器时区与业务时间展示偏差 | Java 启动入口已设 `Asia/Shanghai`；本轮为四个后端镜像增加 `ENV TZ=Asia/Shanghai`，为 Compose 中四个数据库、四个应用和 Nginx 统一设置 `TZ`，保证 JVM、数据库会话和日志时区一致 | 完成 |
| 4 | 中 | 媒体站曝光/点击上报失败直接丢失，提示“已本地记录”但无本地队列 | 新增共享 `adEventQueue.js`：事件先写 `localStorage` 持久队列（隐私模式退化为内存），保留稳定 `requestId/serveId`；失败按 5 秒周期重试，25 分钟内有效并兼容 `FORWARD_FAILED`/网络/5xx/429；401 和业务拒绝及时移除；按站点和用户隔离队列，点击排队后防止重复点击，宣传文案改为真实状态 | 完成 |
| 5 | 中 | 并发 `/serve` 可绕过频控和轮播，单次请求加载用户全部历史日志 | 新增 `serve_user_lock` 表与 `ServeLockService`，在分发事务内按 UID 获取数据库行锁（PostgreSQL `ON CONFLICT DO UPDATE`、H2 `MERGE KEY`）；频控改为数据库 `GROUP BY` 聚合查询，最久未投只查询各广告 `MAX(created_at)` | 完成 |
| 6 | 中 | 全新 Docker 无迁移 SQL 中的查询索引，CPM 每次曝光全量 COUNT | 把报表/频控/重试/内容索引通过 JPA `@Index` 声明，Hibernate 启动即补齐；新增 `cpm_progress` 累计器表（按广告+媒体），历史曝光首次只统计一次，后续 O(1) 递增；同步补充 `4_to_5` 迁移 SQL 的 `fallback` 列、表与索引 | 完成 |
| 7 | 中 | 浏览历史、信息流列表/详情仍接受 `?token=` | 移除上述接口的 query token，只读取 `X-Token` Header；POST 交互兼容请求体 token 保持不变 | 完成 |
| 8 | 中 | 任意签名会员都能调用浏览上报，媒体密钥可伪造任意用户兴趣 | 浏览接口校验 `X-Api-Key` 对应会员必须为 `ECOMMERCE`，其他会员返回 403；空 token 补报时校验 `platformUid` 格式；更新测试并新增媒体密钥越权回归 | 完成 |
| 9 | 中 | 管理员可删内置会员，造成账号/广告位/结算孤立 | 后端删除前检查内置 ID 以及账号、广告位、结算、广告引用，命中返回 409；前端对 ID 1/2/3 禁用删除按钮 | 完成 |
| 10 | 中 | 电商退出商家只清本地 token，不注销平台会话 | 退出时携带当前 token 调用平台 `/api/auth/logout`，随后清本地状态 | 完成 |
| 11 | 中 | 平台后台 401 只弹提示，不清理会话和缓存页面 | Axios 拦截器通过 `onUnauthorized` 清三个平台本地键并派发事件；App 监听后置空用户，路由自动回登录页；登录接口 401 不触发“会话过期” | 完成 |
| 12 | 中 | 平台管理员打不开上传素材（电商只允许商家） | `MerchantAuth` 增加上传专用授权：ADMIN 或原商家 `ADVERTISER+memberId=1` 均可上传，其他角色 403；新增管理员上传/非上传角色拒绝测试 | 完成 |
| 13 | 低 | 修改兴趣权重后广告评分试算不刷新 | 权重/标签更新成功后同时刷新用户画像与评分试算，立即反映新排序 | 完成 |
| 14 | 低 | 后端接受 `data:image` 素材，媒体站却强制替换为兜底图 | 新闻和信息流 `adCreativeUrl` 对已通过后端前缀校验的 `data:image/` 原样展示 | 完成 |
| 15 | 低 | 四个前端 lockfile 中 `react-router` 6.30.6 依赖审计命中 high/moderate | 四前端统一升级 `react-router-dom` 到审计修复版本 `7.18.8`，重新生成 lockfile并通过构建与审计 | 完成 |
| 16 | 低 | `.env` 使用 `localhost:*` 通配且默认未覆盖 Vite 实际端口 | 四后端 `CorsConfig`、Compose 默认值、`.env.example` 与本地 `.env` 统一为显式本地端口（含 522/5181/523/524、Vite 与 8081–8084）及线上四域名，不再含通配 | 完成 |
| 17 | 补充 | 登录/注册无频率限制、无失败锁定 | 新增 `AuthThrottleService`：平台/消费者登录前原子占用尝试额度，15 分钟内连续失败 5 次锁定 15 分钟并返回 429/`Retry-After`；注册每 IP 每小时最多 100 次；消费者用户名限 64 字符、密码限 6 位以上且 UTF-8 不超过 72 字节。内存实现适用当前单平台实例，多实例部署说明见下 | 完成 |
| 18 | 线上兼容 | 旧库 `ad.version` 存在 `NULL`，新版 `@Version` 在 `SeedData` 保存历史广告时导致平台启动失败 | 新增 `LegacyDataRepair`，在 Hibernate 完成建列之后、`SeedData` 初始化之前自动执行 `UPDATE ad SET version=0 WHERE version IS NULL`；同步补充到 `4_to_5/adplatform.sql`，附带回归测试 | 完成 |

## 数据库与部署

- `serve_user_lock`、`cpm_progress` 为新表；旧库启动时 `ddl-auto:update` 会自动建表并创建实体声明的索引，也可手动执行 `scripts/migrate-4-to-5.sh`（已包含新表、索引及 `ad_request_log.fallback`）。
- `deploy-update.sh` 不再删除唯一 `.env`；需要保留其他宿主自定义文件时应继续放在仓库外或额外备份。
- 登录锁定与注册限流当前为单实例内存计数；若平台横向扩容多实例，应改用 Redis 或数据库共享计数。
- 第 17 条阈值：登录 5 次/15 分钟，锁定 15 分钟；注册 100 次/小时/IP；单次登录尝试在密码校验前原子占用额度，避免并发绕过。

## 验证

- 四后端 `mvn clean test -q` 全部通过：广告平台 61、电商 6、新闻 1、信息流 2，合计 **70 例，0 失败/0 错误**。新增用例覆盖：并发 `serve` 频控串行化、CPM 历史曝光累计器初始化、内置会员删除 409、平台/消费者登录失败锁定、注册限流、超大凭据校验、管理员上传素材、媒体密钥越权浏览拦截。
- 四前端 `npm run build` 全部成功。Vite 仍提示 bundle 超过 500 kB，这是原有体积警告，不影响构建结果。
- 四前端 `npm audit --omit=dev --registry=https://registry.npmjs.org` 均为 **0 vulnerabilities**。
- `bash -n scripts/deploy-update.sh`、`docker compose config --quiet`、`git diff --check` 均通过；本机 Docker daemon 未运行，因此未做真实容器重建与联调。
- 第 2 条保持未修改：`SeedData` 默认演示账号/密码和登录页提示均维持原样。
