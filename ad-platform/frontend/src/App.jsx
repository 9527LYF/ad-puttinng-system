import React, { useState } from 'react'
import { HashRouter, Routes, Route, Navigate, Outlet, useNavigate } from 'react-router-dom'
import { Layout, Button, Space, Typography, Menu } from 'antd'
import Login from './pages/Login'
import MemberAdmin from './pages/MemberAdmin'
import AdReview from './pages/AdReview'
import InterestAdmin from './pages/InterestAdmin'
import AdvertiserWorkbench from './pages/AdvertiserWorkbench'
import ProviderWorkbench from './pages/ProviderWorkbench'
import { ErrorBoundary } from './shared/components'

const { Header, Content } = Layout
const { Title, Text } = Typography

const HOME = { ADMIN: '/members', ADVERTISER: '/ads', SLOT_PROVIDER: '/settlements' }
const NAV = {
  ADMIN: [
    { key: '/members', label: '会员管理' },
    { key: '/review', label: '广告审核' },
    { key: '/interests', label: '兴趣档案' },
  ],
  ADVERTISER: [{ key: '/ads', label: '我的投放' }],
  SLOT_PROVIDER: [{ key: '/settlements', label: '收益结算' }],
}

function Guard({ user, roles, children }) {
  if (!user) return <Navigate to="/login" replace />
  if (roles && !roles.includes(user.role)) return <Navigate to={HOME[user?.role] || '/login'} replace />
  return children
}

function HomeRedirect({ user }) {
  if (!user) return <Navigate to="/login" replace />
  return <Navigate to={HOME[user?.role] || '/login'} replace />
}

function Shell({ user, onLogout }) {
  const navigate = useNavigate()
  const nav = NAV[user.role] || []
  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">广告平台 · {user.role}</span>
        {nav.length > 0 && (
          <Menu theme="dark" mode="horizontal" selectedKeys={[window.location.hash.replace(/^#/, '').split('?')[0]]}
            onClick={e => navigate(e.key)} items={nav}
            style={{ background: 'transparent', marginLeft: 24 }} />
        )}
        <span className="spacer" />
        <Space>
          <Text className="header-text-white">{user.username}</Text>
          <Button type="text" className="header-text-white" onClick={onLogout}>退出</Button>
        </Space>
      </Header>
      <Content className="site-content">
        <Outlet />
      </Content>
    </Layout>
  )
}

function NotFound() {
  return <div style={{ textAlign: 'center', padding: 64 }}>
    <Title level={3}>404 · 页面不存在</Title>
    <Text type="secondary">请从顶部导航选择功能页</Text>
  </div>
}

export default function App() {
  const [user, setUser] = useState(() => {
    const token = localStorage.getItem('platformToken')
    const role = localStorage.getItem('platformRole')
    const username = localStorage.getItem('platformUsername')
    return token ? { token, role, username } : null
  })

  const login = (data) => {
    localStorage.setItem('platformToken', data.token)
    localStorage.setItem('platformRole', data.role)
    localStorage.setItem('platformUsername', data.username)
    setUser(data)
  }
  // 只清本站 key，不误伤其他子域名的消费者登录态
  const logout = () => {
    ['platformToken', 'platformRole', 'platformUsername'].forEach(k => localStorage.removeItem(k))
    setUser(null)
  }

  return (
    <ErrorBoundary>
      <HashRouter>
        <Routes>
          <Route path="/login" element={user ? <Navigate to={HOME[user?.role] || '/'} replace /> : <Login onLogin={login} />} />
          <Route element={user ? <Shell user={user} onLogout={logout} /> : <Navigate to="/login" replace />}>
            <Route path="/members" element={<Guard user={user} roles={['ADMIN']}><MemberAdmin /></Guard>} />
            <Route path="/review" element={<Guard user={user} roles={['ADMIN']}><AdReview /></Guard>} />
            <Route path="/interests" element={<Guard user={user} roles={['ADMIN']}><InterestAdmin /></Guard>} />
            <Route path="/ads" element={<Guard user={user} roles={['ADVERTISER', 'ADMIN']}><AdvertiserWorkbench /></Guard>} />
            <Route path="/settlements" element={<Guard user={user} roles={['SLOT_PROVIDER', 'ADMIN']}><ProviderWorkbench /></Guard>} />
            <Route path="/" element={<HomeRedirect user={user} />} />
            <Route path="*" element={<NotFound />} />
          </Route>
        </Routes>
      </HashRouter>
    </ErrorBoundary>
  )
}
