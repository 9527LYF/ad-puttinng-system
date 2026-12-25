import React, { useEffect, useState } from 'react'
import { Button, Modal, Form, Input, InputNumber, Segmented, Select, Space, Upload, App as AntdApp } from 'antd'
import { ReloadOutlined, PlusOutlined, UploadOutlined } from '@ant-design/icons'
import axios from 'axios'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, AdStatus, BillingTag } from '../components/ui'
import { fmtInt, fmtMoney, fmtCtr } from '../components/format'
import Dashboard from './Dashboard'

const MAX_UPLOAD = 5 * 1024 * 1024
const ALLOWED_EXT = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp']

// 上传素材统一存到电商后端（media 页面经 nginx /uploads 或 :8081 读取）
const ecommerceApiBase = () => {
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081/api`
  const parts = hostname.split('.')
  if (parts.length >= 3 && parts[0] !== 'shop' && parts[0] !== 'ecommerce') {
    return `${protocol}//shop.${parts.slice(1).join('.')}/api`
  }
  if (parts[0] === 'shop' || parts[0] === 'ecommerce') return `${protocol}//${hostname}/api`
  return `${protocol}//${hostname}/shop/api`
}

// 端口直连模式（8082）下把 /uploads/... 指到同主机电商 8081，供素材预览
const assetPreviewUrl = (v) => {
  if (typeof v !== 'string' || !v.startsWith('/uploads/')) return v
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${v}`
  return v
}

export default function AdvertiserWorkbench() {
  const { message } = AntdApp.useApp()
  const [ads, setAds] = useState([])
  const [adsLoading, setAdsLoading] = useState(true)
  const [adsError, setAdsError] = useState(null)
  const [report, setReport] = useState([])
  const [reportLoading, setReportLoading] = useState(true)
  const [reportError, setReportError] = useState(null)
  const [tagOptions, setTagOptions] = useState([])
  const [tagsLoading, setTagsLoading] = useState(true)
  const [tagsError, setTagsError] = useState(null)
  const [open, setOpen] = useState(false)
  const [saving, setSaving] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [uploadPercent, setUploadPercent] = useState(0)
  const [busyAction, setBusyAction] = useState(null)
  const [topupOpen, setTopupOpen] = useState(false)
  const [topupAd, setTopupAd] = useState(null)
  const [topupSaving, setTopupSaving] = useState(false)
  const [form] = Form.useForm()
  const [topupForm] = Form.useForm()
  const creativeUrl = Form.useWatch('creativeUrl', form)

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
  const loadTags = () => {
    setTagsLoading(true); setTagsError(null)
    api.get('/advertiser/tags')
      .then(r => {
        const rows = Array.isArray(r.data) ? r.data : []
        setTagOptions(rows.map(t => ({ value: t.tag, label: `${t.tag}（${t.userCount} 位用户）`, userCount: t.userCount })))
      })
      .catch(e => setTagsError(e.response?.data?.error || '加载标签选项失败'))
      .finally(() => setTagsLoading(false))
  }
  const loadAll = () => { loadAds(); loadReport(); loadTags() }
  useEffect(() => { loadAll() }, [])

  const beforeUpload = (file) => {
    const isImage = file.type && file.type.startsWith('image/')
    const ext = (file.name || '').split('.').pop()?.toLowerCase()
    if (!isImage || !ALLOWED_EXT.includes(ext || '')) {
      message.error('仅支持 jpg/png/gif/webp/bmp 图片')
      return false
    }
    if (file.size > MAX_UPLOAD) {
      message.error('图片不能超过 5MB')
      return false
    }
    const fd = new FormData()
    fd.append('file', file)
    setUploading(true)
    setUploadPercent(0)
    const platformToken = localStorage.getItem('platformToken') || ''
    axios.post(`${ecommerceApiBase()}/ads/upload`, fd, {
      headers: { 'Content-Type': 'multipart/form-data', ...(platformToken ? { 'X-Token': platformToken } : {}) },
      onUploadProgress: e => { if (e.total) setUploadPercent(Math.round(e.loaded * 100 / e.total)) },
    })
      .then(r => {
        form.setFieldsValue({ creativeUrl: r.data.url })
        message.success('投放图片上传成功')
      })
      .catch(err => message.error(err.response?.data?.error || '图片上传失败'))
      .finally(() => { setUploading(false); setUploadPercent(0) })
    return false
  }

  const createAd = (values) => {
    setSaving(true)
    const payload = {
      ...values,
      targetTags: Array.isArray(values.targetTags) ? values.targetTags.join(',') : values.targetTags,
    }
    api.post('/advertiser/ads', payload)
      .then(() => {
        message.success('投放已提交平台审核')
        setOpen(false)
        form.resetFields()
        loadAll()
      })
      .catch(e => message.error(e.response?.data?.error || '提交失败，请稍后重试'))
      .finally(() => setSaving(false))
  }

  const changeStatus = (ad, action) => {
    setBusyAction(`${action}-${ad.id}`)
    api.post(`/advertiser/ads/${ad.id}/${action}`)
      .then(() => {
        message.success(action === 'pause' ? '广告已暂停，不再进入广告分发' : '广告已恢复投放')
        loadAll()
      })
      .catch(e => message.error(e.response?.data?.error || '操作失败，请稍后重试'))
      .finally(() => setBusyAction(null))
  }

  const openTopup = (ad) => {
    setTopupAd(ad)
    topupForm.resetFields()
    topupForm.setFieldsValue({ amount: 100 })
    setTopupOpen(true)
  }

  const submitTopup = (values) => {
    if (!topupAd) return
    setTopupSaving(true)
    api.post(`/advertiser/ads/${topupAd.id}/topup`, { amount: values.amount })
      .then(r => {
        message.success(`预算已追加，当前剩余预算 ${fmtMoney(r.data?.budget ?? 0)}`)
        setTopupOpen(false); setTopupAd(null); topupForm.resetFields(); loadAll()
      })
      .catch(e => message.error(e.response?.data?.error || '追加预算失败，请稍后重试'))
      .finally(() => setTopupSaving(false))
  }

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
    {
      title: '操作', key: 'actions', width: 194,
      render: (_, ad) => {
        if (ad.status === 'APPROVED') {
          return (
            <Space size={4} wrap>
              <Button size="small" loading={busyAction === `pause-${ad.id}`} onClick={() => changeStatus(ad, 'pause')}>暂停</Button>
              <Button size="small" onClick={() => openTopup(ad)}>加预算</Button>
            </Space>
          )
        }
        if (ad.status === 'PAUSED') {
          return (
            <Space size={4} wrap>
              <Button size="small" type="primary" ghost loading={busyAction === `resume-${ad.id}`} onClick={() => changeStatus(ad, 'resume')}>恢复</Button>
              <Button size="small" onClick={() => openTopup(ad)}>加预算</Button>
            </Space>
          )
        }
        return <span className="c-dim">—</span>
      },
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
        desc="查看广告计划状态、定向策略与投放数据表现；已通过审核的计划可暂停/恢复、追加预算。已提交的标题、标签、出价不可修改（需新建投放）。"
        actions={<>
          <Button icon={<ReloadOutlined />} onClick={loadAll} loading={adsLoading || reportLoading}>刷新数据</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setOpen(true)}>新建投放</Button>
        </>} />

      <Dashboard />

      <Panel title="广告计划" hint={`共 ${ads.length} 个计划 · 已通过计划可暂停/恢复/加预算；已提交内容不可编辑，需新建投放`} flush>
        {adsError ? <div style={{ padding: 14 }}><ErrorState message={adsError} onRetry={loadAds} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={adsLoading} rowKey="id" dataSource={ads} columns={adColumns}
              scroll={{ x: 1080 }}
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

      <Modal title="新建投放" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()}
        okText="提交审核" cancelText="取消" confirmLoading={saving} destroyOnHidden width={560}>
        <Form form={form} layout="vertical" onFinish={createAd} requiredMark={false}
          initialValues={{ billingType: 'CPC', budget: 500, bidPrice: 1 }}>
          <Form.Item name="title" label="广告标题" rules={[{ required: true, whitespace: true, message: '请输入标题' }, { max: 60, message: '标题不超过 60 字' }]}>
            <Input placeholder="一句话说明推广内容" />
          </Form.Item>
          <Form.Item name="creativeUrl" label="素材（URL 或投放图片）" rules={[{ required: true, whitespace: true, message: '请填写素材 URL 或上传投放图片' }]}>
            <Input placeholder="/uploads/xxx.png 或 https://..." />
          </Form.Item>
          <Form.Item label="上传投放图片">
            <Upload beforeUpload={beforeUpload} maxCount={1} showUploadList={false} accept="image/jpeg,image/png,image/gif,image/webp,image/bmp">
              <Button icon={<UploadOutlined />} loading={uploading}>{uploading ? `上传中 ${uploadPercent}%` : '点击上传图片（≤5MB）'}</Button>
            </Upload>
            {uploading && <div style={{ marginTop: 6 }}><div className="c-upload-progress"><span style={{ width: `${uploadPercent}%` }} /></div></div>}
            {creativeUrl && (
              <div style={{ marginTop: 10 }}>
                <img alt="素材预览" src={assetPreviewUrl(creativeUrl)} onError={e => { e.currentTarget.style.display = 'none' }}
                  style={{ maxWidth: '100%', maxHeight: 120, borderRadius: 8, display: 'block' }} />
              </div>
            )}
          </Form.Item>
          <Form.Item name="targetTags" label="定向标签（可多选）"
            rules={[{ required: true, type: 'array', min: 1, message: '请至少选择一个定向标签' }]}
            extra={tagsError ? (
              <span>{tagsError}，<Button type="link" size="small" style={{ padding: 0, height: 'auto' }} onClick={loadTags} loading={tagsLoading}>重试加载</Button></span>
            ) : `选项来自真实用户兴趣标签库，共 ${tagOptions.length} 个可用标签；可搜索多选`}>
            <Select mode="multiple" showSearch optionFilterProp="label" allowClear
              placeholder="选择真实用户兴趣标签（可搜索）" loading={tagsLoading} maxTagCount="responsive"
              options={tagOptions} notFoundContent={tagsLoading ? '加载中…' : '暂无可选兴趣标签'} />
          </Form.Item>
          <Form.Item name="billingType" label="计费方式">
            <Segmented options={[{ value: 'CPC', label: 'CPC 按点击' }, { value: 'CPM', label: 'CPM 按千次曝光' }]} />
          </Form.Item>
          <Form.Item name="budget" label="总预算" rules={[{ required: true, message: '请输入预算' }, { type: 'number', min: 1, max: 1000000, message: '预算需在 1–1,000,000 之间' }]}>
            <InputNumber min={1} max={1000000} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="bidPrice" label="出价（CPC 每次 / CPM 每千次）" rules={[{ required: true, message: '请输入出价' }, { type: 'number', min: 0.1, max: 10000, message: '出价需在 0.1–10,000 之间' }]}>
            <InputNumber min={0.1} max={10000} step={0.5} style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal title={`追加预算 · ${topupAd?.title || ''}`} open={topupOpen}
        onCancel={() => { setTopupOpen(false); setTopupAd(null) }}
        onOk={() => topupForm.submit()} okText="确认追加" cancelText="取消"
        confirmLoading={topupSaving} destroyOnHidden width={430}>
        <Form form={topupForm} layout="vertical" onFinish={submitTopup}
          initialValues={{ amount: 100 }} requiredMark={false}>
          <div style={{ marginBottom: 12 }}>
            当前剩余预算：<b>{fmtMoney(topupAd?.budget ?? 0)}</b>
          </div>
          <Form.Item name="amount" label="追加金额（元）"
            rules={[{ required: true, message: '请输入追加金额' }, { type: 'number', min: 1, max: 1000000, message: '金额需在 1–1,000,000 之间' }]}
            extra="追加后立即生效；金额 1–1,000,000 元，最多两位小数。">
            <InputNumber min={1} max={1000000} precision={2} style={{ width: '100%' }} addonAfter="元" />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  )
}
