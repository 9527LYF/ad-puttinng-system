# 全量修复方案（四批）

> 目标：在不破坏四站/四库独立、接口只增不减、跨站 HMAC 签名约定的前提下，修复安全、计费、数据一致性、可靠性与性能问题。
> 执行原则：数据库只加表/列/索引；四站后端与共享前端一起升级；共享前端改动后运行 `node scripts/sync-frontend-shared.mjs`；每批完成后跑测试并提交推送。

## 第一批：P0 安全与计费

1. **事件上报防伪造**
   - `serve` 返回 `serveId` 并写入 `ad_request_log.serve_id`。
   - 媒体站事件代理要求用户 token（解析真实 uid）、`requestId`、`serveId`，校验本媒体 slot；不再自动生成随机 `requestId`，并增加窗口限流。
   - 平台计费校验 slot 归属媒体、serveId/uid/slot/ad 匹配、30 分钟窗口、同一 serve 只记一次曝光/一次点击；事件表增加 `serve_id` 唯一列。
2. **密钥强制环境变量**
   - 移除 application.yml 生产默认密钥；增加启动校验。
   - docker-compose 注入密钥环境变量；平台会员种子从环境变量创建；提供 `.env.example` 与轮换脚本。
3. **电商广告接口鉴权与服务账号**
   - 电商广告上传/创建需要商家 token（平台 `/api/auth/me` 校验 `ADVERTISER + memberId=1`）。
   - 去掉硬编码 `advertiser/123456` 永久缓存；改为环境变量服务账号 + 过期/401 刷新。
   - 平台创建广告支持 `externalId` 幂等；电商本地保存后事务外提交，失败由定时任务重试；`GET /api/ads` 不再同步调用平台。
4. **密码、Token、隐私与 CORS**
   - 密码 BCrypt（旧明文登录时自动升级）。
   - 平台 token 增加过期与注销接口；消费者 token 增加 `token_version` 与注销接口。
   - token 从 URL query 迁移到 Header/请求体，旧参数保留过渡兼容。
   - `/api/identity/users` 仅管理员；浏览历史仅本人；会员接口不返回 secret；收紧 CORS 白名单。

## 第二批：P1 数据一致性与核心功能

5. **商品重启不被演示数据覆盖**
   - 移除按 `products/real/` 判定旧数据的启动重写逻辑；新增 `product.source` 与一次性迁移标记；演示数据只在首次初始化生成，不再因删除自动补齐。
6. **预算并发控制**
   - 平台 `Ad` 增加 `@Version`；计费与加预算使用数据库悲观行锁/原子更新；去掉单 JVM 锁依赖；并发测试保证预算不丢更新、不透支。
7. **CPM 跨媒体归属**
   - 按 `(adId, mediaMemberId)` 统计 CPM 曝光；每媒体每满 1000 次结算给该媒体；增加索引与跨媒体测试。
8. **事件幂等落地**
   - 前端为每次曝光/点击生成稳定 `requestId` 与 `serveId` 并在重试复用；媒体代理拒绝缺失值。
9. **广告位同步重试与状态**
   - 媒体 `slot` 增加同步状态/错误列；`SlotPlatformSync` 定时重试 pending 广告位；创建/更新返回 `platformSynced` 状态；平台加强 slotKey/placement 校验。

## 第三批：账号与输入安全加固

10. **输入校验与统一异常**
    - 各后端 `@RestControllerAdvice`；广告创建、兴趣校准、商品/内容详情、注册等做服务端校验，非法输入返回 400/404/409，不再 500。
    - 信息流点赞/转发并发安全（内容行锁或冲突处理）。
11. **清理无效签名过滤器**
    - 删除电商/新闻/信息流站未使用且会回退 selfSecret 的 `SignatureFilter`。
12. **敏感输出治理**
    - 管理接口会员 DTO 脱敏（不返回 secret）；登录失败不再泄露账号存在性（统一提示）。

## 第四批：性能、可靠性与部署

13. **去掉全表扫描/N+1**
    - 商品/内容改为数据库分页过滤；信息流点赞/转发批量查询；报表与广告位报表改数据库聚合；兴趣标签目录改 group by；补索引。
14. **HTTP 超时与事务边界**
    - 统一带超时 RestTemplate；浏览上报与广告提交移出数据库事务；补报分批 + 最大重试/退避；报表/同步不阻塞读请求。
15. **Docker 上传持久化**
    - 电商容器挂载 `ecommerce-uploads:/app/uploads`，上传目录与静态配置统一。
16. **前端渲染副作用收口**
    - 广告页去重状态移入组件/effect，避免 render 中修改模块级变量。

## 验证

- 四后端 `mvn test`（使用 `.tools/apache-maven-3.9.9/bin/mvn`）。
- 四前端 `npm run build`。
- 数据库迁移脚本：`scripts/migrations/4_to_5/*.sql`。
- 每批完成后 `git add -A && git commit && git push origin main`。
