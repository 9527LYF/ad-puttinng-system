-- 4→5 平台库增量（只加表/列/索引，可重复执行）
ALTER TABLE ad ADD COLUMN IF NOT EXISTS external_id varchar(128);
ALTER TABLE ad ADD COLUMN IF NOT EXISTS version bigint DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_ad_member_external ON ad (member_id, external_id);

ALTER TABLE ad_request_log ADD COLUMN IF NOT EXISTS serve_id varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_ad_request_serve_id ON ad_request_log (serve_id);

ALTER TABLE impression ADD COLUMN IF NOT EXISTS serve_id varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_impression_serve_id ON impression (serve_id);

ALTER TABLE click ADD COLUMN IF NOT EXISTS serve_id varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_click_serve_id ON click (serve_id);

ALTER TABLE platform_user ADD COLUMN IF NOT EXISTS token_expires_at timestamp;
ALTER TABLE consumer_user ADD COLUMN IF NOT EXISTS token_version integer DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_member_api_key ON member (api_key);
