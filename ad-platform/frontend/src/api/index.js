import axios from 'axios'

const api = axios.create({ baseURL: '/api' })

api.interceptors.request.use(config => {
  const token = localStorage.getItem('platformToken')
  if (token) config.headers['X-Token'] = token
  return config
})

export default api
