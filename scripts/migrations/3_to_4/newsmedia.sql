-- 3 → 4 升级：newsmedia 库
-- 4A：媒体广告位启停、更新时间与真实展示版位（表名是 slot，不是 ad_slot）
-- 只加可空列；旧行保留 NULL：enabled NULL 按启用处理，updated_at 由新代码/SeedData 补，
-- placement 不猜值（旧广告位需媒体主在广告位管理里选真实版位）。可安全重复执行。
BEGIN;

ALTER TABLE slot ADD COLUMN IF NOT EXISTS enabled BOOLEAN;
ALTER TABLE slot ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE slot ADD COLUMN IF NOT EXISTS placement VARCHAR(255);

COMMIT;
