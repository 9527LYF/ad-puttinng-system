#!/bin/bash
# 服务器一键更新：从 GitHub codeload 下载最新 main 分支代码并重建容器
# 数据库数据在 Docker named volume 中，重建不会丢失；不需要 down -v
# 用法：bash ~/deploy-update.sh  ；或指定目录：APP_DIR=/path/to/ad-system bash ~/deploy-update.sh
set -e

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
echo "==> [0/6] 探测项目目录..."
if [ -n "$APP_DIR" ] && [ -f "$APP_DIR/docker-compose.yml" ]; then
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
if [ -z "$APP_DIR" ] || [ ! -f "$APP_DIR/docker-compose.yml" ]; then
  echo "找不到项目目录。请用：APP_DIR=/你的/项目路径 bash ~/deploy-update.sh" && exit 1
fi
echo "项目目录: $APP_DIR  (docker 命令: $DOCKER)"

echo "==> [1/6] 下载最新代码 (GitHub codeload)..."
mkdir -p "$TMP_DIR"
curl -fL --retry 3 -o "$ZIP" "https://codeload.github.com/${REPO}/zip/refs/heads/main"

echo "==> [2/6] 解压到临时目录..."
rm -rf "$TMP_DIR/extract"
mkdir -p "$TMP_DIR/extract"
unzip -q -o "$ZIP" -d "$TMP_DIR/extract"
SRC=$(find "$TMP_DIR/extract" -maxdepth 1 -type d -name 'ad-puttinng-system-*' | head -1)
if [ -z "$SRC" ]; then
  echo "解压失败：找不到源码目录" && exit 1
fi

echo "==> [3/6] 备份旧目录并替换为新代码..."
if [ -d "$APP_DIR" ]; then
  $SUDO rm -rf "$APP_DIR.bak" || true
  $SUDO mv "$APP_DIR" "$APP_DIR.bak"
fi
mkdir -p "$(dirname "$APP_DIR")"
cp -r "$SRC" "$APP_DIR"

echo "==> [4/6] 停止旧容器（保留数据库卷，数据不丢）..."
cd "$APP_DIR"
$DOCKER compose down

echo "==> [5/6] 重建并启动容器..."
$DOCKER compose build 2>/dev/null || { echo "构建缓存异常，清理后重试..."; $DOCKER builder prune -f; $DOCKER compose build --no-cache; }
$DOCKER compose up --build -d
$DOCKER compose restart nginx

echo "==> [6/6] 清理旧备份与临时文件（失败不影响部署结果）..."
$SUDO rm -rf "$APP_DIR.bak" "$TMP_DIR" || echo "⚠️  旧备份清理失败（多为 root 属主文件权限问题），可稍后手动 $SUDO rm -rf '$APP_DIR.bak'；不影响本次部署"

echo ""
echo "✅ 更新完成！查看状态：$DOCKER compose ps"
