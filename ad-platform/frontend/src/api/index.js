// 统一走共享 axios 工厂：注入平台 token、401 提示集中处理。
// 共享源在 shared/frontend/apiClient.js，由 scripts/sync-frontend-shared.mjs 同步到 src/shared/。
import { createApiClient } from '../shared/apiClient'

const api = createApiClient({ tokenKey: 'platformToken' })

export default api
