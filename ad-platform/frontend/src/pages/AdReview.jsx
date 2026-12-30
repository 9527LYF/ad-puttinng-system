import React, { useEffect, useMemo, useState } from 'react'
import { Button, Space, Modal, Input, Image, Typography, Segmented, App as AntdApp } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, AdStatus, BillingTag } from '../components/ui'
import { fmtMoney } from '../components/format'
import { assetPreviewUrl, isPreviewableImage } from '../assetUrl'

const { Paragraph } = Typography

export default function AdReview() {
  const { message } = AntdApp.useApp()
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [filter, setFilter] = useState('ALL')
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

  const counts = useMemo(() => ({
    ALL: rows.length,
    PENDING: rows.filter(r => r.status === 'PENDING').length,
    APPROVED: rows.filter(r => r.status === 'APPROVED').length,
    REJECTED: rows.filter(r => r.status === 'REJECTED').length,
  }), [rows])
  const filtered = filter === 'ALL' ? rows : rows.filter(r => r.status === filter)

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '广告标题', dataIndex: 'title', render: t => <span className="c-strong">{t}</span> },
    {
      title: '素材', dataIndex: 'creativeUrl', width: 82,
      render: (url, r) => url ? <Button size="small" type="link" onClick={() => setPreview(r)}>预览</Button> : <span className="c-dim">无</span>,
    },
    {
      title: '定向标签', dataIndex: 'targetTags',
      render: tags => (tags || '').split(',').map(t => t.trim()).filter(Boolean).slice(0, 5)
        .map(t => <span key={t} className="c-tag-chip">{t}</span>),
    },
    { title: '计费', dataIndex: 'billingType', width: 82, render: t => <BillingTag type={t} /> },
    { title: '预算', dataIndex: 'budget', width: 112, render: v => <span className="c-mono">{fmtMoney(v)}</span> },
    { title: '状态', dataIndex: 'status', width: 96, render: s => <AdStatus status={s} /> },
    {
      title: '拒绝原因', dataIndex: 'rejectReason',
      render: v => v ? <span className="c-muted">{v}</span> : <span className="c-dim">—</span>,
    },
    {
      title: '操作', width: 150,
      render: (_, r) => r.status === 'PENDING' ? (
        <Space size={6}>
          <Button type="primary" size="small" onClick={() => review(r.id, true)}>通过</Button>
          <Button danger size="small" onClick={() => setRejectId(r.id)}>拒绝</Button>
        </Space>
      ) : <span className="c-dim" style={{ fontSize: 12 }}>已处理</span>,
    },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="MODERATION" title="广告审核"
        desc="审核投放商提交的广告素材与定向设置；通过后进入投放池，拒绝需填写原因。"
        actions={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>} />

      <Panel title="广告列表" hint={`共 ${rows.length} 条广告，其中待审核 ${counts.PENDING} 条`}
        extra={
          <Segmented value={filter} onChange={setFilter} options={[
            { label: `全部 ${counts.ALL}`, value: 'ALL' },
            { label: `待审核 ${counts.PENDING}`, value: 'PENDING' },
            { label: `已通过 ${counts.APPROVED}`, value: 'APPROVED' },
            { label: `已拒绝 ${counts.REJECTED}`, value: 'REJECTED' },
          ]} />
        }>
        {error ? <ErrorState message={error} onRetry={load} /> : (
          <PageTable loading={loading} rowKey="id" dataSource={filtered} columns={columns}
            scroll={{ x: 1140 }}
            emptyText="暂无符合条件的广告" pagination={{ pageSize: 10, showSizeChanger: false }} />
        )}
      </Panel>

      <Modal title="拒绝广告" open={rejectId !== null} onCancel={() => setRejectId(null)} onOk={submitReject}
        okText="确认拒绝" cancelText="取消" okButtonProps={{ danger: true }}>
        <Paragraph type="secondary">请填写拒绝原因，广告主会在投放工作台看到此原因。</Paragraph>
        <Input.TextArea rows={3} value={reason} onChange={e => setReason(e.target.value)}
          placeholder="例如：素材不符合规范" />
      </Modal>

      <Modal title={preview?.title} open={!!preview} onCancel={() => setPreview(null)} footer={null} width={720}>
        {isPreviewableImage(preview?.creativeUrl)
          ? (
            <div style={{ background: '#f5f3ee', borderRadius: 10, padding: 12, textAlign: 'center' }}>
              <Image src={assetPreviewUrl(preview.creativeUrl)} alt={preview.title}
                style={{ maxWidth: '100%', maxHeight: '60vh', objectFit: 'contain' }} />
            </div>
          )
          : <Paragraph>该素材不是可直接预览的图片：{preview?.creativeUrl}</Paragraph>}
        {isPreviewableImage(preview?.creativeUrl) && (
          <Paragraph type="secondary" style={{ marginTop: 10, marginBottom: 0, fontSize: 12 }}>
            素材按原始比例完整显示；实际投放时各广告位也会等比缩放，不会裁剪。
          </Paragraph>
        )}
        <div className="c-pending-meta" style={{ marginTop: 14 }}>
          <AdStatus status={preview?.status} />
          <BillingTag type={preview?.billingType} />
          {(preview?.targetTags || '').split(',').map(t => t.trim()).filter(Boolean).map(t => (
            <span key={t} className="c-tag-chip">{t}</span>
          ))}
          <span className="c-dim">预算 {fmtMoney(preview?.budget)}</span>
        </div>
      </Modal>
    </div>
  )
}
