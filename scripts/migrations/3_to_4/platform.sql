-- 3 → 4 升级：adplatform 库
-- 4A：平台广告位登记表（媒体通过签名接口 /api/media/slots/sync 同步）
-- 4C：浏览行为请求幂等记录表（requestId 唯一，重复请求不再累加兴趣权重）
-- 仅创建新表；不修改旧业务数据。可安全重复执行。
BEGIN;

CREATE TABLE IF NOT EXISTS platform_slot (
    id BIGSERIAL PRIMARY KEY,
    slot_key VARCHAR(255) NOT NULL,
    media_member_id BIGINT NOT NULL,
    name VARCHAR(255),
    size VARCHAR(255),
    placement VARCHAR(255),
    enabled BOOLEAN,
    updated_at TIMESTAMP WITHOUT TIME ZONE,
    CONSTRAINT uki9byl5r8g3ss2n1cp9igpbae1 UNIQUE (slot_key)
);

-- 若 platform_slot 已以别的方式建好但缺唯一约束，则补上（同名则跳过）。
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uki9byl5r8g3ss2n1cp9igpbae1'
          AND conrelid = 'platform_slot'::regclass
    ) THEN
        ALTER TABLE platform_slot
            ADD CONSTRAINT uki9byl5r8g3ss2n1cp9igpbae1 UNIQUE (slot_key);
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS browse_request_log (
    id BIGSERIAL PRIMARY KEY,
    request_id VARCHAR(128) NOT NULL,
    platform_uid VARCHAR(255),
    created_at TIMESTAMP WITHOUT TIME ZONE,
    CONSTRAINT uk_browse_request_id UNIQUE (request_id)
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uk_browse_request_id'
          AND conrelid = 'browse_request_log'::regclass
    ) THEN
        ALTER TABLE browse_request_log
            ADD CONSTRAINT uk_browse_request_id UNIQUE (request_id);
    END IF;
END $$;

COMMIT;
