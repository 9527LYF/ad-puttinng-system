import React, { useEffect, useState } from 'react'
import { App as AntdApp, Button, Form, Input, Modal, Select, Switch } from 'antd'
import { EditOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import axios from 'axios'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel } from '../components/ui'
import { fmtTime } from '../components/format'

// 第四阶段 4A（按验收反馈调整）：媒体主广告位编辑统一收口到广告平台。
// 归属仍由媒体后端的 ProviderSlotController 以平台 token 校验；平台前端只是调用该媒体 API。
const SITE_BY_MEMBER = {
  '2': {
    site: 'news', label: '新闻头条', exampleSize: '728x90',
    placements: [
      { value: 'home-top', label: '首页顶部横幅（新闻页顶部）' },
      { value: 'home-right', label: '首页右栏（新闻页右侧栏）' },
    ],
  },
  '3': {
    site: 'feed', label: '微光信息流', exampleSize: 'feed-native',
    placements: [
      { value: 'feed-inline', label: '信息流原生卡片（首条动态后）' },
      { value: 'feed-spot', label: '发现页故事栏右侧小广告位' },
    ],
  },
}
const PLACEMENT_LABEL = { 'home-top': '首页顶部横幅', 'home-right': '首页右栏', 'feed-inline': '信息流原生卡片', 'feed-spot': '发现页小广告位' }

function providerSlotsApiBase(site) {
  const { protocol, hostname, port, origin } = window.location
  if (['8081', '8082', '8083', '8084'].includes(port)) {
    return `${protocol}//${hostname}:${site === 'news' ? '8083' : '8084'}/api/provider/slots`
  }
  if (hostname.startsWith('platform.')) {
    return `${protocol}//${site}.${hostname.slice('platform.'.length)}/api/provider/slots`
  }
  return `${origin}/${site}/api/provider/slots`
}

/** 平台媒体主工作台：管理所属媒体的广告位（新闻 member2 / 微光 member3），保存后由媒体站同步登记到平台台账。 */
export default function ProviderSlotAdmin() {
  const { message } = AntdApp.useApp()
  const [who, setWho] = useState(null)
  const [whoError, setWhoError] = useState(null)
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [togglingId, setTogglingId] = useState(null)
  const [form] = Form.useForm()
  const token = localStorage.getItem('platformToken') || ''
  const headers = { 'X-Token': token }
  const meta = who ? SITE_BY_MEMBER[String(who.memberId)] : null

  const loadWho = () => {
    setWhoError(null)
    api.get('/auth/me')
      .then(r => setWho(r.data))
      .catch(e => setWhoError(e.response?.data?.error || '读取平台账号信息失败，请稍后重试'))
  }
  useEffect(() => { loadWho() }, [])

  const load = () => {
    if (!meta) return
    setLoading(true); setError(null)
    axios.get(providerSlotsApiBase(meta.site), { headers })
      .then(r => setRows(Array.isArray(r.data) ? r.data : []))
      .catch(e => setError(e.response?.data?.error || '加载广告位失败，请稍后重试'))
      .finally(() => setLoading(false))
  }
  // meta 由账号查询结果决定；token 变化（重新登录）也刷新
  useEffect(() => { if (meta) load() }, [meta?.site, token])

  const openCreate = () => {
    setEditing(null); form.resetFields()
    form.setFieldsValue({ placement: meta.placements[0].value })
    setModalOpen(true)
  }
  const openEdit = (row) => {
    setEditing(row)
    form.setFieldsValue({ name: row.name, size: row.size, placement: row.placement || meta.placements[0].value })
    setModalOpen(true)
  }

  const submit = (values) => {
    if (!meta) return
    setSaving(true)
    const payload = { name: (values.name || '').trim(), size: (values.size || '').trim(), placement: values.placement }
    const req = editing
      ? axios.put(`${providerSlotsApiBase(meta.site)}/${editing.id}`, { ...payload, enabled: editing.enabled !== false }, { headers })
      : axios.post(providerSlotsApiBase(meta.site), payload, { headers })
    req
      .then((r) => {
        const synced = r.data?.platformSynced !== false && r.data?.syncPending !== true
        if (synced) message.success(editing ? '广告位已更新并同步到平台' : '广告位已创建并同步到平台')
        else message.warning('广告位已保存本地，平台登记待自动重试')
        setModalOpen(false); setEditing(null); form.resetFields(); load()
      })
      .catch(e => message.error(e.response?.data?.error || '保存失败，请稍后重试'))
      .finally(() => setSaving(false))
  }

  const toggleEnabled = (row, checked) => {
    if (!meta) return
    setTogglingId(row.id)
    const body = { name: row.name, size: row.size, enabled: checked }
    if (row.placement) body.placement = row.placement
    axios.put(`${providerSlotsApiBase(meta.site)}/${row.id}`, body, { headers })
      .then((r) => {
        const synced = r.data?.platformSynced !== false && r.data?.syncPending !== true
        if (synced) message.success(checked ? '广告位已启用并同步到平台' : '广告位已停用并同步到平台')
        else message.warning('状态已保存本地，平台登记待自动重试')
        load()
      })
      .catch(e => message.error(e.response?.data?.error || '操作失败，请稍后重试'))
      .finally(() => setTogglingId(null))
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 58, render: id => <span className="c-mono c-dim">#{id}</span> },
    {
      title: '平台广告位 ID', dataIndex: 'platformSlotId', width: 176,
      render: v => <span className="c-mono" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{v || '—'}</span>,
    },
    { title: '广告位名称', dataIndex: 'name', render: v => <span className="c-strong">{v}</span> },
    { title: '尺寸', dataIndex: 'size', width: 100 },
    {
      title: '展示位置', dataIndex: 'placement', width: 128,
      render: v => PLACEMENT_LABEL[v] || <span className="c-dim">未绑定版位</span>,
    },
    {
      title: '状态', dataIndex: 'enabled', width: 104,
      render: (enabled, row) => (
        <div>
          <Switch checked={enabled !== false} checkedChildren="启用" unCheckedChildren="停用"
            loading={togglingId === row.id} onChange={checked => toggleEnabled(row, checked)} />
          {row.syncPending ? <div style={{ fontSize: 11, color: '#c97616', marginTop: 2 }}>平台登记待同步</div> : null}
        </div>
      ),
    },
    {
      title: '最近同步', dataIndex: 'updatedAt', width: 160,
      render: t => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtTime(t)}</span>,
    },
    {
      title: '操作', width: 84, align: 'right',
      render: (_, row) => <Button type="link" size="small" icon={<EditOutlined />} onClick={() => openEdit(row)}>编辑</Button>,
    },
  ]

  if (whoError) {
    return (
      <div className="c-stack">
        <PageHeader kicker="PLACEMENTS" title="广告位管理" desc="管理所属媒体的广告位。" />
        <Panel><div style={{ padding: 14 }}><ErrorState message={whoError} onRetry={loadWho} /></div></Panel>
      </div>
    )
  }
  if (!who) {
    return (
      <div className="c-stack">
        <PageHeader kicker="PLACEMENTS" title="广告位管理" desc="正在读取账号与所属媒体…" />
        <Panel><div style={{ padding: 24 }}><span className="c-dim">正在读取账号与所属媒体…</span></div></Panel>
      </div>
    )
  }
  if (!meta) {
    return (
      <div className="c-stack">
        <PageHeader kicker="PLACEMENTS" title="广告位管理" desc="当前账号未绑定可管理的媒体。" />
        <Panel><div style={{ padding: 14 }}><ErrorState message="当前账号未绑定媒体（仅新闻头条 member2 / 微光信息流 member3 可管理广告位）" /></div></Panel>
      </div>
    )
  }

  const enabledCount = rows.filter(s => s.enabled !== false).length
  return (
    <div className="c-stack">
      <PageHeader kicker="PLACEMENTS" title="广告位管理"
        desc={`管理${meta.label}的广告位：新增时选择页面真实存在的展示位置，也可改名、改尺寸、启用或停用。保存后由媒体站写回并登记到平台广告位台账；停用不删除历史投放数据。`}
        actions={
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新数据</Button>
            <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>新增广告位</Button>
          </div>
        } />

      <Panel title={`${meta.label} · 广告位`} hint={`共 ${rows.length} 个 · 启用 ${enabledCount} 个`} flush>
        {error ? <div style={{ padding: 14 }}><ErrorState message={error} onRetry={load} /></div> : (
          <div className="c-table-wrap">
            <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
              scroll={{ x: 820 }} pagination={false}
              emptyText="还没有广告位，点击右上角「新增广告位」创建" />
          </div>
        )}
      </Panel>

      <Modal title={editing ? '编辑广告位' : '新增广告位'} open={modalOpen} onCancel={() => setModalOpen(false)}
        onOk={() => form.submit()} okText={editing ? '保存修改' : '创建广告位'} cancelText="取消"
        confirmLoading={saving} destroyOnHidden width={500}>
        <Form form={form} layout="vertical" onFinish={submit} requiredMark={false}>
          <Form.Item name="placement" label="展示位置"
            rules={[{ required: true, message: '请选择展示位置' }]}
            extra="展示位置是媒体页面中真实存在的广告区域；启用后消费者页面会在该位置渲染广告。">
            <Select options={meta.placements} placeholder="选择广告展示在页面哪里" />
          </Form.Item>
          <Form.Item name="name" label="广告位名称"
            rules={[{ required: true, whitespace: true, message: '请输入广告位名称' }, { max: 40, message: '名称不超过 40 字' }]}>
            <Input placeholder={`例如：${meta.site === 'news' ? '首页右栏广告位' : '信息流第二条广告位'}`} maxLength={40} showCount autoComplete="off" />
          </Form.Item>
          <Form.Item name="size" label="尺寸"
            rules={[{ required: true, whitespace: true, message: '请输入尺寸' }, { max: 20, message: '尺寸不超过 20 字' }]}>
            <Input placeholder={`例如：${meta.exampleSize}`} maxLength={20} autoComplete="off" />
          </Form.Item>
          {editing && (
            <span className="c-dim" style={{ fontSize: 12 }}>平台广告位 ID：<span className="c-mono">{editing.platformSlotId}</span>（创建后不可修改）</span>
          )}
        </Form>
      </Modal>
    </div>
  )
}
