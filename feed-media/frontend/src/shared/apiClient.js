// 统一 axios 工厂：相对路径 api/... 打本站后端；按需注入 X-Token；401 统一提示。
// 各站用法：const api = createApiClient({ tokenKey: 'platformToken' })（媒体/电商站不传 tokenKey）。
import axios from 'axios'
import { message } from 'antd'

export function createApiClient({ tokenKey, onUnauthorized } = {}) {
  const api = axios.create({ baseURL: 'api' })

  api.interceptors.request.use(config => {
    const token = tokenKey && localStorage.getItem(tokenKey)
    if (token) config.headers['X-Token'] = token
    return config
  })

  api.interceptors.response.use(
    res => res,
    err => {
      const url = String(err?.config?.url || '')
      if (err?.response?.status === 401 && !url.includes('/auth/login')) {
        onUnauthorized?.()
        message.warning('登录状态已失效，请重新登录')
      }
      return Promise.reject(err)
    }
  )

  return api
}

export default createApiClient
