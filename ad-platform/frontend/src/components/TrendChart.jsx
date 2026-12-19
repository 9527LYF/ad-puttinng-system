import React, { useId, useMemo, useState } from 'react'
import { Empty } from 'antd'
import { fmtInt, shortDate } from './format'

function niceMax(v) {
  if (!Number.isFinite(v) || v <= 0) return 4
  const exp = Math.floor(Math.log10(v))
  const base = Math.pow(10, exp)
  const n = v / base
  const step = n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10
  return step * base
}

/** 轻量 SVG 面积折线图（零新依赖）：网格、刻度、悬浮十字线与提示 */
export default function TrendChart({ rows = [], metric = 'impressions', height = 232 }) {
  const gradId = useId().replace(/[^a-zA-Z0-9_-]/g, '')
  const [hover, setHover] = useState(null)

  const layout = useMemo(() => {
    const data = (rows || []).map(r => ({ date: r.date, v: Number(r[metric]) || 0 }))
    if (data.length === 0) return null
    const W = 720, H = height
    const padL = 48, padR = 18, padT = 14, padB = 30
    const innerW = W - padL - padR, innerH = H - padT - padB
    const peak = Math.max(...data.map(d => d.v))
    const max = niceMax(Math.max(1, peak))
    const step = data.length > 1 ? innerW / (data.length - 1) : 0
    const pts = data.map((d, i) => ({
      ...d,
      x: padL + (data.length > 1 ? i * step : innerW / 2),
      y: padT + innerH - (d.v / max) * innerH,
    }))
    const line = pts.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ')
    const baseY = (padT + innerH).toFixed(1)
    const area = `${line} L ${pts[pts.length - 1].x.toFixed(1)} ${baseY} L ${pts[0].x.toFixed(1)} ${baseY} Z`
    const ticks = [0, 0.25, 0.5, 0.75, 1].map(t => ({
      y: padT + innerH - t * innerH,
      label: fmtInt(Math.round(max * t)),
    }))
    const labelEvery = Math.max(1, Math.ceil(data.length / 7))
    const xLabels = pts.map((p, i) => ({
      x: p.x,
      text: shortDate(p.date),
      show: data.length <= 8 || i === 0 || i === data.length - 1 || i % labelEvery === 0,
    }))
    return { W, H, padT, padL, innerW, innerH, pts, line, area, ticks, xLabels, peak }
  }, [rows, metric, height])

  if (!layout) return <Empty description="暂无趋势数据" image={Empty.PRESENTED_IMAGE_SIMPLE} />

  const { W, H, padT, padL, innerW, innerH, pts, line, area, ticks, xLabels, peak } = layout
  const toneClass = metric === 'clicks' ? 'c-trend-amber' : 'c-trend-cyan'
  const metricLabel = metric === 'clicks' ? '点击' : '曝光'

  const pick = (e) => {
    const rect = e.currentTarget.getBoundingClientRect()
    if (!rect.width) return
    const x = ((e.clientX - rect.left) / rect.width) * W
    let best = 0, bestDist = Infinity
    pts.forEach((p, i) => {
      const d = Math.abs(p.x - x)
      if (d < bestDist) { bestDist = d; best = i }
    })
    setHover(best)
  }
  const h = hover != null ? pts[hover] : null

  return (
    <div className="c-chart">
      <div className={`c-trend-legend ${toneClass}`}>
        <span><i />{metricLabel}趋势</span>
        <span>区间峰值 {fmtInt(peak)}</span>
      </div>
      <div className={`c-trend-wrap ${toneClass}`}
        onMouseMove={pick} onMouseLeave={() => setHover(null)} onClick={pick}>
        <svg className="c-trend" viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`近 ${pts.length} 日${metricLabel}趋势`}>
          <defs>
            <linearGradient id={`grad-${gradId}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" className="c-trend-stop-a" />
              <stop offset="100%" className="c-trend-stop-b" />
            </linearGradient>
          </defs>
          {ticks.map((t, i) => (
            <g key={i}>
              <line className="c-trend-grid" x1={padL} x2={W - 18} y1={t.y} y2={t.y} />
              <text className="c-trend-axis-text" x={padL - 9} y={t.y + 3} textAnchor="end">{t.label}</text>
            </g>
          ))}
          <path d={area} fill={`url(#grad-${gradId})`} />
          <path d={line} className="c-trend-line" />
          {h && <line className="c-trend-guide" x1={h.x} x2={h.x} y1={padT} y2={padT + innerH} />}
          {pts.map((p, i) => (
            <circle key={i} cx={p.x} cy={p.y} r={hover === i ? 4.5 : 3}
              className={`c-trend-dot${hover === i ? ' is-hover' : ''}`} />
          ))}
          {xLabels.filter(x => x.show).map((x, i) => (
            <text key={i} className="c-trend-axis-text" x={x.x} y={H - 8} textAnchor="middle">{x.text}</text>
          ))}
        </svg>
        {h && (
          <div className="c-trend-tip" style={{ left: `clamp(90px, ${(h.x / W) * 100}%, calc(100% - 90px))` }}>
            {h.date}
            <b>{fmtInt(h.v)} {metricLabel}</b>
          </div>
        )}
      </div>
    </div>
  )
}
