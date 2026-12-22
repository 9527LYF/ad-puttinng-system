#!/usr/bin/env bash
# 阶段 3 -> 阶段 4 数据库迁移：只加新表/新列，不删列、不重置、不回填旧业务归属。
# 用法（在服务器项目目录）：
#   1) 先备份四个库（见 UPGRADE_3_TO_4.md）
#   2) bash scripts/migrate-3-to-4.sh --apply
#   3) 部署最新代码（四个后端一起升级，不要 docker compose down -v）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ "${1:-}" != "--apply" ]; then
  echo "此脚本会向本地 docker compose 的四个数据库执行幂等迁移。"
  echo "请先备份（UPGRADE_3_TO_4.md），确认后再执行：bash scripts/migrate-3-to-4.sh --apply"
  exit 2
fi

if sudo -n true 2>/dev/null; then
  DOCKER="sudo docker"
else
  DOCKER="docker"
fi

migrate() {
  local service="$1"
  local db="$2"
  local file="$3"
  echo "==> $service / $db <- scripts/migrations/3_to_4/$file"
  $DOCKER compose exec -T "$service" psql -U postgres -d "$db" -v ON_ERROR_STOP=1 \
    < "$ROOT/scripts/migrations/3_to_4/$file"
}

migrate platform-db   adplatform   platform.sql
migrate ecommerce-db  ecommerce    ecommerce.sql
migrate news-db       newsmedia    newsmedia.sql
migrate feed-db       feedmedia    feedmedia.sql

echo "==> 3→4 数据库迁移完成（幂等）。现在部署最新代码；不需要、也不要执行 docker compose down -v。"
