#!/usr/bin/env bash
# 生成新的四站/平台跨站密钥并更新 .env；随后同步更新平台 member 表并重启四站后端。
set -euo pipefail
cd "$(dirname "$0")/.."
rand() { openssl rand -hex 24 2>/dev/null || (date +%s%N | sha256sum | cut -c1-48); }
if [ ! -f .env ]; then cp .env.example .env; fi
sed -i.bak -E \
  -e "s/^ECOMMERCE_API_SECRET=.*/ECOMMERCE_API_SECRET=$(rand)/" \
  -e "s/^NEWS_API_SECRET=.*/NEWS_API_SECRET=$(rand)/" \
  -e "s/^FEED_API_SECRET=.*/FEED_API_SECRET=$(rand)/" \
  -e "s/^PLATFORM_API_SECRET=.*/PLATFORM_API_SECRET=$(rand)/" .env
# shellcheck disable=SC1091
source .env
echo "已生成新密钥到 .env；请执行以下 SQL 更新平台 member 表并重启四站："
cat <<SQL
UPDATE member SET secret='${ECOMMERCE_API_SECRET}' WHERE api_key='${ECOMMERCE_API_KEY}';
UPDATE member SET secret='${NEWS_API_SECRET}' WHERE api_key='${NEWS_API_KEY}';
UPDATE member SET secret='${FEED_API_SECRET}' WHERE api_key='${FEED_API_KEY}';
SQL
echo "示例：docker compose exec -T platform-db psql -U postgres -d adplatform -c \"<上面的 UPDATE>\" && docker compose up -d --force-recreate ecommerce ad-platform news-media feed-media"
