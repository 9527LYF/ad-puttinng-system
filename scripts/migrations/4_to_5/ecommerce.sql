-- 4→5 电商库增量（只加列/索引，可重复执行）
ALTER TABLE ad ADD COLUMN IF NOT EXISTS sync_attempts integer DEFAULT 0;
ALTER TABLE ad ADD COLUMN IF NOT EXISTS last_sync_attempt_at timestamp;
