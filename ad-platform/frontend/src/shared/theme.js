// 四站统一主题 token 与品牌色。构建期由 scripts/sync-frontend-shared.mjs 复制到各站 src/shared/。
// 修改主题只需改这里，运行同步脚本后四个站点一起生效。
export const brand = {
  platform: { name: '广告平台', color: '#1677ff' },
  ecommerce: { name: '精选商城', color: '#fa8c16' },
  news: { name: '新闻头条', color: '#cf1322' },
  feed: { name: '微光信息流', color: '#722ed1' },
}

export const baseTokens = {
  borderRadius: 8,
  fontSize: 14,
  colorText: '#1f1f1f',
  colorBgLayout: '#f5f6f8',
}

export const themeFor = (site) => ({
  token: {
    colorPrimary: (brand[site] || brand.platform).color,
    ...baseTokens,
  },
  components: {
    Layout: { headerBg: '#001529', headerHeight: 56 },
    Card: { borderRadiusLG: 10 },
    Table: { headerBg: '#fafafa', headerColor: '#595959' },
    Button: { controlHeight: 34 },
  },
})

export default themeFor
