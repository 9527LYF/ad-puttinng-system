-- 4→5 电商库增量（只加列/索引，可重复执行）
ALTER TABLE ad ADD COLUMN IF NOT EXISTS sync_attempts integer DEFAULT 0;
ALTER TABLE ad ADD COLUMN IF NOT EXISTS last_sync_attempt_at timestamp;
ALTER TABLE product ADD COLUMN IF NOT EXISTS source varchar(16);
CREATE TABLE IF NOT EXISTS app_meta (meta_key varchar(80) PRIMARY KEY, meta_value varchar(255));
CREATE INDEX IF NOT EXISTS idx_browse_event_synced ON browse_event (synced);
CREATE INDEX IF NOT EXISTS idx_product_category ON product (category);
CREATE INDEX IF NOT EXISTS idx_browse_event_platform_uid ON browse_event (platform_uid);
CREATE INDEX IF NOT EXISTS idx_browse_event_retry ON browse_event (synced, sync_attempts, id);
