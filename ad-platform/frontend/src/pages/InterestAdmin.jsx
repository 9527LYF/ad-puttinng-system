import React, { useEffect, useMemo, useState } from 'react'
import { Input, InputNumber, Button, Tag, Select, Typography, Drawer, Modal, Alert, App as AntdApp } from 'antd'
import { PlusOutlined, HistoryOutlined, InfoCircleOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel, Banner } from '../components/ui'
import { fmtTime } from '../components/format'

const { Text, Paragraph } = Typography

// 受控候选词库：来自系统标签体系，管理员优先从这里选，避免自由文本随意打标
const TAG_LIBRARY = ['数码', '手机', '电脑', '耳机', '拍照', '音乐', '图书', '文学', '办公', '运动', '户外', '旅行', '咖啡', '食品', '阅读']
const fmtScore = (value, digits = 2) => {
  const n = Number(value)
  return Number.isFinite(n) ? n.toFixed(digits) : '—'
}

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
  const [tagOptions, setTagOptions] = useState([])
  const [previewContextTag, setPreviewContextTag] = useState(undefined)
  const [preview, setPreview] = useState(null)
  const [previewLoading, setPreviewLoading] = useState(false)
  const [previewError, setPreviewError] = useState(null)

  useEffect(() => {
    api.get('/identity/users').then(r => {
      const list = r.data || []
      setUsers(list)
      if (list.length) setUid(list[0].uid)
    }).catch(() => message.error('加载用户失败'))
    api.get('/identity/interest-options').then(r => {
      setTagOptions(Array.isArray(r.data) ? r.data : [])
    }).catch(() => setTagOptions([]))
  }, [])

  const load = () => {
    if (!uid) return
    setLoading(true); setError(null)
    api.get(`/admin/users/${uid}/interests`).then(r => setRows(r.data || []))
      .catch(e => setError(e.response?.data?.error || '加载兴趣失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [uid])

  const loadPreview = () => {
    if (!uid) {
      setPreview(null)
      setPreviewError(null)
      return
    }
    setPreviewLoading(true)
    setPreviewError(null)
    api.get(`/admin/users/${uid}/score-preview`, {
      params: { contextTag: previewContextTag || undefined },
    }).then(r => setPreview(r.data || null))
      .catch(e => {
        setPreview(null)
        setPreviewError(e.response?.data?.error || '加载评分试算失败')
      })
      .finally(() => setPreviewLoading(false))
  }
  useEffect(() => { loadPreview() }, [uid, previewContextTag])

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
      setPending(null); setReason(''); load(); loadPreview()
    } catch (e) { message.error(e.response?.data?.error || '更新失败') }
  }

  const addTag = () => {
    const tag = selectedTag || customTag.trim()
    if (!uid || !tag) return
    applyWeight(tag, 1.0, '人工新增标签')
    setSelectedTag(undefined); setCustomTag('')
  }

  const selectedUser = users.find(u => u.uid === uid)
  const contextOptions = useMemo(() => {
    const source = tagOptions.length
      ? tagOptions.map(o => o?.tag)
      : [...TAG_LIBRARY, ...rows.map(r => r.tag)]
    return [...new Set(source.filter(Boolean))].map(t => ({ value: t, label: t }))
  }, [tagOptions, rows])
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

  const previewColumns = [
    {
      title: '广告', dataIndex: 'title', width: 250,
      render: (title, r) => (
        <div>
          <div style={{ fontWeight: 600 }}>{title}</div>
          <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>
            #{r.adId} · {r.billingType || '—'} · 预算 {fmtScore(r.budget, 2)}
          </div>
        </div>
      ),
    },
    {
      title: '兴趣分（原始 / 归一化）', key: 'interest', width: 230,
      render: (_, r) => (
        <div>
          <div className="c-mono">
            {fmtScore(r.interestRaw, 2)} <span className="c-dim">/ {fmtScore(r.interestNorm, 4)}</span>
          </div>
          <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>
            {r.matchedInterests?.length
              ? r.matchedInterests.map(m => `${m.tag}×${fmtScore(m.weight, 2)}`).join(' + ')
              : '无兴趣命中'}
          </div>
        </div>
      ),
    },
    {
      title: '上下文分（原始 / 归一化）', key: 'context', width: 210,
      render: (_, r) => (
        <div>
          <div className="c-mono">
            {r.contextRaw ?? 0} <span className="c-dim">/ {fmtScore(r.contextNorm, 4)}</span>
          </div>
          <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>
            {r.matchedContextTags?.length ? r.matchedContextTags.join('、') : '无上下文命中'}
          </div>
        </div>
      ),
    },
    {
      title: '出价（原始 / 归一化）', key: 'bid', width: 190,
      render: (_, r) => {
        const unit = r.billingType === 'CPC' ? '元/点击' : r.billingType === 'CPM' ? '元/千次' : ''
        return (
          <div>
            <div className="c-mono">
              {fmtScore(r.bidRaw, 2)} {unit} <span className="c-dim">/ {fmtScore(r.bidNorm, 4)}</span>
            </div>
            <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>同计费类型相对比例</div>
          </div>
        )
      },
    },
    {
      title: '加权总分', dataIndex: 'totalScore', width: 120,
      render: value => (
        <div>
          <span className="c-mono" style={{ fontWeight: 700 }}>{fmtScore(value, 4)}</span>
          <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>0.6I + 0.2C + 0.2B</div>
        </div>
      ),
    },
    {
      title: '命中 / 排序池', key: 'hit', width: 190,
      render: (_, r) => (
        <div>
          <div>
            {r.interestHit && <Tag color="blue">兴趣命中</Tag>}
            {r.contextHit && <Tag color="cyan">上下文命中</Tag>}
            {!r.relevant && <Tag>无命中</Tag>}
          </div>
          <div className="c-dim" style={{ fontSize: 12, marginTop: 4 }}>
            {r.relevant ? '相关候选 · 按综合分' : '仅公平探索轮播'}
          </div>
        </div>
      ),
    },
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

      <Panel title="广告评分试算"
        hint={selectedUser ? `当前用户 ${selectedUser.username}（${selectedUser.uid}）` : '请选择用户'}
        extra={<span className="c-dim" style={{ fontSize: 12 }}>试算不模拟同页去重与频控</span>}>
        <Banner icon={<InfoCircleOutlined />}>
          排序分 = <strong>0.6 × 兴趣归一化分 + 0.2 × 上下文归一化分 + 0.2 × 出价归一化分</strong>。
          原始分仅在本页展示，实际投放按归一化分选优；同分轮播，兴趣和上下文均无命中时只做公平轮播。
        </Banner>
        <div className="c-toolbar" style={{ margin: '14px 0' }}>
          <span className="c-toolbar-label">试算上下文标签</span>
          <Select allowClear showSearch optionFilterProp="label"
            placeholder="可选；不选则上下文分为 0"
            value={previewContextTag} onChange={setPreviewContextTag}
            options={contextOptions} style={{ width: 260 }} />
        </div>
        {preview?.scoringMode === 'EXPLORATION' && (
          <Alert type="warning" showIcon style={{ marginBottom: 12 }}
            message="当前无兴趣/上下文命中：实际投放将公平轮播，出价不参与排序；下表综合分仅供观察。" />
        )}
        {preview?.scoringMode === 'RELEVANT' && (
          <Alert type="info" showIcon style={{ marginBottom: 12 }}
            message="当前存在相关命中：仅兴趣或上下文命中的候选按综合分排序，无命中候选不参与本次竞争。" />
        )}
        {previewError ? <ErrorState message={previewError} onRetry={loadPreview} /> : (
          <PageTable loading={previewLoading} rowKey="adId"
            dataSource={preview?.candidates || []} columns={previewColumns}
            scroll={{ x: 1190 }} pagination={false}
            emptyText="当前没有可投广告候选" />
        )}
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
