// 共享前端包统一出口（各站也可直接 import 具体文件）
export { default as themeFor, brand, baseTokens } from './theme'
export { default as createApiClient } from './apiClient'
export { default as IdentityLogin, getToken, LoginPrompt, platformApiBase } from './IdentityLogin'
export { StatusTag, LoadingState, ErrorState, PageState, PageTable, ErrorBoundary } from './components'
