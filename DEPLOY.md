# 部署指南（子域名方案）

本项目用 Docker Compose 一键部署 4 个独立站点 + 4 个独立数据库 + 1 个 Nginx。线上用**一个域名下的 4 个子域名**，本地仍可用 `localhost/shop/` 等路径访问。

> 已有第三阶段数据的线上升级到当前第四阶段：先按 [UPGRADE_3_TO_4.md](UPGRADE_3_TO_4.md) 备份并执行 `scripts/migrate-3-to-4.sh --apply`；**不要**重复执行旧阶段的一次性时间/归属回填，也不要 `docker compose down -v`。全新安装仍按本文首次启动即可。

## 2026-12-28 更新脚本与运维补充

- `scripts/deploy-update.sh` 会先保留原目录 `.env`、校验新版本 Compose 配置，再切换目录；检测到 `/opt/ad-system/certs` 已有证书时自动启用 HTTPS Compose 覆盖文件。构建或启动失败时自动恢复旧目录并尝试拉起旧容器；成功后只清理带时间戳的本轮备份，不再覆盖历史备份。
- 四个应用镜像、Compose 所有数据库/应用/Nginx 已统一 `TZ=Asia/Shanghai`，日志、数据库时区和页面展示时间保持一致。
- 旧库升级可执行 `bash scripts/migrate-4-to-5.sh`；即使未手工执行，新实体的 `@Index`、`serve_user_lock` 与 `cpm_progress` 也会由 Hibernate `ddl-auto:update` 在启动时补齐。
- 登录失败锁定与注册限流为单平台实例内存实现；横向扩容时请迁移到 Redis/数据库共享计数。

## 一、站点与子域名规划

假设你的域名是 `example.com`（下全部替换成你的真实域名）：

| 站点 | 线上地址 | 后端容器 |
|---|---|---|
| 电商（精选商城） | `shop.example.com` | ecommerce |
| 广告平台 | `platform.example.com` | ad-platform |
| 新闻媒体 | `news.example.com` | news-media |
| 信息流媒体 | `feed.example.com` | feed-media |

Nginx 已按子域名前缀自动分发（`nginx/nginx.conf` 的 `map` 规则），**对任意根域名通用**，不需要改代码里的域名。

## 二、DNS 解析

在域名解析后台添加 4 条 A 记录，全部指向服务器公网 IP：

```
shop      A  <服务器IP>
platform  A  <服务器IP>
news      A  <服务器IP>
feed      A  <服务器IP>
```

等待解析生效（`ping shop.example.com` 能通）。

## 三、启动服务（Alibaba Cloud Linux 3 实操）

以下命令在**服务器上**执行（SSH 登录后）。Alibaba Cloud Linux 3 用 `dnf` 包管理。

### 3.1 安装 Docker

```bash
# 安装依赖与 Docker 仓库
sudo dnf install -y dnf-plugins-core
sudo dnf config-manager --add-repo https://download.docker.com/linux/centos/docker-ce.repo
sudo dnf install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin

# 启动并设置开机自启
sudo systemctl enable --now docker

# 验证
docker --version && docker compose version
```

### 3.2 配置 Docker 镜像加速（国内必配）

```bash
sudo mkdir -p /etc/docker
sudo tee /etc/docker/daemon.json >/dev/null <<'EOF'
{
  "registry-mirrors": [
    "https://docker.m.daocloud.io",
    "https://docker.1ms.run"
  ]
}
EOF
sudo systemctl daemon-reload
sudo systemctl restart docker
```

> 镜像加速地址可能变化，若拉取仍失败，换成你阿里云账号「容器镜像服务 → 镜像加速器」里的专属地址。

### 3.3 上传项目代码

**方式 A：服务器直接 git clone**（国内访问 GitHub 可能慢/失败）：

```bash
cd ~
git clone https://github.com/9527LYF/ad-puttinng-system.git
cd ad-system
```

**方式 B：本地打包上传**（git clone 失败时用）：

在你本地 Windows PowerShell 执行（先在本地装好 git 或直接用压缩工具把项目目录打包成 zip，排除 `node_modules`、`target`、`.git`）：

```powershell
# 在本地项目父目录打包（用 git 保证只含受版本控制的文件）
cd d:\proj
git -C ad-system archive --format=zip -o ad-system.zip HEAD
# 上传到服务器（替换用户名和IP）
scp ad-system.zip root@<服务器公网IP>:~/
```

然后服务器解压：

```bash
cd ~ && unzip -o ad-system.zip -d ad-system && cd ad-system
```

### 3.4 启动

Dockerfile 已配置 npm 淘宝源 + maven 阿里云源，构建会走国内镜像。

启动前先在项目目录准备 `.env`（compose 会强制校验下列变量，缺任意一个都会报错）：

```bash
cd ~/ad-system
cp .env.example .env    # 首次部署；已有 .env 则手动补齐缺失项
```

`.env` 必填项：`ECOMMERCE_API_KEY/SECRET`、`NEWS_API_KEY/SECRET`、`FEED_API_KEY/SECRET`、`PLATFORM_API_KEY/SECRET`、`ECOMMERCE_SERVICE_USERNAME/PASSWORD`，以及 **`IDENTITY_SECRET`**（消费者身份 token 的 HMAC 签名密钥，2026-12-26 阶段6 新增，平台容器缺它会直接启动失败；建议用 `openssl rand -hex 32` 生成随机值）。

> 如果启动时报 `required variable FEED_API_KEY is missing`，说明服务器的旧 `.env` 还没补齐信息流站点密钥；先追加 `FEED_API_KEY` 和 `FEED_API_SECRET`（Secret 用 `openssl rand -hex 24` 生成，至少 32 位），并确认 `APP_CORS_ALLOWED_ORIGINS` 包含四个 `https://*.liyifei22529.xyz` 来源。补齐后再启动，平台启动时会自动同步内置会员凭证到数据库。

> 旧 `.env` 升级到阶段6 时：只需追加 `IDENTITY_SECRET=<随机长字符串>`；换密钥后此前签发的消费者 token 全部失效，消费者需要重新登录一次。无数据库结构变更、无需手工 SQL。

> 阶段7 安全加固：生产启动会拒绝 `change-me` 占位值、少于 32 位的密钥、与 API Key 相同的密钥（平台同时校验三个会员密钥和服务账号密码）。若旧 `.env` 里仍是占位值，请先用 `openssl rand -hex 24` 生成新值后重启即可：平台启动时会自动把 `.env` 中的三个内置会员 Key/Secret 与服务账号密码同步到数据库（无需手工 SQL）。另：Swagger/OpenAPI 仅 `dev` profile 开启，生产默认关闭。

```bash
docker compose up --build -d
```

首次构建要拉基础镜像 + 编译四个前后端，约 5~15 分钟。查看进度：`docker compose logs -f`。

### 3.5 验证

```bash
docker compose ps                      # 9 个容器都应 Up（含 4 个 db）
curl -I http://shop.example.com/       # 应返回 200
```

此时用 **HTTP** 访问四个子域名应该都能打开。

## 四、HTTPS（强烈建议）

线上域名 `liyifei22529.xyz` 使用阿里云 DNS（NS 为 `dns29.hichina.com` / `dns30.hichina.com`）。推荐用 `acme.sh` 的阿里云 DNS API 申请一张 `*.liyifei22529.xyz` 通配符证书，四个子域名共用，并自动续期。

### 4.1 阿里云 RAM 授权

在阿里云控制台「RAM 访问控制 → 用户」创建一个专用用户并生成 AccessKey，授予 DNS 权限（`AliyunDNSFullAccess`，或至少允许解析记录的查询、添加、修改、删除）。不要使用主账号 AccessKey。

### 4.2 申请并安装证书

在服务器执行：

```bash
sudo mkdir -p /opt/ad-system/certs
sudo chown -R "$USER":"$USER" /opt/ad-system/certs

curl -fsSL https://get.acme.sh | sh -s email=YOUR_EMAIL@example.com
source ~/.bashrc

# 仅在本机当前 shell 设置，不要把 AccessKey 写入仓库或截图
read -rsp "Ali_Key: " Ali_Key; echo
read -rsp "Ali_Secret: " Ali_Secret; echo
export Ali_Key Ali_Secret

~/.acme.sh/acme.sh --set-default-ca --server letsencrypt
~/.acme.sh/acme.sh --issue --dns dns_ali -d "liyifei22529.xyz" -d "*.liyifei22529.xyz" --keylength ec-384
```

> 把 `YOUR_EMAIL@example.com` 替换成真实的 ASCII 邮箱地址，不能包含中文或保留占位符，否则 Let's Encrypt 会报 `contact email contains non-ASCII characters`。如果已经用占位邮箱安装过 `acme.sh`，先删除 `~/.acme.sh/account.conf` 里的旧 `ACCOUNT_EMAIL` 行，再执行 `~/.acme.sh/acme.sh --register-account -m 真实邮箱 --server letsencrypt`。
>
> 两条 `read` 命令请逐行执行：看到提示后再粘贴对应密钥并回车，不要整段粘贴（否则 `read` 会吞掉后面的命令）。新版 `acme.sh` 已不接受 `ec-256`，会提示改用 `ec-384`；证书仍为 ECC 证书，安装时继续使用 `--ecc`。

### 4.3 启用 HTTPS Compose

仓库已提供 `docker-compose.https.yml` 和 `nginx/nginx-ssl.conf`。把证书安装到固定目录，并设置续期后自动重启 Nginx：

```bash
cd ~/ad-system

~/.acme.sh/acme.sh --install-cert -d "liyifei22529.xyz" --ecc --key-file /opt/ad-system/certs/privkey.pem --fullchain-file /opt/ad-system/certs/fullchain.pem --reloadcmd "cd $HOME/ad-system && docker compose -f docker-compose.yml -f docker-compose.https.yml restart nginx"
```

启动带 HTTPS 的 Nginx：

```bash
docker compose -f docker-compose.yml -f docker-compose.https.yml up -d --force-recreate nginx
```

确认阿里云安全组已放行入方向 TCP `443`；如果服务器启用了 firewalld，再执行：

```bash
if systemctl is-active --quiet firewalld; then
  sudo firewall-cmd --permanent --add-service=https
  sudo firewall-cmd --reload
fi
```

### 4.4 验证与自动续期

```bash
docker compose -f docker-compose.yml -f docker-compose.https.yml ps nginx
docker compose -f docker-compose.yml -f docker-compose.https.yml exec nginx nginx -t

for host in shop platform news feed; do
  curl -I "https://${host}.liyifei22529.xyz/"
done
```

四条都应返回 `HTTP/2 200` 或 `HTTP/1.1 200`；访问 `http://` 应返回 `301` 跳转到 `https://`。`acme.sh` 安装时会自动写入当前用户 crontab，按 60 天左右自动续期并执行上面的 reload 命令。

> 证书与私钥保存在 `/opt/ad-system/certs`，位于项目目录之外，不会被一键更新脚本覆盖。完成证书安装后，`scripts/deploy-update.sh` 会自动检测并继续使用 `docker-compose.https.yml`，后续一键更新不会退回 HTTP。

## 五、身份识别在子域名下的行为

登录组件 `IdentityLogin.jsx` 的 `platformApiBase()` 会自动从当前 hostname 推导平台地址：

- `shop.example.com` → `https://platform.example.com/api`
- 本地 `localhost:8081` → `http://localhost:8082/api`
- 本地 `localhost/shop/` → `/platform/api`

因此三站登录都打到同一个平台身份中心，签名 token 由平台签发、跨站验签，**同一账号在任意子域名都被识别为同一用户**。注意 localStorage 按域名隔离，每个子域名的登录态独立——需在各自站点分别登录一次。

## 六、常见运维

```bash
# 查看状态
docker compose ps

# 重启某站（数据不丢）
docker compose restart ecommerce

# 改代码后增量更新某站
docker compose up --build -d ecommerce

# 查看日志
docker compose logs -f ad-platform

# 停止 / 启动全部（数据保留在 volume）
docker compose stop
docker compose start

# 彻底删除（含数据库数据，谨慎）
docker compose down -v
```

## 七、部署检查清单

- [ ] 4 个子域名 DNS 解析到服务器
- [ ] 服务器放行 80 / 443 端口（云安全组 + 系统防火墙）
- [ ] Docker + Compose 已安装，镜像加速已配
- [ ] `docker compose up --build -d` 后 9 个容器全 Up
- [ ] 四个子域名 HTTP 访问正常
- [ ] HTTPS 证书配置并自动跳转
- [ ] 三站分别用同一账号登录，验证跨站身份识别
- [ ] 电商浏览 → 媒体站看到相关广告（精准投放主链）
