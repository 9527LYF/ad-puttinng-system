import React from 'react'
import { Typography, Empty } from 'antd'

const { Text } = Typography

/** 轻量 SVG 折线图，不引入新图表依赖。rows: [{date, impressions, clicks}] */
export default function TrendChart({ rows = [], metric = 'impressions', color = '#1677ff', height = 180 }) {
  const data = (rows || []).map(r => Number(r[metric]) || 0)
  if (data.length === 0) return <Empty description="暂无趋势数据" />
  const max = Math.max(1, ...data)
  const w = 600, h = height, pad = 24
  const step = data.length > 1 ? (w - pad * 2) / (data.length - 1) : 0
  const points = data.map((v, i) => {
    const x = pad + i * step
    const y = h - pad - (v / max) * (h - pad * 2)
    return `${x},${y}`
  }).join(' ')
  const areaPoints = `${pad},${h - pad} ${points} ${w - pad},${h - pad}`
  return (
    <div>
      <svg viewBox={`0 0 ${w} ${h}`} style={{ width: '100%', height }} role="img" aria-label={`${metric} 趋势图`}>
        <polyline points={areaPoints} fill={color} opacity="0.08" />
        <polyline points={points} fill="none" stroke={color} strokeWidth="2" />
        {data.map((v, i) => {
          const x = pad + i * step
          const y = h - pad - (v / max) * (h - pad * 2)
          return <circle key={i} cx={x} cy={y} r="3" fill={color} />
        })}
      </svg>
      <div className="chart-axis">
        <Text type="secondary" style={{ fontSize: 11 }}>{rows[0]?.date}</Text>
        <Text type="secondary" style={{ fontSize: 11 }}>{rows[rows.length - 1]?.date}</Text>
      </div>
    </div>
  )
}
