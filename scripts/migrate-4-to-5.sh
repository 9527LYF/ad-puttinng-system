#!/usr/bin/env bash
# 4→5 增量迁移：只加表/列/索引，可重复执行；执行前请备份四个库，禁止 down -v。
set -euo pipefail
cd "$(dirname "$0")/.."
SQL_DIR=scripts/migrations/4_to_5
run() {
  local db_service="$1" db_name="$2" file="$3"
  echo "==> $db_service / $db_name : $file"
  docker compose exec -T "$db_service" psql -v ON_ERROR_STOP=1 -U postgres -d "$db_name" < "$SQL_DIR/$file"
}
run platform-db adplatform adplatform.sql
run ecommerce-db ecommerce ecommerce.sql
run news-db newsmedia newsmedia.sql
run feed-db feedmedia feedmedia.sql
echo "迁移完成：四库增量已执行（可重复执行）。请重启四站后端使新 jar 生效。"
