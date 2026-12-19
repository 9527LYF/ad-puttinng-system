import React, { useEffect, useState } from 'react'
import { Button, Modal, Form, Input, InputNumber, Segmented, App as AntdApp } from 'antd'
import { ReloadOutlined, PlusOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, AdStatus, BillingTag } from '../components/ui'
import { fmtInt, fmtMoney, fmtCtr } from '../components/format'
import Dashboard from './Dashboard'

export default function AdvertiserWorkbench() {
  const { message } = AntdApp.useApp()
  const [ads, setAds] = useState([])
  const [adsLoading, setAdsLoading] = useState(true)
  const [adsError, setAdsError] = useState(null)
  const [report, setReport] = useState([])
  const [reportLoading, setReportLoading] = useState(true)
  const [reportError, setReportError] = useState(null)
  const [open, setOpen] = useState(false)
  const [saving, setSaving] = useState(false)
  const [form] = Form.useForm()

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

  const createAd = (values) => {
    setSaving(true)
    api.post('/advertiser/ads', values)
      .then(() => {
        message.success('投放已提交平台审核')
        setOpen(false)
        form.resetFields()
        loadAll()
      })
      .catch(e => message.error(e.response?.data?.error || '提交失败，请稍后重试'))
      .finally(() => setSaving(false))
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
        actions={<>
          <Button icon={<ReloadOutlined />} onClick={loadAll} loading={adsLoading || reportLoading}>刷新数据</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setOpen(true)}>新建投放</Button>
        </>} />

      <Dashboard />

      <Panel title="广告计划" hint={`共 ${ads.length} 个计划 · 可在平台新建投放，也可在电商站「我的广告」创建并提交审核`} flush>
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

      <Modal title="新建投放" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()}
        okText="提交审核" cancelText="取消" confirmLoading={saving} destroyOnHidden width={560}>
        <Form form={form} layout="vertical" onFinish={createAd} requiredMark={false}
          initialValues={{ billingType: 'CPC', budget: 500, bidPrice: 1 }}>
          <Form.Item name="title" label="广告标题" rules={[{ required: true, whitespace: true, message: '请输入标题' }, { max: 60, message: '标题不超过 60 字' }]}>
            <Input placeholder="一句话说明推广内容" />
          </Form.Item>
          <Form.Item name="creativeUrl" label="素材 URL" rules={[{ required: true, whitespace: true, message: '请提供素材地址' }]}>
            <Input placeholder="/uploads/xxx.png 或 https://..." />
          </Form.Item>
          <Form.Item name="targetTags" label="定向标签（逗号分隔）" rules={[{ required: true, message: '请输入定向标签' }]}>
            <Input placeholder="手机,数码,拍照" />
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
    </div>
  )
}
