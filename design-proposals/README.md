# 广告平台前端 · 四套视觉方向预案

2026-12-19。用户选定 **D · 墨线 Focus**，并已落地到真实平台前端（登录页、管理员 6 个页面、投放商 / 媒体主工作台、弹窗与抽屉、≤1024px 抽屉导航）。
A / B / C 仅作为选型存档；样机中的数字为示意数据，实机数字来自本地 API。

打开 [index.html](index.html) 看选型时的对比总览，或直接打开任一方向的原尺寸样机：

| 方向 | 文件 | 关键词 | 适合 |
|---|---|---|---|
| A 晴空 SaaS | [option-a.html](option-a.html) | 白底、靛蓝、浅灰画布 | 求稳、耐看、低学习成本 |
| B 纸页 Editorial | [option-b.html](option-b.html) | 暖纸底、衬线大标题、朱红 | 个性、品牌调性、记忆点 |
| C 曜蓝 Command | [option-c.html](option-c.html) | 深蓝侧栏、渐变横幅、Bento 卡 | 汇报、品牌感、大气 |
| **D 墨线 Focus（已采纳）** | [option-d.html](option-d.html) | 黑色顶栏、细线、荧光绿、高密度 | 效率、紧凑、工具感 |

- 选型截图：`screenshots/option-{a,b,c,d}.png`（1440 宽、整页）；`overview.png` 为对比页整页预览。
- 重新生成选型截图（Windows + 本机 Chrome）：`node design-proposals/shot.mjs`（仅生成预览图）。
- **实机截图（方案 D 落地后，来自本地运行中的平台）**：`final/overview-1440.png`、`final/login-1440.png`、`final/members-1440.png`、`final/review-1440.png`、`final/interests-1440.png`、`final/ads-1440.png`、`final/settlements-1440.png`、`final/overview-390.png`、`final/mobile-drawer-390.png`、`final/settlements-390.png`。
- **消费者三站新登录页实机截图**：`final/login-ecommerce-1440.png`、`final/login-news-1440.png`、`final/login-feed-1440.png`，以及对应的 `final/login-*-390.png`（1440 与 390 两档）。
- 落地范围：`shared/frontend/theme.js` 平台 token（浅色、黑主按钮、荧光绿点缀）+ `shared/frontend/styles.css` / `site-styles.css` 的平台分区 + `ad-platform/frontend/src/console.css` 全量重写 + `App.jsx` / `Login.jsx` / `Overview.jsx` / `Dashboard.jsx` / `TrendChart.jsx` / `ui.jsx` 及少量页面告警清理。接口、权限、token、数据与路由契约均未改。
- 消费者三站登录页：`shared/frontend/IdentityLogin.jsx` 新增 `useIdentitySession` / `IdentityLoginPage` / `IdentityLoginLoading`，三站 `App.jsx` 以整页登录门接入；样式为 `shared/frontend/site-styles.css` 中的 `.idp*`（仅 `body[data-site="ecommerce|news|feed"]`）。电商保留商家演示入口；登录接口、token key、uid 规则未改。
- 验证记录（构建、真实 HTTP、Chrome 1440 / 390 浏览器实测、三角色越权）见仓库根 `PHASE2_PLAN.md` 末尾「广告平台前端 · 墨线 Focus（方案 D）」一节。
