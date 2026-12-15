#!/bin/bash
# 服务器一键更新：从 GitHub codeload 下载最新 main 分支代码并重建容器
# 用法：在服务器 ~/ad-system 目录外执行  bash ~/deploy-update.sh
# 数据库数据在 Docker named volume 中，重建容器不会丢失；不需要 down -v
set -e

REPO="9527LYF/ad-puttinng-system"
APP_DIR="$HOME/ad-system"
TMP_DIR="$HOME/.ad-system-update"
ZIP="$TMP_DIR/latest.zip"

echo "==> [1/5] 下载最新代码 (GitHub codeload)..."
mkdir -p "$TMP_DIR"
curl -fL --retry 3 -o "$ZIP" "https://codeload.github.com/${REPO}/zip/refs/heads/main"

echo "==> [2/5] 解压到临时目录..."
rm -rf "$TMP_DIR/extract"
mkdir -p "$TMP_DIR/extract"
unzip -q -o "$ZIP" -d "$TMP_DIR/extract"
SRC=$(find "$TMP_DIR/extract" -maxdepth 1 -type d -name 'ad-puttinng-system-*' | head -1)
if [ -z "$SRC" ]; then
  echo "解压失败：找不到源码目录" && exit 1
fi

echo "==> [3/5] 备份旧目录并替换为新代码..."
if [ -d "$APP_DIR" ]; then
  rm -rf "$APP_DIR.bak"
  mv "$APP_DIR" "$APP_DIR.bak"
fi
mkdir -p "$(dirname "$APP_DIR")"
cp -r "$SRC" "$APP_DIR"

echo "==> [4/6] 停止旧容器（保留数据库卷，数据不丢）..."
cd "$APP_DIR"
docker compose down

echo "==> [5/6] 重建并启动容器..."
# down 后 build 缓存偶发损坏（找不到 target/*.jar），按需清理
docker compose build 2>/dev/null || { echo "构建缓存异常，清理后重试..."; docker builder prune -f; docker compose build --no-cache; }
docker compose up --build -d
# 强制重启 Nginx，刷新容器 IP 解析缓存，避免更新后 502
docker compose restart nginx

echo "==> [6/6] 清理旧备份与临时文件..."
rm -rf "$APP_DIR.bak" "$TMP_DIR"

echo ""
echo "✅ 更新完成！查看状态：docker compose ps"
