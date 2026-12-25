ALTER TABLE slot ADD COLUMN IF NOT EXISTS sync_pending boolean DEFAULT false;
ALTER TABLE slot ADD COLUMN IF NOT EXISTS last_sync_error varchar(255);
CREATE INDEX IF NOT EXISTS idx_content_published_at ON content (published_at);
