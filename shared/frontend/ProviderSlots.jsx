import React, { useEffect, useState } from 'react'
import {
  Layout, Typography, Form, Input, Button, Card, Table, Modal, Switch, App as AntdApp,
} from 'antd'
import { UserOutlined, LockOutlined, ArrowRightOutlined, PlusOutlined, EditOutlined } from '@ant-design/icons'
import axios from 'axios'
import { platformApiBase } from './IdentityLogin'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

const PROVIDER_META = {
  news: {
    ownerMemberId: '2',
    loginDemo: 'provider / 123456',
    brand: '新闻头条',
    brandSub: 'NEWS PROVIDER',
    seal: '闻',
    kicker: 'NEWSROOM · 广告位主张',
    headline: ['把版面，', '交给好广告。'],
    lead: '登录媒体主后台，创建、调整和启停新闻头条的广告位。',
    footLeft: 'THE DAILY BRIEF',
    footRight: '媒体主后台 / 广告位管理',
    portalTitle: '广告位管理',
    portalKicker: 'MEDIA PROVIDER CONSOLE',
    portalCopy: '这里管理新闻头条的广告位。新增或修改后会同步登记到广告平台，供平台校验投放归属。',
  },
  feed: {
    ownerMemberId: '3',
    loginDemo: 'provider_feed / 123456',
    brand: '微光 · 信息流',
    brandSub: 'WEIGUANG PROVIDER',
    seal: '光',
    kicker: 'WEIGUANG · 广告位主张',
    headline: ['让好内容，', '遇见好广告。'],
    lead: '登录媒体主后台，创建、调整和启停微光信息流的广告位。',
    footLeft: 'WEIGUANG FEED',
    footRight: '媒体主后台 / 广告位管理',
    portalTitle: '广告位管理',
    portalKicker: 'MEDIA PROVIDER CONSOLE',
    portalCopy: '这里管理微光信息流的广告位。新增或修改后会同步登记到广告平台，供平台校验投放归属。',
  },
}

const metaFor = (site) => PROVIDER_META[site] || PROVIDER_META.news

/** 媒体主会话：token 单独存本站 provider key，退出只清自己的 key，不影响读者 token。 */
export function useProviderSession(storageKey, site) {
  const ownerMemberId = metaFor(site).ownerMemberId
  const [token, setToken] = useState(() => localStorage.getItem(storageKey) || '')
  const [me, setMe] = useState(null)
  const [checking, setChecking] = useState(() => !!localStorage.getItem(storageKey))

  useEffect(() => {
    let alive = true
    if (!token) { setMe(null); setChecking(false); return () => { alive = false } }
    setChecking(true)
    axios.get(`${platformApiBase()}/auth/me`, { headers: { 'X-Token': token } })
      .then(r => {
        if (!alive) return
        const ok = r.data?.role === 'SLOT_PROVIDER' && String(r.data?.memberId) === ownerMemberId
        if (ok) setMe({ username: r.data.username, role: r.data.role, memberId: r.data.memberId })
        else { localStorage.removeItem(storageKey); setToken(''); setMe(null) }
      })
      .catch(e => {
        if (!alive) return
        if (e.response?.status === 401) { localStorage.removeItem(storageKey); setToken(''); setMe(null) }
      })
      .finally(() => { if (alive) setChecking(false) })
    return () => { alive = false }
  }, [token, storageKey, ownerMemberId])

  const accept = (data) => {
    if (!data?.token) return
    localStorage.setItem(storageKey, data.token)
    setToken(data.token)
    setMe({ username: data.username, role: data.role, memberId: data.memberId })
    setChecking(false)
  }
  const logout = () => {
    localStorage.removeItem(storageKey)
    setToken(''); setMe(null); setChecking(false)
  }
  return { token, me, checking, accept, logout }
}

/** 独立媒体主登录页：用平台 SLOT_PROVIDER 账号登录，只接受本站所属媒体会员的账号。 */
export function ProviderLoginPage({ site, onSuccess, onConsumer }) {
  const meta = metaFor(site)
  const { message } = AntdApp.useApp()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [form] = Form.useForm()

  const submit = async (values) => {
    setBusy(true)
    setError('')
    try {
      const r = await axios.post(`${platformApiBase()}/auth/login`, {
        username: (values.username || '').trim(),
        password: values.password || '',
      })
      if (r.data?.token && r.data?.role === 'SLOT_PROVIDER' && String(r.data?.memberId) === meta.ownerMemberId) {
        message.success('登录成功，正在进入广告位管理')
        onSuccess?.(r.data)
      } else {
        setError('该账号不是本媒体的广告位提供者账号')
      }
    } catch (e) {
      setError(e.response?.data?.error || '连接平台失败，请稍后重试')
    } finally { setBusy(false) }
  }

  return (
    <div className={`idp idp-${site} provider-login`}>
      <aside className="idp-visual">
        <div className="idp-brand">
          <span className="idp-brand-seal" aria-hidden="true">{meta.seal}</span>
          <div>
            <div className="idp-brand-name">{meta.brand}</div>
            <div className="idp-brand-sub">{meta.brandSub}</div>
          </div>
        </div>
        <div className="idp-showcase">
          <div className="idp-kicker">{meta.kicker}</div>
          <h1>{meta.headline[0]}<br /><em>{meta.headline[1]}</em></h1>
          <p className="idp-lead">{meta.lead}</p>
        </div>
        <div className="idp-foot"><span>{meta.footLeft}</span><span>{meta.footRight}</span></div>
      </aside>

      <main className="idp-main">
        <div className="idp-card">
          <div className="idp-eyebrow">MEDIA PROVIDER SIGN IN</div>
          <h2>媒体主登录</h2>
          <p className="idp-desc">使用平台分配的广告位提供者账号进入后台。</p>
          <Form form={form} layout="vertical" requiredMark={false} onFinish={submit}
            onValuesChange={() => { if (error) setError('') }}>
            <Form.Item label="媒体主账号" name="username" rules={[{ required: true, whitespace: true, message: '请输入媒体主账号' }]}>
              <Input size="large" prefix={<UserOutlined />} placeholder="请输入媒体主账号" autoComplete="username" />
            </Form.Item>
            <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password size="large" prefix={<LockOutlined />} placeholder="请输入密码" autoComplete="current-password" />
            </Form.Item>
            {error && <div className="idp-error" role="alert">{error}</div>}
            <Button type="primary" size="large" htmlType="submit" block loading={busy} className="idp-submit">
              进入广告位管理<ArrowRightOutlined />
            </Button>
          </Form>

          <button type="button" className="idp-merchant provider-switch" onClick={onConsumer}>
            我是读者，前往读者登录<ArrowRightOutlined />
          </button>
          <div className="idp-helper">演示媒体主账号：{meta.loginDemo}</div>
        </div>
        <div className="idp-copy">{meta.brand} · 媒体主后台 · 广告位管理</div>
      </main>
    </div>
  )
}

function fmtDateTime(v) {
  if (!v) return '—'
  const d = new Date(v)
  return isNaN(d.getTime()) ? String(v) : d.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  })
}

/** 广告位管理工作台：列表、新增、编辑、启停；所有写操作经媒体后端同步平台登记。 */
export function ProviderSlotsPanel({ site, token, username, onLogout }) {
  const meta = metaFor(site)
  const { message } = AntdApp.useApp()
  const [slots, setSlots] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [togglingId, setTogglingId] = useState(null)
  const [form] = Form.useForm()
  const headers = { 'X-Token': token }

  const load = () => {
    setLoading(true); setError(null)
    axios.get('api/provider/slots', { headers })
      .then(r => setSlots(Array.isArray(r.data) ? r.data : []))
      .catch(e => {
        if (e.response?.status === 401) {
          message.warning(e.response?.data?.error || '登录已失效，请重新登录')
          onLogout?.()
        } else {
          setError(e.response?.data?.error || '加载广告位失败，请稍后重试')
        }
      })
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [token])

  const openCreate = () => { setEditing(null); form.resetFields(); setModalOpen(true) }
  const openEdit = (row) => { setEditing(row); form.setFieldsValue({ name: row.name, size: row.size }); setModalOpen(true) }

  const submit = (values) => {
    setSaving(true)
    const payload = { name: (values.name || '').trim(), size: (values.size || '').trim() }
    const req = editing
      ? axios.put(`api/provider/slots/${editing.id}`, { ...payload, enabled: editing.enabled !== false }, { headers })
      : axios.post('api/provider/slots', payload, { headers })
    req
      .then(() => {
        message.success(editing ? '广告位已更新并同步到平台' : '广告位已创建并同步到平台')
        setModalOpen(false); setEditing(null); form.resetFields(); load()
      })
      .catch(e => {
        if (e.response?.status === 401) { message.warning('登录已失效，请重新登录'); onLogout?.() }
        else message.error(e.response?.data?.error || '保存失败，请稍后重试')
      })
      .finally(() => setSaving(false))
  }

  const toggleEnabled = (row, checked) => {
    setTogglingId(row.id)
    axios.put(`api/provider/slots/${row.id}`, { name: row.name, size: row.size, enabled: checked }, { headers })
      .then(() => { message.success(checked ? '广告位已启用并同步到平台' : '广告位已停用并同步到平台'); load() })
      .catch(e => {
        if (e.response?.status === 401) { message.warning('登录已失效，请重新登录'); onLogout?.() }
        else message.error(e.response?.data?.error || '操作失败，请稍后重试')
      })
      .finally(() => setTogglingId(null))
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 56, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '广告位名称', dataIndex: 'name', render: v => <span className="c-strong">{v}</span> },
    { title: '尺寸', dataIndex: 'size', width: 96 },
    { title: '平台广告位 ID', dataIndex: 'platformSlotId', width: 176, render: v => <span className="c-mono" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{v || '—'}</span> },
    {
      title: '状态', dataIndex: 'enabled', width: 100,
      render: (enabled, row) => (
        <Switch checked={enabled !== false} checkedChildren="启用" unCheckedChildren="停用"
          loading={togglingId === row.id} onChange={checked => toggleEnabled(row, checked)} />
      ),
    },
    { title: '更新时间', dataIndex: 'updatedAt', width: 148, render: v => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtDateTime(v)}</span> },
    {
      title: '操作', width: 82, align: 'right',
      render: (_, row) => <Button type="link" size="small" icon={<EditOutlined />} onClick={() => openEdit(row)}>编辑</Button>,
    },
  ]

  const enabledCount = slots.filter(s => s.enabled !== false).length

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">{meta.brand}</span>
        <span className="spacer" />
        <div className="site-user">
          <span className="site-user-dot" aria-hidden="true" />
          <span className="site-user-name">{username}</span>
          <span className="site-user-uid">广告位提供者</span>
          <Button size="small" onClick={onLogout}>退出</Button>
        </div>
      </Header>
      <Content className="site-content">
        <div className="provider-slots">
          <div className="provider-slots-head">
            <div>
              <div className="provider-slots-kicker">{meta.portalKicker}</div>
              <Title level={2} className="provider-slots-title">{meta.portalTitle}</Title>
              <Paragraph type="secondary" className="provider-slots-desc">{meta.portalCopy}</Paragraph>
            </div>
            <Button type="primary" size="large" icon={<PlusOutlined />} onClick={openCreate}>新增广告位</Button>
          </div>
          <Card className="provider-slots-card">
            <div className="provider-slots-summary">
              <Text type="secondary">共 {slots.length} 个广告位 · 启用 {enabledCount} 个</Text>
              <Text type="secondary">停用后消费者端不再请求该广告位；历史投放数据保留。</Text>
            </div>
            {error
              ? <div className="provider-slots-error">{error} <Button size="small" onClick={load}>重试</Button></div>
              : <Table rowKey="id" dataSource={slots} columns={columns} loading={loading}
                  pagination={false} scroll={{ x: 720 }}
                  locale={{ emptyText: '还没有广告位，点击右上角「新增广告位」创建' }} />}
          </Card>
        </div>
      </Content>

      <Modal title={editing ? '编辑广告位' : '新增广告位'} open={modalOpen} onCancel={() => setModalOpen(false)}
        onOk={() => form.submit()} okText={editing ? '保存修改' : '创建广告位'} cancelText="取消"
        confirmLoading={saving} destroyOnHidden width={500}>
        <Form form={form} layout="vertical" onFinish={submit} requiredMark={false}>
          <Form.Item name="name" label="广告位名称"
            rules={[{ required: true, whitespace: true, message: '请输入广告位名称' }, { max: 40, message: '名称不超过 40 字' }]}>
            <Input placeholder={site === 'news' ? '例如：首页右栏广告位' : '例如：信息流第二条广告位'} maxLength={40} showCount />
          </Form.Item>
          <Form.Item name="size" label="尺寸"
            rules={[{ required: true, whitespace: true, message: '请输入尺寸' }, { max: 20, message: '尺寸不超过 20 字' }]}>
            <Input placeholder={site === 'news' ? '例如：300x250' : '例如：feed-native'} maxLength={20} />
          </Form.Item>
          {editing && (
            <Text type="secondary">平台广告位 ID：<span className="c-mono">{editing.platformSlotId}</span>（创建后不可修改）</Text>
          )}
        </Form>
      </Modal>
    </Layout>
  )
}
