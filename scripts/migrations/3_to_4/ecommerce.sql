-- 3 → 4 升级：ecommerce 库
-- 4C：浏览事件补报状态字段（首次上报也计一次尝试；旧数据保持 NULL，代码按 0 次处理）
-- 只加可空列，不改旧 browse_event 数据，也不回填历史请求记录。可安全重复执行。
BEGIN;

ALTER TABLE browse_event ADD COLUMN IF NOT EXISTS sync_attempts INTEGER;
ALTER TABLE browse_event ADD COLUMN IF NOT EXISTS last_sync_attempt_at TIMESTAMP WITHOUT TIME ZONE;

COMMIT;
