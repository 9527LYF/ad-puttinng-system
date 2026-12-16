// 四站统一主题 token。每个站点有专属美学方向，antd token 与 styles.css 的 CSS 变量一一对应。
// 由 scripts/sync-frontend-shared.mjs 复制到各站 src/shared/。
export const brand = {
  // 数据驾驶舱：深墨蓝 + 霓虹青 + 等宽数字
  platform: {
    name: '广告平台', color: '#35d6c4', accent: '#f5a524',
    bg: '#0b1220', surface: '#121c2e', ink: '#e6edf7', muted: '#8ea0bb', line: '#22304a',
    radius: 12, headerBg: '#080e1a',
  },
  // 杂志感精品商城：暖米白 + 墨黑 + 朱砂
  ecommerce: {
    name: '精选商城', color: '#c0392b', accent: '#b45309',
    bg: '#faf8f4', surface: '#ffffff', ink: '#1c1917', muted: '#78716c', line: '#e8e2d8',
    radius: 4, headerBg: '#1c1917',
  },
  // 报纸编辑风：纸白 + 深灰 + 经典红
  news: {
    name: '新闻头条', color: '#9b1c1c', accent: '#1e3a5f',
    bg: '#f7f6f2', surface: '#fffefa', ink: '#1a1a1a', muted: '#5f5f5f', line: '#d8d5cd',
    radius: 2, headerBg: '#1a1a1a',
  },
  // 柔和社交风：浅灰蓝 + 圆润卡片 + 靛紫
  feed: {
    name: '微光信息流', color: '#6d5efc', accent: '#ec4899',
    bg: '#eef1f6', surface: '#ffffff', ink: '#273043', muted: '#7b879b', line: '#dfe5ef',
    radius: 16, headerBg: '#ffffff',
  },
}

export const baseTokens = { fontSize: 14 }

export const themeFor = (site) => {
  const b = brand[site] || brand.platform
  return {
    token: {
      colorPrimary: b.color,
      colorBgLayout: b.bg,
      colorBgContainer: b.surface,
      colorText: b.ink,
      colorTextSecondary: b.muted,
      colorTextTertiary: b.muted,
      colorBorder: b.line,
      colorBorderSecondary: b.line,
      borderRadius: b.radius,
      ...baseTokens,
    },
    components: {
      Layout: { headerBg: b.headerBg, headerColor: site === 'feed' ? b.ink : '#f3f6fb', bodyBg: b.bg },
      Card: { borderRadiusLG: b.radius, colorBgContainer: b.surface },
      Table: { headerBg: site === 'platform' ? '#162238' : b.bg, headerColor: b.muted, borderColor: b.line },
      Button: { controlHeight: 34, borderRadius: Math.min(b.radius, 8) },
      Tag: { borderRadiusSM: 20 },
      Statistic: { contentFontSize: 28 },
    },
  }
}

export default themeFor
