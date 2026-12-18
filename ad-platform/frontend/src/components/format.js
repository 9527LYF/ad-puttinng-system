// 平台前端展示格式化工具（纯函数，不改变任何接口数据）

export function fmtInt(v) {
  const n = Number(v)
  if (!Number.isFinite(n)) return v ?? '—'
  return n.toLocaleString('zh-CN')
}

export function fmtMoney(v, digits = 2) {
  const n = Number(v)
  if (!Number.isFinite(n)) return '¥—'
  return `¥${n.toLocaleString('zh-CN', { minimumFractionDigits: digits, maximumFractionDigits: digits })}`
}

export function fmtCtr(v) {
  const n = Number(v)
  return Number.isFinite(n) ? n.toFixed(2) : '0.00'
}

export function fmtTime(v) {
  if (!v) return '—'
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return String(v)
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

export function shortDate(s) {
  if (!s) return ''
  const str = String(s)
  return str.length >= 10 ? str.slice(5, 10) : str
}
