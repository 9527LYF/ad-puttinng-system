import React from 'react'
import { Tag } from 'antd'

/** 页头：kicker + 标题 + 描述 + 右侧操作区 */
export function PageHeader({ kicker, title, desc, actions }) {
  return (
    <header className="c-pagehead">
      <div className="c-pagehead-main">
        {kicker && <div className="c-kicker">{kicker}</div>}
        <h1 className="c-title">{title}</h1>
        {desc && <p className="c-desc">{desc}</p>}
      </div>
      {actions && <div className="c-pagehead-actions">{actions}</div>}
    </header>
  )
}

/** 控制台面板：标题/提示/右侧操作 + 内容区 */
export function Panel({ title, hint, extra, children, className = '', bodyClassName = '', flush = false }) {
  return (
    <section className={`c-panel ${className}`}>
      {(title || extra) && (
        <div className="c-panel-head">
          <div>
            {title && <h2 className="c-panel-title">{title}</h2>}
            {hint && <div className="c-panel-hint">{hint}</div>}
          </div>
          {extra && <div className="c-panel-extra">{extra}</div>}
        </div>
      )}
      <div className={`c-panel-body${flush ? ' is-flush' : ''} ${bodyClassName}`.trim()}>{children}</div>
    </section>
  )
}

/** KPI 指标卡 */
export function MetricCard({ label, en, value, prefix, suffix, foot, tone = 'cyan', loading = false }) {
  return (
    <div className={`c-metric tone-${tone}`}>
      <div className="c-metric-top">
        <span className="c-metric-label">{label}</span>
        {en && <span className="c-metric-en">{en}</span>}
      </div>
      <div className="c-metric-value">
        {loading ? <span className="c-skeleton" /> : (
          <>
            {prefix && <span className="c-metric-prefix">{prefix}</span>}
            {value ?? '—'}
            {suffix && <span className="c-metric-suffix">{suffix}</span>}
          </>
        )}
      </div>
      <div className="c-metric-foot">{foot || '\u00A0'}</div>
    </div>
  )
}

/** 提示横幅 */
export function Banner({ icon, children }) {
  return (
    <div className="c-banner" role="note">
      {icon}
      <div>{children}</div>
    </div>
  )
}

const STATUS_MAP = {
  APPROVED: ['green', '已通过'],
  PENDING: ['orange', '待审核'],
  REJECTED: ['red', '已拒绝'],
  PAUSED: ['blue', '已暂停'],
}

/** 广告状态标签（中文文案，展示数据值不变） */
export function AdStatus({ status }) {
  const [color, label] = STATUS_MAP[status] || ['default', status || '—']
  return <Tag color={color} className={`c-status c-status-${String(status || 'unknown').toLowerCase()}`}>{label}</Tag>
}

/** 计费方式标签 */
export function BillingTag({ type }) {
  if (!type) return <span className="c-dim">—</span>
  const color = type === 'CPC' ? 'blue' : type === 'CPM' ? 'purple' : 'default'
  return <Tag color={color} className={`c-mono c-billing c-billing-${String(type).toLowerCase()}`}>{type}</Tag>
}
