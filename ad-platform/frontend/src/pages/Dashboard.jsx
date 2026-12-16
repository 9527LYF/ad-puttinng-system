import React, { useEffect, useState } from 'react'
import { Card, Col, Row, Statistic, Segmented, Spin } from 'antd'
import api from '../api'
import TrendChart from '../components/TrendChart'
import { ErrorState } from '../shared/components'

/** 概览卡片 + 趋势图，投放商与媒体主共用 */
export default function Dashboard() {
  const [summary, setSummary] = useState(null)
  const [series, setSeries] = useState([])
  const [metric, setMetric] = useState('impressions')
  const [error, setError] = useState(null)

  const load = () => {
    setError(null)
    api.get('/report/summary').then(r => setSummary(r.data)).catch(e => setError(e.response?.data?.error || '加载汇总失败'))
    api.get('/report/timeseries', { params: { days: 7 } }).then(r => setSeries(r.data || [])).catch(() => setSeries([]))
  }
  useEffect(() => { load() }, [])

  if (error) return <ErrorState message={error} onRetry={load} />
  if (!summary) return <Spin />

  return <>
    <Row gutter={[16, 16]}>
      <Col xs={24} sm={12} lg={6}><Card className="dash-card"><Statistic title="Impressions / 曝光" value={summary.impressions} /></Card></Col>
      <Col xs={24} sm={12} lg={6}><Card className="dash-card"><Statistic title="Clicks / 点击" value={summary.clicks} /></Card></Col>
      <Col xs={24} sm={12} lg={6}><Card className="dash-card"><Statistic title="CTR" value={summary.ctr} precision={2} suffix="%" /></Card></Col>
      <Col xs={24} sm={12} lg={6}><Card className="dash-card"><Statistic title="Spend / 花费" value={summary.spend} precision={2} prefix="¥" /></Card></Col>
    </Row>
    <Card style={{ marginTop: 16 }} title="近 7 日趋势" extra={
      <Segmented value={metric} onChange={setMetric}
        options={[{ label: '曝光', value: 'impressions' }, { label: '点击', value: 'clicks' }]} />
    }>
      <TrendChart rows={series} metric={metric} color={metric === 'clicks' ? '#52c41a' : '#1677ff'} />
    </Card>
  </>
}
