// 四站统一主题 token。每个站点有专属美学方向，antd token 与 styles.css 的 CSS 变量一一对应。
// 由 scripts/sync-frontend-shared.mjs 复制到各站 src/shared/。

export const brand = {
  // 墨线 Focus：黑 / 白 / 灰细线 + 荧光绿点缀
  platform: {
    name: '广告平台', color: '#111110', accent: '#c6f24e',
    bg: '#fafaf8', surface: '#ffffff', ink: '#111110', muted: '#6c6c66', line: '#e5e5df',
    radius: 8, headerBg: '#0e0e0d',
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

// 内容站（电商 / 新闻 / 信息流）：浅色主题，保持既有行为不变
const lightThemeFor = (site, b) => ({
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
    Table: { headerBg: b.bg, headerColor: b.muted, borderColor: b.line },
    Button: { controlHeight: 34, borderRadius: Math.min(b.radius, 8) },
    Tag: { borderRadiusSM: 20 },
    Statistic: { contentFontSize: 28 },
  },
})

// 广告平台：墨线 Focus —— 浅色底、细线边框、黑白工具感 + 少量荧光绿点缀。
// 使用默认浅色算法并显式给齐弹层/表格/表单 token；其余三站仍走 lightThemeFor，互不影响。
const platformTheme = (b) => ({
  token: {
    colorPrimary: b.color,
    colorPrimaryHover: '#2a2a27',
    colorPrimaryActive: '#000000',
    colorInfo: '#475569',
    colorSuccess: '#157347',
    colorWarning: '#9a6b00',
    colorError: '#b42318',
    colorLink: '#111110',
    colorLinkHover: '#33332f',
    colorBgBase: '#fafaf8',
    colorBgLayout: b.bg,
    colorBgContainer: b.surface,
    colorBgElevated: '#ffffff',
    colorBgSpotlight: '#111110',
    colorFillAlter: '#f5f5f1',
    colorFillSecondary: 'rgba(17, 17, 16, .045)',
    colorFillTertiary: 'rgba(17, 17, 16, .03)',
    colorFillQuaternary: 'rgba(17, 17, 16, .02)',
    colorText: b.ink,
    colorTextSecondary: b.muted,
    colorTextTertiary: '#8a8a83',
    colorTextQuaternary: '#a9a9a1',
    colorTextLightSolid: '#ffffff',
    colorBorder: '#dadad3',
    colorBorderSecondary: '#e9e9e3',
    colorSplit: '#ecece6',
    borderRadius: 6,
    borderRadiusLG: 10,
    borderRadiusSM: 4,
    controlHeight: 34,
    fontSize: 13,
    boxShadow: '0 16px 40px rgba(17, 17, 16, .16)',
    boxShadowSecondary: '0 20px 48px rgba(17, 17, 16, .18)',
  },
  components: {
    Layout: { bodyBg: b.bg, headerBg: b.headerBg, headerColor: '#ffffff' },
    Card: { borderRadiusLG: 10, colorBgContainer: b.surface },
    Table: {
      headerBg: '#fafaf8', headerColor: b.muted, borderColor: '#e5e5df',
      rowHoverBg: '#f8f8f5', headerSplitColor: 'transparent',
      cellPaddingBlock: 11, cellPaddingInline: 12,
    },
    Button: { controlHeight: 34, borderRadius: 6, primaryShadow: 'none', defaultShadow: 'none' },
    Input: { activeShadow: '0 0 0 2px rgba(17, 17, 16, .08)', hoverBorderColor: '#a9a9a1', activeBorderColor: '#111110' },
    InputNumber: { activeShadow: '0 0 0 2px rgba(17, 17, 16, .08)', hoverBorderColor: '#a9a9a1', activeBorderColor: '#111110' },
    Select: { optionSelectedBg: '#f1f1ec', optionActiveBg: '#fafaf8', optionSelectedColor: '#111110' },
    Segmented: {
      trackBg: 'transparent', itemSelectedBg: 'transparent',
      itemColor: '#8a8a83', itemSelectedColor: '#111110', trackPadding: 0,
    },
    Modal: { contentBg: '#ffffff', headerBg: '#ffffff' },
    Drawer: { colorBgElevated: '#ffffff' },
    Tag: { borderRadiusSM: 4 },
    Pagination: { itemActiveBg: '#f1f1ec' },
    Alert: { colorInfoBg: '#f7faee', colorInfoBorder: '#dde7c1' },
    Empty: { colorTextDescription: '#8a8a83' },
    Collapse: { headerBg: 'transparent', contentBg: 'transparent' },
    Dropdown: { colorBgElevated: '#ffffff' },
  },
})

export const themeFor = (site) => {
  const b = brand[site] || brand.platform
  if (site === 'platform') return platformTheme(b)
  return lightThemeFor(site, b)
}

export default themeFor
