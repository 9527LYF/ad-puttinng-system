// 四站统一主题 token。每个站点有专属美学方向，antd token 与 styles.css 的 CSS 变量一一对应。
// 由 scripts/sync-frontend-shared.mjs 复制到各站 src/shared/。

export const brand = {
  // 墨线 Focus：黑 / 白 / 灰细线 + 荧光绿点缀
  platform: {
    name: '广告平台', color: '#111110', accent: '#c6f24e',
    bg: '#fafaf8', surface: '#ffffff', ink: '#111110', muted: '#6c6c66', line: '#e5e5df',
    radius: 8, headerBg: '#0e0e0d',
  },
  // 清新现代生活方式商城：薄荷冷白底 + 翡翠绿 + 暖橙点缀 + 大圆角
  ecommerce: {
    name: '精选商城', color: '#0f8a5f', accent: '#ff7a3d',
    bg: '#f2f7f4', surface: '#ffffff', ink: '#10251e', muted: '#63796f', line: '#dfeae4',
    radius: 14, headerBg: '#ffffff',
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

// 电商：清新现代生活方式商城 —— 翡翠绿/暖橙、白底轻盈顶栏、大圆角与柔和阴影。
const ecommerceTheme = (b) => ({
  token: {
    colorPrimary: b.color,
    colorPrimaryHover: '#0c7551',
    colorPrimaryActive: '#0a6345',
    colorInfo: '#0f8a5f',
    colorLink: b.color,
    colorLinkHover: '#0c7551',
    colorSuccess: '#15803d',
    colorWarning: '#d97706',
    colorError: '#dc2626',
    colorBgBase: '#ffffff',
    colorBgLayout: b.bg,
    colorBgContainer: b.surface,
    colorText: b.ink,
    colorTextSecondary: b.muted,
    colorTextTertiary: '#8ba096',
    colorBorder: '#d7e5de',
    colorBorderSecondary: b.line,
    borderRadius: 12,
    borderRadiusLG: 18,
    borderRadiusSM: 8,
    controlHeight: 36,
    fontSize: 14,
    boxShadow: '0 18px 44px -18px rgba(13, 74, 53, .28)',
    boxShadowSecondary: '0 24px 48px -20px rgba(13, 74, 53, .32)',
  },
  components: {
    Layout: { bodyBg: b.bg, headerBg: b.headerBg, headerColor: b.ink },
    Card: { borderRadiusLG: 18, colorBgContainer: b.surface },
    Table: {
      headerBg: '#f2f8f5', headerColor: b.muted, borderColor: b.line,
      rowHoverBg: '#f6fbf8', headerSplitColor: 'transparent',
    },
    Button: {
      controlHeight: 36, borderRadius: 10,
      primaryShadow: '0 10px 20px -12px rgba(15, 138, 95, .65)', defaultShadow: 'none',
    },
    Input: {
      borderRadius: 10, activeShadow: '0 0 0 2px rgba(15, 138, 95, .12)',
      hoverBorderColor: '#9fcbb9', activeBorderColor: b.color,
    },
    InputNumber: {
      borderRadius: 10, activeShadow: '0 0 0 2px rgba(15, 138, 95, .12)',
      hoverBorderColor: '#9fcbb9', activeBorderColor: b.color,
    },
    Select: { borderRadius: 10, optionSelectedBg: '#e9f5ef', optionSelectedColor: b.color },
    Segmented: {
      trackBg: '#eaf3ee', itemSelectedBg: '#ffffff',
      itemSelectedColor: b.color, itemColor: b.muted, trackPadding: 3,
    },
    Modal: { contentBg: '#ffffff', headerBg: '#ffffff', borderRadiusLG: 20 },
    Tag: { borderRadiusSM: 999 },
    Pagination: { itemActiveBg: '#e9f5ef' },
    Empty: { colorTextDescription: '#82988e' },
    Dropdown: { colorBgElevated: '#ffffff' },
  },
})

// 新闻：报纸编辑风 —— 纸白、深灰、经典红、衬线标题与硬边控件。
const newsTheme = (b) => ({
  token: {
    colorPrimary: b.color,
    colorPrimaryHover: '#811717',
    colorPrimaryActive: '#681212',
    colorInfo: b.color,
    colorLink: b.color,
    colorLinkHover: '#811717',
    colorSuccess: '#3f6212',
    colorWarning: '#a16207',
    colorError: '#9b1c1c',
    colorBgBase: '#fffefa',
    colorBgLayout: b.bg,
    colorBgContainer: b.surface,
    colorText: b.ink,
    colorTextSecondary: b.muted,
    colorTextTertiary: '#7a756b',
    colorBorder: '#c9c4b8',
    colorBorderSecondary: b.line,
    fontFamily: "Georgia, 'Times New Roman', 'Songti SC', 'SimSun', serif",
    borderRadius: 2,
    borderRadiusLG: 2,
    borderRadiusSM: 0,
    controlHeight: 36,
    fontSize: 14,
    boxShadow: 'none',
    boxShadowSecondary: '8px 8px 0 rgba(26, 26, 26, .06)',
  },
  components: {
    Layout: { bodyBg: b.bg, headerBg: b.headerBg, headerColor: '#fbfaf6' },
    Card: { borderRadiusLG: 2, colorBgContainer: b.surface },
    Button: { controlHeight: 34, borderRadius: 2, primaryShadow: 'none', defaultShadow: 'none' },
    Input: { borderRadius: 0, activeShadow: 'none', hoverBorderColor: '#8a8375', activeBorderColor: b.color },
    InputNumber: { borderRadius: 0, activeShadow: 'none', hoverBorderColor: '#8a8375', activeBorderColor: b.color },
    Select: { borderRadius: 0, optionSelectedBg: '#f0ece2', optionSelectedColor: b.color },
    Segmented: {
      trackBg: '#efece3', itemSelectedBg: '#fffefa',
      itemSelectedColor: b.color, itemColor: b.muted, trackPadding: 2,
    },
    Modal: { contentBg: '#fffefa', headerBg: '#fffefa', borderRadiusLG: 0 },
    Tag: { borderRadiusSM: 0 },
    Pagination: { itemActiveBg: '#f0ece2' },
    Empty: { colorTextDescription: '#817b70' },
    Dropdown: { colorBgElevated: '#fffefa' },
  },
})

// 信息流：柔和社交风 —— 浅灰蓝底、圆润卡片、靛紫到粉色的渐变点缀。
const feedTheme = (b) => ({
  token: {
    colorPrimary: b.color,
    colorPrimaryHover: '#5a4bea',
    colorPrimaryActive: '#493cd0',
    colorInfo: b.color,
    colorLink: b.color,
    colorLinkHover: '#a35df2',
    colorSuccess: '#16a34a',
    colorWarning: '#d97706',
    colorError: '#e11d74',
    colorBgBase: '#ffffff',
    colorBgLayout: b.bg,
    colorBgContainer: b.surface,
    colorText: b.ink,
    colorTextSecondary: b.muted,
    colorTextTertiary: '#96a0b5',
    colorBorder: '#e3e8f2',
    colorBorderSecondary: b.line,
    borderRadius: 16,
    borderRadiusLG: 20,
    borderRadiusSM: 999,
    controlHeight: 36,
    fontSize: 14,
    boxShadow: '0 16px 40px -24px rgba(78, 63, 180, .35)',
    boxShadowSecondary: '0 24px 60px -28px rgba(78, 63, 180, .42)',
  },
  components: {
    Layout: { bodyBg: b.bg, headerBg: b.headerBg, headerColor: b.ink },
    Card: { borderRadiusLG: 20, colorBgContainer: b.surface },
    Button: {
      controlHeight: 36, borderRadius: 999,
      primaryShadow: '0 12px 22px -12px rgba(109, 94, 252, .65)', defaultShadow: 'none',
    },
    Input: {
      borderRadius: 999, activeShadow: '0 0 0 3px rgba(109, 94, 252, .12)',
      hoverBorderColor: '#cfc9ff', activeBorderColor: b.color,
    },
    InputNumber: {
      borderRadius: 999, activeShadow: '0 0 0 3px rgba(109, 94, 252, .12)',
      hoverBorderColor: '#cfc9ff', activeBorderColor: b.color,
    },
    Select: { borderRadius: 999, optionSelectedBg: '#f0edff', optionSelectedColor: b.color },
    Segmented: {
      trackBg: '#e9ecf6', itemSelectedBg: '#ffffff',
      itemSelectedColor: b.color, itemColor: b.muted, trackPadding: 3,
    },
    Modal: { contentBg: '#ffffff', headerBg: '#ffffff', borderRadiusLG: 22 },
    Tag: { borderRadiusSM: 999 },
    Pagination: { itemActiveBg: '#eeebff' },
    Empty: { colorTextDescription: '#8b96ad' },
    Dropdown: { colorBgElevated: '#ffffff' },
  },
})

export const themeFor = (site) => {
  const b = brand[site] || brand.platform
  if (site === 'platform') return platformTheme(b)
  if (site === 'ecommerce') return ecommerceTheme(b)
  if (site === 'news') return newsTheme(b)
  if (site === 'feed') return feedTheme(b)
  return lightThemeFor(site, b)
}

export default themeFor
