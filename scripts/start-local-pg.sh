#!/usr/bin/env bash
# 本地 PostgreSQL 启动脚本（免系统服务，数据存于 .pgdata/）
# 前置：.tools/pgsql/pgsql/bin 下需有 PostgreSQL 二进制（见 README“本地 PostgreSQL”一节）
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PGBIN="$ROOT/.tools/pgsql/pgsql/bin"
PGDATA="$ROOT/.pgdata"
PORT=5432

if [ ! -x "$PGBIN/postgres.exe" ]; then
  echo "未找到 PostgreSQL 二进制：$PGBIN/postgres.exe"
  exit 1
fi

if [ ! -d "$PGDATA" ]; then
  echo "首次运行，初始化数据目录..."
  "$PGBIN/initdb.exe" -D "$PGDATA" -U postgres --auth=trust -E UTF8
  echo "ALTER USER postgres WITH PASSWORD 'postgres';" | "$PGBIN/postgres.exe" --single -D "$PGDATA" postgres
fi

if "$PGBIN/pg_isready.exe" -h localhost -p "$PORT" -U postgres >/dev/null 2>&1; then
  echo "PostgreSQL 已在 $PORT 运行，无需重复启动"
else
  echo "启动 PostgreSQL（前台运行，另开终端执行 init-dbs.sh 建库；Ctrl+C 停止）..."
  exec "$PGBIN/postgres.exe" -D "$PGDATA" -p "$PORT"
fi
