ALTER TABLE slot ADD COLUMN IF NOT EXISTS sync_pending boolean DEFAULT false;
ALTER TABLE slot ADD COLUMN IF NOT EXISTS last_sync_error varchar(255);
