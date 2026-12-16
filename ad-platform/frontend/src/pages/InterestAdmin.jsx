import React, { useEffect, useState } from 'react'
import { Card, Table, Input, InputNumber, Button, Space, Tag, Select, Typography, message, Drawer, Alert, Modal } from 'antd'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'

const { Text, Paragraph } = Typography

// 受控候选词库：来自系统标签体系，管理员优先从这里选，避免自由文本随意打标
const TAG_LIBRARY = ['数码', '手机', '电脑', '耳机', '拍照', '音乐', '图书', '文学', '办公', '运动', '户外', '旅行', '咖啡', '食品', '阅读']

export default function InterestAdmin() {
  const [users, setUsers] = useState([])
  const [uid, setUid] = useState('')
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [selectedTag, setSelectedTag] = useState(undefined)
  const [customTag, setCustomTag] = useState('')
  const [audits, setAudits] = useState([])
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(null) // {tag, weight}

  useEffect(() => {
    api.get('/identity/users').then(r => {
      const list = r.data || []
      setUsers(list)
      if (list.length) setUid(list[0].uid)
    }).catch(() => message.error('加载用户失败'))
  }, [])

  const load = () => {
    if (!uid) return
    setLoading(true); setError(null)
    api.get(`/admin/users/${uid}/interests`).then(r => setRows(r.data || []))
      .catch(e => setError(e.response?.data?.error || '加载兴趣失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [uid])

  const loadAudits = () => {
    if (!uid) return
    api.get(`/admin/users/${uid}/interests/audits`).then(r => setAudits(r.data || []))
      .catch(() => setAudits([]))
  }

  // 权重变更走确认 + 理由，避免"随意"改
  const applyWeight = async (tag, weight, inputReason) => {
    const w = Math.max(0.1, Math.min(10, Number(weight)))
    try {
      await api.post(`/admin/users/${uid}/interests`, {
        tag, weight: w, operator: 'admin', reason: inputReason || '人工校准',
      })
      message.success('已更新（已记入审计日志）')
      setPending(null); setReason(''); load()
    } catch (e) { message.error(e.response?.data?.error || '更新失败') }
  }

  const columns = [
    { title: '标签', dataIndex: 'tag' },
    {
      title: '来源', dataIndex: 'source', width: 110,
      render: s => <Tag color={s === 'MANUAL' ? 'purple' : 'blue'}>{s === 'MANUAL' ? '人工校准' : '自动采集'}</Tag>,
    },
    {
      title: '权重', dataIndex: 'weight', width: 130,
      render: (w, r) => <InputNumber min={0.1} max={10} step={0.5} defaultValue={w}
        onBlur={e => {
          const val = Number(e.target.value)
          if (val !== r.weight) { setPending({ tag: r.tag, weight: val }); setReason('') }
        }} />,
    },
    { title: '更新时间', dataIndex: 'updatedAt', render: t => <Text type="secondary" style={{ fontSize: 12 }}>{t}</Text> },
  ]

  const auditColumns = [
    { title: '时间', dataIndex: 'createdAt' },
    { title: '标签', dataIndex: 'tag' },
    { title: '动作', dataIndex: 'action', render: a => <Tag>{a === 'ADD' ? '新增' : '修改'}</Tag> },
    { title: '权重', key: 'w', render: (_, r) => `${r.oldWeight} → ${r.newWeight}` },
    { title: '操作者', dataIndex: 'operator' },
    { title: '理由', dataIndex: 'reason' },
  ]

  return <Card title="用户兴趣档案" extra={
    <Space>
      <Text type="secondary">用户</Text>
      <Select showSearch value={uid || undefined} onChange={setUid} style={{ width: 180 }}
        placeholder="选择注册用户"
        options={users.map(u => ({ value: u.uid, label: u.username }))} />
      <Button onClick={() => { loadAudits(); setDrawerOpen(true) }}>变更记录</Button>
    </Space>
  }>
    <Alert type="info" showIcon style={{ marginBottom: 12 }}
      message="管理员可人工校准用户兴趣（影响广告匹配），所有人工变更均记入审计日志。" />

    <Space style={{ marginBottom: 12 }} wrap>
      <Select showSearch allowClear placeholder="从标签库选择" value={selectedTag} onChange={v => { setSelectedTag(v); if (v) setCustomTag('') }}
        style={{ width: 200 }}
        options={[...new Set([...TAG_LIBRARY, ...rows.map(r => r.tag)])].map(t => ({ value: t, label: t }))} />
      <Input placeholder="或输入新标签" value={customTag} onChange={e => { setCustomTag(e.target.value); if (e.target.value) setSelectedTag(undefined) }} style={{ width: 180 }} />
      <Button type="primary" disabled={!uid || (!selectedTag && !customTag.trim())}
        onClick={() => {
          const tag = selectedTag || customTag.trim()
          applyWeight(tag, 1.0, '人工新增标签'); setSelectedTag(undefined); setCustomTag('')
        }}>添加标签</Button>
    </Space>

    {error ? <ErrorState message={error} onRetry={load} /> : (
      <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
        emptyText="该用户暂无兴趣标签" pagination={{ pageSize: 10, showSizeChanger: false }} />
    )}

    <Modal title="确认权重变更" open={!!pending} onCancel={() => setPending(null)}
      onOk={() => applyWeight(pending.tag, pending.weight, reason)} okText="确认">
      <Paragraph>将「{pending?.tag}」的权重改为 <Text strong>{pending?.weight}</Text>（范围 0.1–10）。</Paragraph>
      <Input.TextArea rows={2} value={reason} onChange={e => setReason(e.target.value)} placeholder="变更理由（可选，默认：人工校准）" />
    </Modal>

    <Drawer title="兴趣标签变更记录" open={drawerOpen} onClose={() => setDrawerOpen(false)} width={640}>
      <PageTable rowKey="id" dataSource={audits} columns={auditColumns} pagination={{ pageSize: 10, showSizeChanger: false }}
        emptyText="暂无人工变更记录" />
    </Drawer>
  </Card>
}
