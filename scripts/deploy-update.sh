#!/bin/bash
# 服务器一键更新：从 GitHub codeload 下载最新 main 分支代码并重建容器
# 数据库数据在 Docker named volume 中，重建不会丢失；不需要 down -v
# 用法：bash ~/deploy-update.sh  ；或指定目录：APP_DIR=/path/to/ad-system bash ~/deploy-update.sh
set -Eeuo pipefail

REPO="9527LYF/ad-puttinng-system"
TMP_DIR="$HOME/.ad-system-update"
ZIP="$TMP_DIR/latest.zip"

# docker / 文件清理可能需要 sudo（admin 用户）；探测一下用哪种
if sudo -n true 2>/dev/null; then
  DOCKER="sudo docker"
  SUDO="sudo"
else
  DOCKER="docker"
  SUDO=""
fi

# 探测项目目录：① 环境变量手动指定 ② 容器 compose 标签 ③ 常见路径搜索
echo "==> [0/7] 探测项目目录..."
if [ -n "${APP_DIR:-}" ] && [ -f "$APP_DIR/docker-compose.yml" ]; then
  echo "使用手动指定的目录"
elif [ -f "$HOME/ad-system/docker-compose.yml" ]; then
  APP_DIR="$HOME/ad-system"
elif [ -f "$HOME/ad-puttinng-system/docker-compose.yml" ]; then
  APP_DIR="$HOME/ad-puttinng-system"
else
  LABEL_DIR=$($DOCKER inspect ad-system-ecommerce-1 --format '{{index .Config.Labels "com.docker.compose.project.working_dir"}}' 2>/dev/null || true)
  if [ -n "$LABEL_DIR" ] && [ -f "$LABEL_DIR/docker-compose.yml" ]; then
    APP_DIR="$LABEL_DIR"
  else
    APP_DIR=$(find "$HOME" /opt /srv -maxdepth 5 -name docker-compose.yml -not -path '*/node_modules/*' 2>/dev/null | head -1 | xargs -r dirname)
  fi
fi
if [ -z "${APP_DIR:-}" ] || [ ! -f "$APP_DIR/docker-compose.yml" ]; then
  echo "找不到项目目录。请用：APP_DIR=/你的/项目路径 bash ~/deploy-update.sh" && exit 1
fi
echo "项目目录: $APP_DIR  (docker 命令: $DOCKER)"

echo "==> [1/7] 下载最新代码 (GitHub codeload)..."
mkdir -p "$TMP_DIR"
curl -fL --retry 3 -o "$ZIP" "https://codeload.github.com/${REPO}/zip/refs/heads/main"

echo "==> [2/7] 解压到临时目录..."
rm -rf "$TMP_DIR/extract"
mkdir -p "$TMP_DIR/extract"
unzip -q -o "$ZIP" -d "$TMP_DIR/extract"
SRC=$(find "$TMP_DIR/extract" -maxdepth 1 -type d -name 'ad-puttinng-system-*' | head -1)
if [ -z "$SRC" ]; then
  echo "解压失败：找不到源码目录" && exit 1
fi

# .env 不在 Git 仓库中，必须从旧目录保留；否则 compose 的必填变量校验会直接失败。
PRESERVED_ENV="$TMP_DIR/preserved.env"
HAS_ENV=0
if [ -f "$APP_DIR/.env" ]; then
  cp -p "$APP_DIR/.env" "$PRESERVED_ENV"
  cp -p "$PRESERVED_ENV" "$SRC/.env"
  HAS_ENV=1
elif ! env | grep -q '^IDENTITY_SECRET='; then
  echo "未找到 $APP_DIR/.env，且当前 shell 未导出 IDENTITY_SECRET；请先恢复 .env 再更新。" >&2
  exit 1
fi

echo "==> [3/7] 校验新版本配置与脚本..."

# 证书安装在项目目录之外；存在证书时自动启用 HTTPS Compose 覆盖文件，
# 避免一键更新后 Nginx 回退到 HTTP 配置。
CERT_DIR="/opt/ad-system/certs"
HTTPS_COMPOSE=0
if [ -f "$CERT_DIR/fullchain.pem" ] && [ -f "$CERT_DIR/privkey.pem" ]; then
  HTTPS_COMPOSE=1
fi

compose() {
  if [ "$HTTPS_COMPOSE" = "1" ] && [ -f docker-compose.https.yml ]; then
    $DOCKER compose -f docker-compose.yml -f docker-compose.https.yml "$@"
  else
    $DOCKER compose "$@"
  fi
}

(
  cd "$SRC"
  compose config --quiet
  bash -n scripts/deploy-update.sh
)

BACKUP_DIR="${APP_DIR}.bak.$(date +%Y%m%d%H%M%S)"
SWITCHED=0
rollback() {
  local status=$?
  trap - ERR
  if [ "$SWITCHED" = "1" ] && [ -d "$BACKUP_DIR" ]; then
    echo "更新失败，正在恢复旧目录与旧容器..." >&2
    cd /
    $SUDO rm -rf "$APP_DIR" || true
    $SUDO mv "$BACKUP_DIR" "$APP_DIR" || true
    if [ -f "$APP_DIR/docker-compose.yml" ]; then
      if [ -f "$APP_DIR/docker-compose.https.yml" ] && [ "$HTTPS_COMPOSE" = "1" ]; then
        (cd "$APP_DIR" && $DOCKER compose -f docker-compose.yml -f docker-compose.https.yml up -d --no-build) || true
      else
        (cd "$APP_DIR" && $DOCKER compose up -d --no-build) || true
      fi
    fi
  fi
  exit "$status"
}
trap rollback ERR

echo "==> [4/7] 停止旧容器并切换代码（保留数据库卷、.env 与日志）..."
cd "$APP_DIR"
compose down
$SUDO mv "$APP_DIR" "$BACKUP_DIR"
SWITCHED=1
mkdir -p "$APP_DIR"
cp -a "$SRC/." "$APP_DIR/"
if [ "$HAS_ENV" = "1" ]; then
  cp -p "$PRESERVED_ENV" "$APP_DIR/.env"
fi
if [ -d "$BACKUP_DIR/logs" ]; then
  $SUDO rm -rf "$APP_DIR/logs"
  $SUDO cp -a "$BACKUP_DIR/logs" "$APP_DIR/logs" 2>/dev/null || true
fi
cd "$APP_DIR"

echo "==> [5/7] 重建镜像..."
compose build 2>/dev/null || { echo "构建缓存异常，清理后重试..."; $DOCKER builder prune -f; compose build --no-cache; }

echo "==> [6/7] 启动新容器..."
# 镜像已在第 5 步构建完成；这里不要再传 --build，避免重复构建触发 BuildKit 缓存异常。
compose up -d
compose restart nginx

SWITCHED=0
trap - ERR
echo "==> [7/7] 清理备份与临时文件..."
$SUDO rm -rf "$BACKUP_DIR" "$TMP_DIR" || echo "旧备份清理失败，可稍后手动删除 '$BACKUP_DIR'" >&2

echo ""
echo "更新完成。查看状态：$DOCKER compose ps"
