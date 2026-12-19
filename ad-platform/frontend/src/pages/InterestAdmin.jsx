import React, { useEffect, useMemo, useState } from 'react'
import { Input, InputNumber, Button, Tag, Select, Typography, Drawer, Modal, App as AntdApp } from 'antd'
import { PlusOutlined, HistoryOutlined, InfoCircleOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, Banner } from '../components/ui'
import { fmtTime } from '../components/format'

const { Text, Paragraph } = Typography

// 受控候选词库：来自系统标签体系，管理员优先从这里选，避免自由文本随意打标
const TAG_LIBRARY = ['数码', '手机', '电脑', '耳机', '拍照', '音乐', '图书', '文学', '办公', '运动', '户外', '旅行', '咖啡', '食品', '阅读']

export default function InterestAdmin() {
  const { message } = AntdApp.useApp()
  const [users, setUsers] = useState([])
  const [uid, setUid] = useState('')
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [selectedTag, setSelectedTag] = useState(undefined)
  const [customTag, setCustomTag] = useState('')
  const [audits, setAudits] = useState([])
  const [auditLoading, setAuditLoading] = useState(false)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(null) // { tag, weight }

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
    setAuditLoading(true)
    api.get(`/admin/users/${uid}/interests/audits`).then(r => setAudits(r.data || []))
      .catch(() => setAudits([]))
      .finally(() => setAuditLoading(false))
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

  const addTag = () => {
    const tag = selectedTag || customTag.trim()
    if (!uid || !tag) return
    applyWeight(tag, 1.0, '人工新增标签')
    setSelectedTag(undefined); setCustomTag('')
  }

  const selectedUser = users.find(u => u.uid === uid)
  const stats = useMemo(() => ({
    total: rows.length,
    manual: rows.filter(r => r.source === 'MANUAL').length,
    top: rows.reduce((best, r) => (Number(r.weight) > Number(best?.weight ?? -Infinity) ? r : best), null),
  }), [rows])

  const columns = [
    {
      title: '标签', dataIndex: 'tag',
      render: t => <span className="c-tag-chip">{t}</span>,
    },
    {
      title: '来源', dataIndex: 'source', width: 116,
      render: s => <Tag color={s === 'MANUAL' ? 'purple' : 'blue'}>{s === 'MANUAL' ? '人工校准' : '自动采集'}</Tag>,
    },
    {
      title: '权重', dataIndex: 'weight', width: 230,
      render: (w, r) => (
        <div className="c-weight-cell">
          <InputNumber key={`${r.id}-${w}`} min={0.1} max={10} step={0.5} defaultValue={w}
            onBlur={e => {
              const val = Number(e.target.value)
              if (Number.isFinite(val) && val !== r.weight) {
                setPending({ tag: r.tag, weight: val }); setReason('')
              }
            }} />
          <div className={`c-meter${r.source === 'MANUAL' ? ' tone-amber' : ''}`} aria-hidden="true">
            <span style={{ width: `${Math.min(100, Math.max(0, (Number(w) / 10) * 100))}%` }} />
          </div>
        </div>
      ),
    },
    {
      title: '更新时间', dataIndex: 'updatedAt',
      render: t => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtTime(t)}</span>,
    },
  ]

  const auditColumns = [
    {
      title: '时间', dataIndex: 'createdAt', width: 150,
      render: t => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtTime(t)}</span>,
    },
    { title: '标签', dataIndex: 'tag', width: 96, render: t => <span className="c-tag-chip">{t}</span> },
    {
      title: '动作', dataIndex: 'action', width: 82,
      render: a => <Tag color={a === 'ADD' ? 'green' : 'orange'}>{a === 'ADD' ? '新增' : '修改'}</Tag>,
    },
    {
      title: '权重', key: 'w', width: 112,
      render: (_, r) => <span className="c-mono">{r.oldWeight} → {r.newWeight}</span>,
    },
    { title: '操作者', dataIndex: 'operator', width: 78 },
    { title: '理由', dataIndex: 'reason' },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="AUDIENCE" title="兴趣档案"
        desc="查看并人工校准用户兴趣标签与权重；所有人工变更都会记入审计日志。"
        actions={<>
          <div className="c-toolbar">
            <span className="c-toolbar-label">当前用户</span>
            <Select showSearch value={uid || undefined} onChange={setUid} style={{ width: 200 }}
              placeholder="选择注册用户" optionFilterProp="label"
              options={users.map(u => ({ value: u.uid, label: `${u.username} · ${u.uid}` }))} />
          </div>
          <Button icon={<HistoryOutlined />} onClick={() => { loadAudits(); setDrawerOpen(true) }}>变更记录</Button>
        </>} />

      <Panel title="用户画像" hint={selectedUser ? `当前用户 ${selectedUser.username}（${selectedUser.uid}）` : '请选择用户'}
        extra={<span className="c-dim" style={{ fontSize: 12 }}>权重范围 0.1 – 10</span>}>
        <div className="c-user-strip">
          <div className="c-user-strip-main">
            <div className="c-user-avatar">{selectedUser?.username?.[0] || 'U'}</div>
            <div>
              <div className="c-user-strip-name">{selectedUser?.username || '未选择用户'}</div>
              <div className="c-user-strip-uid">{uid || '—'}</div>
            </div>
          </div>
          <div className="c-mini-stats">
            <div className="c-mini-stat">
              <div className="c-mini-stat-label">标签总数</div>
              <div className="c-mini-stat-value">{stats.total}</div>
            </div>
            <div className="c-mini-stat">
              <div className="c-mini-stat-label">人工校准</div>
              <div className="c-mini-stat-value tone-amber">{stats.manual}</div>
            </div>
            <div className="c-mini-stat">
              <div className="c-mini-stat-label">最高权重标签</div>
              <div className="c-mini-stat-value tone-cyan">
                {stats.top ? `${stats.top.tag} · ${stats.top.weight}` : '—'}
              </div>
            </div>
          </div>
        </div>
      </Panel>

      <Panel title="兴趣标签" hint="修改权重或新增标签将影响广告匹配，并写入审计日志">
        <Banner icon={<InfoCircleOutlined />}>
          管理员可<strong>人工校准用户兴趣</strong>（影响广告匹配），所有人工变更均记入审计日志。
        </Banner>

        <div className="c-toolbar" style={{ margin: '14px 0 14px' }}>
          <Select showSearch allowClear placeholder="从标签库选择" value={selectedTag}
            onChange={v => { setSelectedTag(v); if (v) setCustomTag('') }} style={{ width: 190 }}
            optionFilterProp="label"
            options={[...new Set([...TAG_LIBRARY, ...rows.map(r => r.tag)])].map(t => ({ value: t, label: t }))} />
          <Input placeholder="或输入新标签" value={customTag}
            onChange={e => { setCustomTag(e.target.value); if (e.target.value) setSelectedTag(undefined) }}
            style={{ width: 190 }} />
          <Button type="primary" icon={<PlusOutlined />} disabled={!uid || (!selectedTag && !customTag.trim())}
            onClick={addTag}>添加标签</Button>
        </div>

        {error ? <ErrorState message={error} onRetry={load} /> : (
          <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
            scroll={{ x: 720 }}
            emptyText="该用户暂无兴趣标签" pagination={{ pageSize: 10, showSizeChanger: false }} />
        )}
      </Panel>

      <Modal title="确认权重变更" open={!!pending} onCancel={() => setPending(null)}
        onOk={() => applyWeight(pending.tag, pending.weight, reason)} okText="确认变更" cancelText="取消">
        <Paragraph>将「{pending?.tag}」的权重改为 <Text strong>{pending?.weight}</Text>（允许范围 0.1–10）。</Paragraph>
        <Input.TextArea rows={2} value={reason} onChange={e => setReason(e.target.value)}
          placeholder="变更理由（可选，默认：人工校准）" />
      </Modal>

      <Drawer title={`兴趣标签变更记录${selectedUser ? ` · ${selectedUser.username}` : ''}`}
        open={drawerOpen} onClose={() => setDrawerOpen(false)} width={680}>
        <PageTable loading={auditLoading} rowKey="id" dataSource={audits} columns={auditColumns}
          scroll={{ x: 560 }}
          pagination={{ pageSize: 10, showSizeChanger: false }} emptyText="暂无人工变更记录" />
      </Drawer>
    </div>
  )
}
