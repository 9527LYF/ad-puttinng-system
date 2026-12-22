import React, { useEffect, useState } from 'react'
import { Button, Input } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, BillingTag } from '../components/ui'
import { fmtCtr, fmtInt, fmtMoney, fmtTime } from '../components/format'
import Dashboard from './Dashboard'

export default function ProviderWorkbench() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [slotRows, setSlotRows] = useState([])
  const [slotsLoading, setSlotsLoading] = useState(true)
  const [slotsError, setSlotsError] = useState(null)

  const load = () => {
    setLoading(true); setError(null)
    api.get('/report/settlements', { params: { q, page, size: 10 } })
      .then(r => { setRows(r.data.content || []); setTotal(r.data.total || 0) })
      .catch(e => setError(e.response?.data?.error || '加载结算单失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, page])

  const loadSlots = () => {
    setSlotsLoading(true); setSlotsError(null)
    api.get('/report/slots')
      .then(r => setSlotRows(Array.isArray(r.data) ? r.data : []))
      .catch(e => setSlotsError(e.response?.data?.error || '加载广告位表现失败'))
      .finally(() => setSlotsLoading(false))
  }
  useEffect(() => { loadSlots() }, [])

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '广告 ID', dataIndex: 'adId', width: 82, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '媒体', dataIndex: 'mediaName', render: v => <span className="c-strong">{v}</span> },
    { title: '计费', dataIndex: 'billingType', width: 84, render: t => <BillingTag type={t} /> },
    { title: '曝光', dataIndex: 'impressions', width: 96, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: '点击', dataIndex: 'clicks', width: 82, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: '结算金额', dataIndex: 'amount', width: 126, render: v => <span className="c-mono c-amount">{fmtMoney(v)}</span> },
    {
      title: '时间', dataIndex: 'createdAt',
      render: t => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtTime(t)}</span>,
    },
  ]

  const slotColumns = [
    { title: '广告位 ID', dataIndex: 'slotId', width: 230, render: v => <span className="c-mono">{v}</span> },
    { title: '广告位名称', dataIndex: 'slotName', render: v => <span className="c-strong">{v}</span> },
    { title: '曝光', dataIndex: 'impressions', width: 110, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: '点击', dataIndex: 'clicks', width: 96, render: v => <span className="c-mono">{fmtInt(v)}</span> },
    { title: 'CTR', dataIndex: 'ctr', width: 100, render: v => <span className="c-mono c-accent">{fmtCtr(v)}%</span> },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="MONETIZATION" title="收益结算中心"
        desc="媒体站上报曝光与点击后，平台按 CPC / CPM 计费规则自动生成结算单。媒体主只看到所属媒体的记录，管理员看全部。"
        actions={<Button icon={<ReloadOutlined />} onClick={() => { load(); loadSlots() }} loading={loading || slotsLoading}>刷新数据</Button>} />

      <Dashboard />

      <Panel title="结算单明细" hint={`共 ${total} 条记录`} flush
        extra={
          <Input.Search allowClear placeholder="搜索媒体 / 计费方式" value={q}
            onChange={e => { setQ(e.target.value); setPage(0) }}
            onSearch={() => { setPage(0); load() }} style={{ width: 230 }} />
        }>
        {error ? <div style={{ padding: 14 }}><ErrorState message={error} onRetry={load} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
              scroll={{ x: 860 }}
              emptyText="暂无结算单"
              pagination={{ current: page + 1, pageSize: 10, total, showSizeChanger: false, onChange: p => setPage(p - 1) }} />
          </div>
        )}
      </Panel>

      <Panel title="广告位表现" hint="按平台登记的广告位汇总曝光、点击与 CTR；媒体主仅本媒体，管理员看全部。" flush>
        {slotsError ? <div style={{ padding: 14 }}><ErrorState message={slotsError} onRetry={loadSlots} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={slotsLoading} rowKey="slotId" dataSource={slotRows} columns={slotColumns}
              scroll={{ x: 700 }}
              emptyText="暂无广告位曝光/点击数据"
              pagination={{ pageSize: 10, showSizeChanger: false }} />
          </div>
        )}
      </Panel>
    </div>
  )
}
