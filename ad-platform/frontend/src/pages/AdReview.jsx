import React, { useEffect, useState } from 'react'
import { Card, Table, Button, Space, Tag, Modal, Input, Image, Typography, message } from 'antd'
import api from '../api'
import { StatusTag, PageTable, ErrorState } from '../shared/components'

const { Text, Paragraph } = Typography

export default function AdReview() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [rejectId, setRejectId] = useState(null)
  const [reason, setReason] = useState('')
  const [preview, setPreview] = useState(null)

  const load = () => {
    setLoading(true); setError(null)
    api.get('/admin/ads/all').then(r => setRows(r.data || []))
      .catch(e => setError(e.response?.data?.error || '加载广告失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [])

  const review = async (id, approve, rejectReason) => {
    try {
      await api.post(`/admin/ads/${id}/review`, { approve, reason: rejectReason })
      message.success(approve ? '已通过审核' : '已拒绝'); load()
    } catch (e) { message.error(e.response?.data?.error || '操作失败') }
  }
  const submitReject = () => {
    const r = reason.trim() || '未说明'
    review(rejectId, false, r); setRejectId(null); setReason('')
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '广告标题', dataIndex: 'title' },
    { title: '素材', dataIndex: 'creativeUrl', width: 90, render: (url, r) => url
        ? <Button size="small" type="link" onClick={() => setPreview(r)}>预览</Button> : <Text type="secondary">无</Text> },
    { title: '定向标签', dataIndex: 'targetTags' },
    { title: '计费', dataIndex: 'billingType', width: 80 },
    { title: '预算', dataIndex: 'budget', width: 90 },
    { title: '状态', dataIndex: 'status', width: 100, render: s => <StatusTag status={s} /> },
    { title: '拒绝原因', dataIndex: 'rejectReason' },
    { title: '操作', width: 140, render: (_, r) => r.status === 'PENDING' ? (
      <Space>
        <Button type="primary" size="small" onClick={() => review(r.id, true)}>通过</Button>
        <Button danger size="small" onClick={() => setRejectId(r.id)}>拒绝</Button>
      </Space>
    ) : null },
  ]

  return <Card title="广告审核" extra={<Button onClick={load}>刷新</Button>}>
    {error ? <ErrorState message={error} onRetry={load} /> : (
      <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
        emptyText="暂无待审广告" pagination={{ pageSize: 10, showSizeChanger: false }} />
    )}
    <Modal title="拒绝广告" open={rejectId !== null} onCancel={() => setRejectId(null)} onOk={submitReject} okText="确认拒绝" okButtonProps={{ danger: true }}>
      <Paragraph type="secondary">请填写拒绝原因，广告主会看到此原因。</Paragraph>
      <Input.TextArea rows={3} value={reason} onChange={e => setReason(e.target.value)} placeholder="例如：素材不符合规范" />
    </Modal>
    <Modal title={preview?.title} open={!!preview} onCancel={() => setPreview(null)} footer={null} width={720}>
      {preview?.creativeUrl?.startsWith('data:image') || /^https?:/.test(preview?.creativeUrl || '')
        ? <Image src={preview.creativeUrl} alt={preview.title} style={{ maxWidth: '100%' }} />
        : <Paragraph>该素材不是可直接预览的图片：{preview?.creativeUrl}</Paragraph>}
      <Paragraph type="secondary" style={{ marginTop: 12 }}>定向标签：{preview?.targetTags} · 状态：{preview?.status}</Paragraph>
    </Modal>
  </Card>
}
