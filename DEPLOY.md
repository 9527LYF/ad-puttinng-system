# 部署指南（子域名方案）

本项目用 Docker Compose 一键部署 4 个独立站点 + 4 个独立数据库 + 1 个 Nginx。线上用**一个域名下的 4 个子域名**，本地仍可用 `localhost/shop/` 等路径访问。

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

## 三、启动服务

服务器安装 Docker + Docker Compose 后：

```bash
cd /path/to/ad-system
docker compose up --build -d
```

国内服务器拉不动 Docker Hub 时，先配镜像加速（见 README「Docker Compose」章节），再启动。首次构建需拉取基础镜像并编译四个前后端，耗时较长。

验证：

```bash
docker compose ps                      # 9 个容器都应 Up
curl -I http://shop.example.com/       # 应返回 200
```

此时用 **HTTP** 访问四个子域名应该都能打开。

## 四、HTTPS（强烈建议）

用 Let's Encrypt 免费证书，推荐一张通配符证书覆盖全部子域名。以 certbot 为例：

```bash
# 1. 安装 certbot（Ubuntu/Debian）
sudo apt install certbot

# 2. 申请通配符证书（需 DNS-01 验证，按提示在域名后台添加 TXT 记录）
sudo certbot certonly --manual --preferred-challenges dns \
  -d example.com -d '*.example.com'

# 证书生成在 /etc/letsencrypt/live/example.com/
```

然后在服务器上新建 `nginx/nginx-ssl.conf`（挂载方式与 nginx.conf 相同），把 80 端口 server 改成：

```nginx
server {
    listen 443 ssl http2;
    server_name ~^(shop|platform|news|feed)\..+$;
    ssl_certificate     /etc/letsencrypt/live/example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/example.com/privkey.pem;

    add_header Cache-Control "no-cache, no-store, must-revalidate" always;

    location / {
        proxy_pass $site_upstream;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}

# HTTP 自动跳转 HTTPS
server {
    listen 80;
    server_name ~^(shop|platform|news|feed)\..+$;
    return 301 https://$host$request_uri;
}
```

`map $host $site_upstream` 段保持不变（放在 http 块顶部）。把 `docker-compose.yml` 里 nginx 的 volumes 改为挂载 `nginx-ssl.conf`，并把证书目录挂载进去：

```yaml
  nginx:
    volumes:
      - ./nginx/nginx-ssl.conf:/etc/nginx/nginx.conf:ro
      - /etc/letsencrypt:/etc/letsencrypt:ro
    ports:
      - "80:80"
      - "443:443"
```

重启：`docker compose up -d nginx`

证书续期：`sudo certbot renew`（建议配 crontab 定时执行）。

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
