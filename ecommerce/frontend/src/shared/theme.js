// 四站统一主题 token。每个站点有专属美学方向，antd token 与 styles.css 的 CSS 变量一一对应。
// 由 scripts/sync-frontend-shared.mjs 复制到各站 src/shared/。
import { theme as antdTheme } from 'antd'

export const brand = {
  // 深色运营控制台：深墨蓝 + 霓虹青 + 琥珀
  platform: {
    name: '广告平台', color: '#35d6c4', accent: '#f5a524',
    bg: '#070c16', surface: '#0e1829', ink: '#e6edf7', muted: '#8ea0bb', line: '#1d2c44',
    radius: 12, headerBg: '#070c16',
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

// 广告平台：深色运营控制台，启用 antd darkAlgorithm 并覆盖全部弹层容器色，
// 保证 Select/AutoComplete/Modal/Drawer/Tooltip 等浮层为深色高对比，而不是默认白底。
const platformTheme = (b) => ({
  algorithm: antdTheme.darkAlgorithm,
  token: {
    colorPrimary: b.color,
    colorPrimaryHover: '#5eead4',
    colorPrimaryActive: '#22b8a8',
    colorInfo: b.color,
    colorSuccess: '#34d399',
    colorWarning: b.accent,
    colorError: '#f87171',
    colorBgBase: '#070c16',
    colorBgLayout: b.bg,
    colorBgContainer: b.surface,
    colorBgElevated: '#111d31',
    colorBgSpotlight: '#1b2a44',
    colorFillAlter: '#0f1a2d',
    colorFillSecondary: 'rgba(143, 161, 189, .10)',
    colorFillTertiary: 'rgba(143, 161, 189, .08)',
    colorText: b.ink,
    colorTextSecondary: b.muted,
    colorTextTertiary: '#7286a6',
    colorTextQuaternary: '#566a89',
    colorTextLightSolid: '#04141c',
    colorBorder: '#20314c',
    colorBorderSecondary: '#182740',
    colorSplit: '#1a2940',
    colorLink: b.color,
    borderRadius: 10,
    borderRadiusLG: 14,
    borderRadiusSM: 6,
    controlHeight: 36,
    fontSize: 14,
    boxShadow: '0 12px 32px rgba(0, 0, 0, .45)',
    boxShadowSecondary: '0 16px 40px rgba(0, 0, 0, .55)',
  },
  components: {
    Layout: { bodyBg: b.bg, headerBg: b.headerBg, headerColor: b.ink },
    Card: { borderRadiusLG: 14, colorBgContainer: b.surface },
    Table: {
      headerBg: '#0c1729', headerColor: b.muted, borderColor: '#1b2a42',
      rowHoverBg: '#13223a', headerSplitColor: 'transparent',
      cellPaddingBlock: 13, cellPaddingInline: 14,
    },
    Button: { controlHeight: 36, borderRadius: 8, primaryShadow: '0 6px 18px rgba(53, 214, 196, .18)' },
    Input: { activeShadow: '0 0 0 2px rgba(53, 214, 196, .16)' },
    InputNumber: { activeShadow: '0 0 0 2px rgba(53, 214, 196, .16)' },
    Select: { optionSelectedBg: 'rgba(53, 214, 196, .14)', optionActiveBg: 'rgba(143, 161, 189, .08)' },
    Segmented: {
      trackBg: '#0b1526', itemSelectedBg: 'rgba(53, 214, 196, .16)',
      itemColor: b.muted, itemSelectedColor: b.color,
    },
    Modal: { contentBg: '#101b2e', headerBg: '#101b2e' },
    Drawer: { colorBgElevated: '#0d1728' },
    Tag: { borderRadiusSM: 6 },
    Pagination: { itemActiveBg: 'rgba(53, 214, 196, .14)' },
    Alert: { colorInfoBg: 'rgba(53, 214, 196, .10)', colorInfoBorder: 'rgba(53, 214, 196, .28)' },
    Empty: { colorTextDescription: '#7d90ae' },
    Collapse: { headerBg: 'transparent', contentBg: 'transparent' },
    Dropdown: { colorBgElevated: '#111d31' },
  },
})

export const themeFor = (site) => {
  const b = brand[site] || brand.platform
  if (site === 'platform') return platformTheme(b)
  return lightThemeFor(site, b)
}

export default themeFor
