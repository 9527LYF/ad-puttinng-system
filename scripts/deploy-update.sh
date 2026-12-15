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

echo "==> [4/5] 重建并启动容器..."
cd "$APP_DIR"
docker compose up --build -d

echo "==> [5/5] 清理旧备份与临时文件..."
rm -rf "$APP_DIR.bak" "$TMP_DIR"

echo ""
echo "✅ 更新完成！查看状态：docker compose ps"
