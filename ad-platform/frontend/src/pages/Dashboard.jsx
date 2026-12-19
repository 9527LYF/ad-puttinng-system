import React, { useEffect, useState } from 'react'
import { Segmented } from 'antd'
import api from '../api'
import TrendChart from '../components/TrendChart'
import { Panel, MetricCard } from '../components/ui'
import { ErrorState } from '../shared/components'
import { fmtInt, fmtMoney, fmtCtr } from '../components/format'

/** 概览指标 + 7 日趋势，投放商与媒体主页面共用 */
export default function Dashboard() {
  const [summary, setSummary] = useState(null)
  const [series, setSeries] = useState([])
  const [metric, setMetric] = useState('impressions')
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)

  const load = () => {
    setError(null)
    setLoading(true)
    Promise.allSettled([
      api.get('/report/summary'),
      api.get('/report/timeseries', { params: { days: 7 } }),
    ]).then(([s, t]) => {
      if (s.status === 'fulfilled') setSummary(s.value.data)
      else setError(s.reason?.response?.data?.error || '加载汇总失败')
      setSeries(t.status === 'fulfilled' ? (t.value.data || []) : [])
    }).finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [])

  if (error) return <ErrorState message={error} onRetry={load} />

  const summaryLoading = loading || !summary

  return (
    <div className="c-stack">
      <div className="c-metrics">
        <MetricCard label="曝光次数" en="IMPRESSIONS" tone="cyan" loading={summaryLoading}
          value={fmtInt(summary?.impressions)} foot="累计广告曝光次数" />
        <MetricCard label="点击次数" en="CLICKS" tone="violet" loading={summaryLoading}
          value={fmtInt(summary?.clicks)} foot="累计有效点击次数" />
        <MetricCard label="点击率 CTR" en="CTR" tone="green" loading={summaryLoading}
          value={fmtCtr(summary?.ctr)} suffix="%" foot="点击量 / 曝光量" />
        <MetricCard label="累计消耗" en="SPEND" tone="amber" loading={summaryLoading}
          value={fmtMoney(summary?.spend)} foot="累计结算金额" />
      </div>

      <Panel title="近 7 日趋势"
        hint={summaryLoading ? '加载中…' : `在投广告 ${summary?.activeAds ?? 0} 个 · 结算单 ${summary?.settlements ?? 0} 条`}
        extra={
          <Segmented value={metric} onChange={setMetric}
            options={[{ label: '曝光', value: 'impressions' }, { label: '点击', value: 'clicks' }]} />
        }>
        <TrendChart rows={series} metric={metric} height={260} />
      </Panel>
    </div>
  )
}
