import React, { useEffect, useState } from 'react'
import { Card, Input, Typography } from 'antd'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import Dashboard from './Dashboard'

const { Paragraph } = Typography

export default function ProviderWorkbench() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)

  const load = () => {
    setLoading(true); setError(null)
    api.get('/report/settlements', { params: { q, page, size: 10 } })
      .then(r => { setRows(r.data.content || []); setTotal(r.data.total || 0) })
      .catch(e => setError(e.response?.data?.error || '加载结算单失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, page])

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '广告ID', dataIndex: 'adId', width: 90 },
    { title: '媒体', dataIndex: 'mediaName' },
    { title: '计费', dataIndex: 'billingType', width: 80 },
    { title: '曝光', dataIndex: 'impressions', width: 80 },
    { title: '点击', dataIndex: 'clicks', width: 80 },
    { title: '结算金额', dataIndex: 'amount', render: v => `¥${v}` },
    { title: '时间', dataIndex: 'createdAt' },
  ]

  return <>
    <Dashboard />
    <Card title="收益结算单" style={{ marginTop: 16 }} extra={
      <Input.Search allowClear placeholder="搜索媒体/计费方式" value={q}
        onChange={e => { setQ(e.target.value); setPage(0) }}
        onSearch={() => { setPage(0); load() }} style={{ width: 220 }} />
    }>
      {error ? <ErrorState message={error} onRetry={load} /> : (
        <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns} emptyText="暂无结算单"
          pagination={{ current: page + 1, pageSize: 10, total, showSizeChanger: false, onChange: p => setPage(p - 1) }} />
      )}
      <Paragraph type="secondary" style={{ marginTop: 12 }}>媒体站上报曝光与点击后，平台按 CPC / CPM 生成结算单。</Paragraph>
    </Card>
  </>
}
