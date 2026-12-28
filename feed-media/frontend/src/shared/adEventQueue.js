import axios from 'axios'

const STORAGE_KEY = 'ad_event_outbox_v1'
const MAX_AGE_MS = 25 * 60 * 1000
const RETRY_INTERVAL_MS = 5000

let memoryQueue = []
let sessionProvider = () => ({ token: '', uid: '' })
let started = false
const inFlight = new Map()

export const newRequestId = () => (window.crypto?.randomUUID
  ? window.crypto.randomUUID()
  : `req-${Date.now()}-${Math.random().toString(16).slice(2)}`)

function currentScope() {
  const first = window.location.pathname.split('/').filter(Boolean)[0]
  const pathPrefix = first === 'news' || first === 'feed' ? `/${first}` : ''
  return `${window.location.origin}${pathPrefix}`
}

function loadQueue() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return memoryQueue.slice()
    const parsed = JSON.parse(raw)
    if (Array.isArray(parsed)) memoryQueue = parsed
  } catch {
    // localStorage 不可用时退回当前页面内存队列
  }
  return memoryQueue.slice()
}

function persist(queue) {
  memoryQueue = queue
  try {
    if (queue.length) localStorage.setItem(STORAGE_KEY, JSON.stringify(queue))
    else localStorage.removeItem(STORAGE_KEY)
  } catch {
    // 忽略隐私模式/配额导致的持久化失败，当前页面仍保留内存重试
  }
}

function purgeExpired() {
  const now = Date.now()
  const current = loadQueue().filter(item =>
    item && item.requestId && item.type && item.serveId && item.adId
      && now - Number(item.createdAt || 0) < MAX_AGE_MS)
  persist(current)
  return current
}

function enqueue(event) {
  const queue = purgeExpired()
  if (!queue.some(item => item.requestId === event.requestId)) queue.push(event)
  persist(queue)
}

function removeEvent(requestId) {
  persist(loadQueue().filter(item => item.requestId !== requestId))
}

function markAttempt(requestId) {
  persist(loadQueue().map(item => {
    if (item.requestId !== requestId) return item
    const attempts = Number(item.attempts || 0) + 1
    const delay = Math.min(60000, 5000 * (2 ** Math.min(attempts - 1, 4)))
    return { ...item, attempts, lastAttemptAt: Date.now(), nextAttemptAt: Date.now() + delay }
  }))
}

function sendQueued(event, session) {
  if (inFlight.has(event.requestId)) return inFlight.get(event.requestId)
  const pending = axios.post(`api/events/${event.type}`, {
    adId: event.adId,
    serveId: event.serveId,
    slotId: event.slotId,
    requestId: event.requestId,
  }, {
    headers: session.token ? { 'X-Token': session.token } : undefined,
  }).then(res => {
    const result = res.data?.result
    if (result === 'OK' || result === 'DUPLICATE') {
      removeEvent(event.requestId)
      return { state: 'accepted', result }
    }
    if (result === 'FORWARD_FAILED') {
      markAttempt(event.requestId)
      return { state: 'retry', result }
    }
    removeEvent(event.requestId)
    return {
      state: 'rejected',
      result,
      error: res.data?.error || '该事件已失效，无法上报',
    }
  }).catch(err => {
    const status = err?.response?.status
    const retryable = !err?.response || status >= 500 || status === 408 || status === 429
    if (retryable) {
      markAttempt(event.requestId)
      return { state: 'retry', status }
    }
    removeEvent(event.requestId)
    return {
      state: 'rejected',
      status,
      error: err?.response?.data?.error || '该事件无法上报',
    }
  }).finally(() => inFlight.delete(event.requestId))
  inFlight.set(event.requestId, pending)
  return pending
}

/** 先把事件写入本地持久队列，再立即尝试发送；网络失败会由后台定时重试。 */
export function submitAdEvent(event, session) {
  if (!session?.token || !session?.uid) {
    return Promise.resolve({ state: 'rejected', error: '请先登录' })
  }
  if (event.ownerUid !== session.uid) {
    return Promise.resolve({ state: 'rejected', error: '登录账号已变化' })
  }
  const stored = {
    ...event,
    scope: currentScope(),
    createdAt: Date.now(),
    attempts: 0,
    lastAttemptAt: 0,
  }
  enqueue(stored)
  return sendQueued(stored, session)
}

export function flushAdEventQueue() {
  const session = sessionProvider()
  if (!session?.token || !session?.uid) return Promise.resolve([])
  const scope = currentScope()
  const now = Date.now()
  const matching = purgeExpired().filter(item =>
    item.scope === scope && item.ownerUid === session.uid && Number(item.nextAttemptAt || 0) <= now)
  return Promise.allSettled(matching.map(item => sendQueued(item, session)))
}

/** 页面登录态可用后调用；后续 token/uid 变化时再次调用即可更新会话提供器。 */
export function startAdEventQueue(provider) {
  sessionProvider = provider
  if (!started && typeof window !== 'undefined') {
    started = true
    window.addEventListener('online', () => { flushAdEventQueue() })
    window.setInterval(() => { flushAdEventQueue() }, RETRY_INTERVAL_MS)
  }
  return flushAdEventQueue()
}
