# 阶段 3 → 阶段 4 升级迁移说明

> 适用：已有「第三阶段验收版」数据、升级到当前第四阶段（4A 广告位管理 / 4B 投放控制与报表 / 4C 浏览补报）的线上或旧本地库。
> 本文只列 3→4 增量。**不要重复执行第三阶段已做过的一次性时间 +8h、`impression/click.media_member_id` 回填、评论数对齐**（见 `AGENT_HANDOFF.md §7.2`、`PHASE3_PLAN.md §9`）。本地库已完成上述旧迁移，也不要再次运行旧 SQL。
> 线上部署仍由用户在服务器执行并回贴结果。

## 1. 原则

- 只新增表/列与默认种子，不删列、不 DROP、不清库、不 `docker compose down -v`。
- 迁移 SQL 只含 `CREATE TABLE IF NOT EXISTS` / `ADD COLUMN IF NOT EXISTS` / 补唯一约束；**没有 UPDATE / DELETE**，不会改旧业务数据。
- 4B 没有 DDL：新增的 `PAUSED` 是既有 `ad.status` 的字符串值；频控/补报间隔是 yml 配置，不改表。
- 4C 的浏览幂等只对**上线后**的请求建立 `requestId` 记录；不回溯旧数据（见 §5）。

## 2. 结构增量清单（4A + 4C）

| 库 | 变更 | 说明 |
|---|---|---|
| **adplatform（平台）** | 新表 `platform_slot` | 4A 平台广告位登记：`id bigserial PK`、`slot_key varchar(255) NOT NULL`、`media_member_id bigint NOT NULL`、`name`/`size`/`placement varchar(255)`、`enabled boolean`、`updated_at timestamp`；`slot_key` 唯一 |
| **adplatform（平台）** | 新表 `browse_request_log` | 4C 浏览幂等：`id bigserial PK`、`request_id varchar(128) NOT NULL`、`platform_uid varchar(255)`、`created_at timestamp`；`request_id` 唯一（约束 `uk_browse_request_id`） |
| **ecommerce（电商）** | `browse_event` 新列 | `sync_attempts integer`、`last_sync_attempt_at timestamp`，均可空；旧行保持 NULL，代码按 0 次/无尝试处理 |
| **newsmedia（新闻）** | `slot` 新列 | `enabled boolean`、`updated_at timestamp`、`placement varchar(255)`，均可空。**表名是 `slot`，不是 `ad_slot`** |
| **feedmedia（信息流）** | `slot` 新列 | 同新闻：`enabled`、`updated_at`、`placement`，均可空 |
| 全部 | 无 | 4B 无任何新表/新列；不改旧计费、事件归属、兴趣、评论等表 |

> 新代码 `ddl-auto: update` 首启也会自动建新表/加列；生产仍建议先备份并按本迁移脚本顺序执行，避免把 DDL 自动更新当唯一迁移记录。

## 3. 升级前

1. 确认四个应用当前可以回退（保留旧 jar/旧 compose 状态）；不要 `docker compose down -v`。
2. 先备份四个库（示例，替换备份目录为你的路径）：

```bash
cd ~/ad-system
BK=~/ad-system-backup-$(date +%Y%m%d-%H%M%S); mkdir -p "$BK"
docker compose exec -T platform-db  pg_dump -U postgres -Fc adplatform > "$BK/platform.dump"
docker compose exec -T ecommerce-db pg_dump -U postgres -Fc ecommerce  > "$BK/ecommerce.dump"
docker compose exec -T news-db      pg_dump -U postgres -Fc newsmedia  > "$BK/news.dump"
docker compose exec -T feed-db      pg_dump -U postgres -Fc feedmedia  > "$BK/feed.dump"
ls -lh "$BK"
```

（服务器需要 sudo 时请按服务器权限给 `docker compose` 加 `sudo`；备份文件保留到验收完成。）

3. 可选静态检查：`docker compose config --quiet`（应无输出、退出 0）。
4. 请确保四个后端都升级到同一版本（平台/电商/新闻/信息流）。阶段二起的跨站签名、4A 的 `/api/media/slots/sync`、4C 的 platform/ecommerce 新接口要求一起升级；不要只替换某一个后端。

## 4. 执行数据库迁移

脚本：`scripts/migrate-3-to-4.sh`；SQL：`scripts/migrations/3_to_4/{platform,ecommerce,newsmedia,feedmedia}.sql`。

```bash
cd ~/ad-system
bash scripts/migrate-3-to-4.sh --apply
```

- 脚本通过 `docker compose exec -T <db服务> psql -U postgres -d <库>` 依次执行四个 SQL，`ON_ERROR_STOP=1`，失败即停。
- 只加新表/新列；**可安全重复执行**。如果新 jar 已先启动并已由 Hibernate 建好对象，再跑脚本也是 no-op/补缺（唯一约束按名称检测后跳过）。
- 如果操作时 `platform_slot` 已存在但 `slot_key` 唯一约束缺失，platform.sql 中的 `DO` 块会补唯一约束。

## 5. 部署后：种子、slot 同步与调度行为

1. **部署新代码**：按既有方式整仓更新（如 `bash scripts/deploy-update.sh` 或 `docker compose up --build -d`），不要 `down -v`。平台先 ready 后，四站入口均 200。
2. **平台默认广告位**：平台启动时 `SeedData` 自动补默认 `platform_slot`（`news-banner-1`、`feed-card-1`、`feed-spot-1` 若缺）并赋既有默认版位；这是代码种子，不是本文 SQL 的 UPDATE。
3. **媒体 slot 同步**：新闻/信息流启动时 `SlotPlatformSync` 用各媒体 `X-Api-Key` 调平台签名接口 `POST /api/media/slots/sync`，把媒体库 `slot` 的当前广告位（名称/尺寸/启停/`placement`/`platform_slot_id`）注册到 `platform_slot`。
   - 如果平台比媒体晚 ready，`SlotPlatformSync` 会记 WARN 并等待下次；请等平台 200 后执行 `docker compose restart news-media feed-media`（或在媒体主后台保存一次广告位）触发重试。
   - `platform_slot` 的归属只认签名接口的媒体会员；不按 `slotId` 猜测归属。跨媒体抢占会 403，冲突时先查清再处理。
4. **旧媒体 slot 新列语义**：
   - `enabled` 为 NULL 的旧行按「启用」处理（新代码判断）；启动种子会补空值。
   - `updated_at` 为 NULL 的旧行由启动种子补时间。
   - `placement` 不猜：内置默认 `slotKey` 由种子/旧记录赋已有版位；其它旧 slot 若为空，需媒体主在「广告位管理」重新保存选择真实版位才会在消费者页面展示。**不要把 placement 批量填成默认值**。
5. **浏览补报调度**：电商新版本启用 `@Scheduled`，默认每 60 秒（`browse.sync.retry-ms`，默认 60000，可用环境变量 `BROWSE_SYNC_RETRY_MS` 覆盖）扫 `browse_event.synced=false`，用事件原 `platformUid`、无用户 token、固定 `requestId=shop-browse-<eventId>` 重发；成功后置 `synced=true`。新启动无需手工触发。
6. **频控配置**：平台 `ad.serve.freq-window-minutes`（默认 30）与 `ad.serve.freq-max-per-user-ad`（默认 3）来自 yml，改配置无需改库；旧 `ad_request_log` 会自然计入窗口，如需验收新 uid 请注册新消费者。

## 6. 旧数据不回填归属的约定（重要）

- **不重跑旧迁移**：不再对任何 timestamp +8h、不回填 `impression/click.media_member_id`、不重算评论数。这些属于第三阶段一次性迁移；本地已完成，线上若已做过也不要重复。
- **旧事件归属保持原值**：`impression/click` 旧行的 `media_member_id` 为 NULL 就继续为 NULL，不按 `slotId` 反推归属。`GET /api/report/slots` 只统计有 `mediaMemberId` 归属的事件（历史无归属旧事件仅保留在库，不进入广告位表现、只影响 admin 原总览）。
- **旧 slot 注册**：`platform_slot` 不凭空回填媒体归属、不覆盖已有登记；只接受媒体签名同步。没有同步到的新/旧 slot 在平台 serve 时是 `slot_unavailable`（不会随机投放），等媒体完成同步即可。
- **旧浏览事件**：已 `synced=true` 的不重发；不补写 `browse_request_log`。历史上已成功处理且没有 requestId 的事件无法追溯性去重（4C 之前已累加的权重不回退、不重算）。旧 `synced=false` 的事件上线后会由调度重试一次并开始用 `shop-browse-<eventId>`；`sync_attempts/last_sync_attempt_at` 保持旧值 NULL（代码按 0 次/null 处理，不在迁移脚本里回填）。
- **状态/配置**：4B 的 PAUSED 无需数据迁移；不修改已有广告状态，不把旧广告批量暂停/恢复。补报调度只处理 `synced=false`，不会把已成功事件再发。

## 7. 上线后验证

```bash
# 1) 结构/种子/幂等表存在（可在迁移后立即做；种子数量以当前默认 slotKey 为准）
docker compose exec -T platform-db psql -U postgres -d adplatform -Atc \
  "select table_name from information_schema.tables where table_name in ('platform_slot','browse_request_log');"
# 2) 四个入口 200；平台/媒体/电商新版本健康
curl -s -o /dev/null -w '%{http_code}\n' http://localhost/shop/
curl -s -o /dev/null -w '%{http_code}\n' http://localhost/platform/
curl -s -o /dev/null -w '%{http_code}\n' http://localhost/news/
curl -s -o /dev/null -w '%{http_code}\n' http://localhost/feed/
# 3) 平台广告位登记由媒体同步后应有行；例如：
docker compose exec -T platform-db psql -U postgres -d adplatform -Atc \
  "select slot_key,media_member_id,coalesce(placement,'') from platform_slot order by slot_key;"
```

真实补报验收（等价于本地已做，可重复）：停平台 → 消费者在电商浏览并 POST `/shop/api/browse` → 本地 `browse_event.synced=false, sync_attempts=1` → 启平台 → 默认 60 秒内 `synced=true, sync_attempts=2`，新 uid 的 `user_interest` 标签各只 +1，`browse_request_log` 只有一条同 `requestId`；再次把同一事件置 `synced=false` 让调度重发同 `requestId`，权重和 `browse_request_log` 行数保持不变。详细脚本/结果见 `PHASE4_PLAN.md §10`。

## 8. 回滚与注意

- 回滚代码到旧 jar 时，新表/可空新列可保留（旧代码不读取它们）；不要为了回滚 `DROP` 新表或新列，也不要清库。
- 仅当确认数据损坏需要恢复时，才用 §3 的备份按库恢复（会丢失备份之后的新数据）；不要执行 `docker compose down -v`。
- 迁移脚本不对旧数据做 UPDATE/DELETE；线上若自行改过 schema，先比对本文 §2，再决定是否跳过。
- 线上部署与回贴验证结果由用户执行，本地不能视为线上已升级。
