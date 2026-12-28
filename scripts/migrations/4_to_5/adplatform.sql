-- 4→5 平台库增量（只加表/列/索引，可重复执行）
ALTER TABLE ad ADD COLUMN IF NOT EXISTS external_id varchar(128);
ALTER TABLE ad ADD COLUMN IF NOT EXISTS version bigint DEFAULT 0;
UPDATE ad SET version = 0 WHERE version IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_ad_member_external ON ad (member_id, external_id);

ALTER TABLE ad_request_log ADD COLUMN IF NOT EXISTS serve_id varchar(64);
ALTER TABLE ad_request_log ADD COLUMN IF NOT EXISTS fallback boolean NOT NULL DEFAULT false;
CREATE UNIQUE INDEX IF NOT EXISTS uk_ad_request_serve_id ON ad_request_log (serve_id);
CREATE TABLE IF NOT EXISTS serve_user_lock (
    uid varchar(255) PRIMARY KEY,
    updated_at timestamp NOT NULL
);
CREATE TABLE IF NOT EXISTS cpm_progress (
    id bigserial PRIMARY KEY,
    ad_id bigint NOT NULL,
    media_member_id bigint NOT NULL,
    impression_count bigint NOT NULL,
    CONSTRAINT uk_cpm_progress_ad_media UNIQUE (ad_id, media_member_id)
);

ALTER TABLE impression ADD COLUMN IF NOT EXISTS serve_id varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_impression_serve_id ON impression (serve_id);

ALTER TABLE click ADD COLUMN IF NOT EXISTS serve_id varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_click_serve_id ON click (serve_id);

ALTER TABLE platform_user ADD COLUMN IF NOT EXISTS token_expires_at timestamp;
ALTER TABLE consumer_user ADD COLUMN IF NOT EXISTS token_version integer DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_member_api_key ON member (api_key);
CREATE INDEX IF NOT EXISTS idx_impression_ad_id ON impression (ad_id);
CREATE INDEX IF NOT EXISTS idx_impression_media_created ON impression (media_member_id, created_at);
CREATE INDEX IF NOT EXISTS idx_impression_slot_id ON impression (slot_id);
CREATE INDEX IF NOT EXISTS idx_impression_ad_media ON impression (ad_id, media_member_id);
CREATE INDEX IF NOT EXISTS idx_click_ad_id ON click (ad_id);
CREATE INDEX IF NOT EXISTS idx_click_media_created ON click (media_member_id, created_at);
CREATE INDEX IF NOT EXISTS idx_click_slot_id ON click (slot_id);
CREATE INDEX IF NOT EXISTS idx_ad_request_uid_created ON ad_request_log (uid, created_at);
CREATE INDEX IF NOT EXISTS idx_ad_request_uid_slot ON ad_request_log (uid, slot_id);
CREATE INDEX IF NOT EXISTS idx_ad_request_uid_fallback_created ON ad_request_log (uid, fallback, created_at);
CREATE INDEX IF NOT EXISTS idx_settlement_media_member ON settlement (media_member_id);
CREATE INDEX IF NOT EXISTS idx_settlement_ad_id ON settlement (ad_id);
CREATE INDEX IF NOT EXISTS idx_user_interest_platform_uid ON user_interest (platform_uid);
CREATE INDEX IF NOT EXISTS idx_platform_user_token ON platform_user (token);
CREATE INDEX IF NOT EXISTS idx_platform_slot_media_member ON platform_slot (media_member_id);
CREATE INDEX IF NOT EXISTS idx_ad_status_member ON ad (status, member_id);
