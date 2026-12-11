import React, { useEffect, useState } from 'react'
import { Layout, Menu, Typography, Card, Table, Button, Tag, Form, Input, InputNumber, message, Space, Descriptions } from 'antd'
import api from './api'

const { Header, Sider, Content } = Layout
const { Title, Paragraph } = Typography

function Login({ onLogin }) {
  const [username, setUsername] = useState('admin')
  const [password, setPassword] = useState('123456')
  const submit = () => {
    api.post('/auth/login', { username, password }).then(r => {
      localStorage.setItem('platformToken', r.data.token)
      localStorage.setItem('platformRole', r.data.role)
      message.success('登录成功')
      onLogin(r.data)
    }).catch(() => message.error('登录失败'))
  }
  return (
    <div style={{ maxWidth: 400, margin: '80px auto' }}>
      <Card title="广告平台登录">
        <Form layout="vertical" onFinish={submit}>
          <Form.Item label="账号"><Input value={username} onChange={e => setUsername(e.target.value)} /></Form.Item>
          <Form.Item label="密码"><Input.Password value={password} onChange={e => setPassword(e.target.value)} /></Form.Item>
          <Button type="primary" htmlType="submit" block>登录</Button>
          <Paragraph style={{ marginTop: 12 }}>
            演示账号：admin / advertiser / provider，密码均为 123456
          </Paragraph>
        </Form>
      </Card>
    </div>
  )
}

function MemberAdmin() {
  const [members, setMembers] = useState([])
  const load = () => api.get('/admin/members').then(r => setMembers(r.data)).catch(() => {})
  useEffect(() => { load() }, [])
  const columns = [
    { title: 'ID', dataIndex: 'id' },
    { title: '名称', dataIndex: 'name' },
    { title: '类型', dataIndex: 'type', render: t => <Tag color={t === 'ECOMMERCE' ? 'blue' : 'green'}>{t}</Tag> },
    { title: 'API Key', dataIndex: 'apiKey' },
  ]
  return <Card title="会员管理（电商与媒体）"><Table rowKey="id" dataSource={members} columns={columns} pagination={false} /></Card>
}

function AdReview() {
  const [ads, setAds] = useState([])
  const load = () => api.get('/admin/ads/all').then(r => setAds(r.data)).catch(() => {})
  useEffect(() => { load() }, [])
  const review = (id, approve, reason) => {
    api.post(`/admin/ads/${id}/review`, { approve, reason }).then(() => { message.success('已处理'); load() }).catch(() => message.error('失败'))
  }
  const columns = [
    { title: 'ID', dataIndex: 'id' },
    { title: '广告标题', dataIndex: 'title' },
    { title: '定向标签', dataIndex: 'targetTags' },
    { title: '预算', dataIndex: 'budget' },
    { title: '状态', dataIndex: 'status', render: s => <Tag color={s === 'APPROVED' ? 'green' : s === 'REJECTED' ? 'red' : 'orange'}>{s}</Tag> },
    { title: '拒绝原因', dataIndex: 'rejectReason' },
    { title: '操作', render: (_, r) => r.status === 'PENDING' ? (
      <Space>
        <Button type="primary" size="small" onClick={() => review(r.id, true)}>通过</Button>
        <Button danger size="small" onClick={() => { const reason = prompt('拒绝原因', '素材不符合规范'); if (reason) review(r.id, false, reason) }}>拒绝</Button>
      </Space>
    ) : null },
  ]
  return <Card title="广告审核"><Table rowKey="id" dataSource={ads} columns={columns} pagination={false} /></Card>
}

function InterestAdmin() {
  const [uid, setUid] = useState('U001')
  const [interests, setInterests] = useState([])
  const load = () => api.get(`/admin/users/${uid}/interests`).then(r => setInterests(r.data)).catch(() => {})
  useEffect(() => { load() }, [uid])
  const setWeight = (tag, weight) => api.post(`/admin/users/${uid}/interests`, { tag, weight }).then(() => { message.success('已更新'); load() })
  const columns = [
    { title: '标签', dataIndex: 'tag' },
    { title: '权重', dataIndex: 'weight', render: (w, r) => <InputNumber defaultValue={w} onBlur={e => setWeight(r.tag, Number(e.target.value))} /> },
    { title: '更新时间', dataIndex: 'updatedAt' },
  ]
  return <Card title="用户兴趣档案">
    <Space style={{ marginBottom: 12 }}>用户 UID <Input value={uid} onChange={e => setUid(e.target.value)} /></Space>
    <Table rowKey="id" dataSource={interests} columns={columns} pagination={false} />
  </Card>
}

function AdminWorkbench() {
  const [tab, setTab] = useState('members')
  return <>
    <Menu mode="horizontal" selectedKeys={[tab]} onClick={e => setTab(e.key)} items={[
      { key: 'members', label: '会员管理' }, { key: 'ads', label: '广告审核' }, { key: 'interests', label: '兴趣档案' },
    ]} />
    <div style={{ marginTop: 16 }}>
      {tab === 'members' && <MemberAdmin />}
      {tab === 'ads' && <AdReview />}
      {tab === 'interests' && <InterestAdmin />}
    </div>
  </>
}

function AdvertiserWorkbench() {
  const [ads, setAds] = useState([])
  const load = () => api.get('/advertiser/ads').then(r => setAds(r.data)).catch(() => {})
  useEffect(() => { load() }, [])
  const columns = [
    { title: 'ID', dataIndex: 'id' },
    { title: '标题', dataIndex: 'title' },
    { title: '计费', dataIndex: 'billingType' },
    { title: '预算', dataIndex: 'budget' },
    { title: '状态', dataIndex: 'status', render: s => <Tag color={s === 'APPROVED' ? 'green' : s === 'REJECTED' ? 'red' : 'orange'}>{s}</Tag> },
    { title: '拒绝原因', dataIndex: 'rejectReason' },
  ]
  return <Card title="我的投放">
    <Table rowKey="id" dataSource={ads} columns={columns} pagination={false} />
    <Paragraph style={{ marginTop: 12 }}>广告请从电商站「我的广告」页面创建并提交。</Paragraph>
  </Card>
}

function ProviderWorkbench() {
  return <Card title="广告位提供者">
    <Descriptions column={1} items={[
      { key: '1', label: '所属媒体', children: '新闻头条 / 微光信息流' },
      { key: '2', label: '说明', children: '媒体站通过后端代理携带 uid 请求广告，曝光与点击由媒体站上报平台结算。' },
    ]} />
  </Card>
}

export default function App() {
  const [user, setUser] = useState(() => {
    const token = localStorage.getItem('platformToken')
    const role = localStorage.getItem('platformRole')
    return token ? { token, role } : null
  })
  if (!user) return <Login onLogin={setUser} />
  const logout = () => { localStorage.clear(); setUser(null) }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">广告平台 · {user.role}</span>
        <span className="spacer" />
        <Button type="text" style={{ color: '#fff' }} onClick={logout}>退出</Button>
      </Header>
      <Content className="site-content">
        <Title level={3}>管理平台</Title>
        {user.role === 'ADMIN' && <AdminWorkbench />}
        {user.role === 'ADVERTISER' && <AdvertiserWorkbench />}
        {user.role === 'SLOT_PROVIDER' && <ProviderWorkbench />}
      </Content>
    </Layout>
  )
}
