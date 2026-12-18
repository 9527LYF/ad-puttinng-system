import React, { useEffect, useState } from 'react'
import { Button } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, AdStatus, BillingTag } from '../components/ui'
import { fmtInt, fmtMoney, fmtCtr } from '../components/format'
import Dashboard from './Dashboard'

export default function AdvertiserWorkbench() {
  const [ads, setAds] = useState([])
  const [adsLoading, setAdsLoading] = useState(true)
  const [adsError, setAdsError] = useState(null)
  const [report, setReport] = useState([])
  const [reportLoading, setReportLoading] = useState(true)
  const [reportError, setReportError] = useState(null)

  const loadAds = () => {
    setAdsLoading(true); setAdsError(null)
    api.get('/advertiser/ads').then(r => setAds(r.data || []))
      .catch(e => setAdsError(e.response?.data?.error || '加载广告计划失败'))
      .finally(() => setAdsLoading(false))
  }
  const loadReport = () => {
    setReportLoading(true); setReportError(null)
    api.get('/report/ads').then(r => setReport(r.data || []))
      .catch(e => setReportError(e.response?.data?.error || '加载投放数据失败'))
      .finally(() => setReportLoading(false))
  }
  const loadAll = () => { loadAds(); loadReport() }
  useEffect(() => { loadAll() }, [])

  const adColumns = [
    { title: 'ID', dataIndex: 'id', width: 70, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '标题', dataIndex: 'title', render: t => <span className="c-strong">{t}</span> },
    { title: '计费', dataIndex: 'billingType', width: 84, render: t => <BillingTag type={t} /> },
    { title: '预算', dataIndex: 'budget', width: 116, render: v => <span className="c-mono">{fmtMoney(v)}</span> },
    {
      title: '定向标签', dataIndex: 'targetTags',
      render: tags => (tags || '').split(',').map(t => t.trim()).filter(Boolean).slice(0, 6)
        .map(t => <span key={t} className="c-tag-chip">{t}</span>),
    },
    { title: '状态', dataIndex: 'status', width: 96, render: s => <AdStatus status={s} /> },
    {
      title: '拒绝原因', dataIndex: 'rejectReason',
      render: v => v ? <span className="c-muted">{v}</span> : <span className="c-dim">—</span>,
    },
  ]

  const reportColumns = [
    { title: '广告 ID', dataIndex: 'adId', width: 78, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '标题', dataIndex: 'title', render: t => <span className="c-strong">{t}</span> },
    { title: '曝光', dataIndex: 'impressions', width: 100, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: '点击', dataIndex: 'clicks', width: 90, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: 'CTR', dataIndex: 'ctr', width: 96, render: v => <span className="c-mono c-accent">{fmtCtr(v)}%</span> },
    { title: '剩余预算', dataIndex: 'budget', width: 120, render: v => <span className="c-mono">{fmtMoney(v)}</span> },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="CAMPAIGN" title="投放工作台"
        desc="查看广告计划状态、定向策略与投放数据表现。"
        actions={<Button icon={<ReloadOutlined />} onClick={loadAll} loading={adsLoading || reportLoading}>刷新数据</Button>} />

      <Dashboard />

      <Panel title="广告计划" hint={`共 ${ads.length} 个计划 · 广告在电商站「我的广告」创建并提交审核`} flush>
        {adsError ? <div style={{ padding: 14 }}><ErrorState message={adsError} onRetry={loadAds} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={adsLoading} rowKey="id" dataSource={ads} columns={adColumns}
              scroll={{ x: 880 }}
              emptyText="尚无广告，请在电商站创建" pagination={{ pageSize: 10, showSizeChanger: false }} />
          </div>
        )}
      </Panel>

      <Panel title="投放数据" hint="按广告维度统计曝光、点击、CTR 与剩余预算" flush>
        {reportError ? <div style={{ padding: 14 }}><ErrorState message={reportError} onRetry={loadReport} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={reportLoading} rowKey="adId" dataSource={report} columns={reportColumns}
              scroll={{ x: 700 }}
              pagination={{ pageSize: 10, showSizeChanger: false }} />
          </div>
        )}
      </Panel>
    </div>
  )
}
