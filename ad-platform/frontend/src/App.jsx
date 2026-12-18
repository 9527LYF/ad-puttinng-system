import React, { useState } from 'react'
import { HashRouter, Routes, Route, Navigate, Outlet, useNavigate, useLocation } from 'react-router-dom'
import { Drawer, Button, Typography } from 'antd'
import {
  DashboardOutlined, TeamOutlined, SafetyCertificateOutlined, TagsOutlined,
  RocketOutlined, AccountBookOutlined, LogoutOutlined, MenuOutlined,
} from '@ant-design/icons'
import Login from './pages/Login'
import Overview from './pages/Overview'
import MemberAdmin from './pages/MemberAdmin'
import AdReview from './pages/AdReview'
import InterestAdmin from './pages/InterestAdmin'
import AdvertiserWorkbench from './pages/AdvertiserWorkbench'
import ProviderWorkbench from './pages/ProviderWorkbench'
import { ErrorBoundary } from './shared/components'

const { Title, Text } = Typography

const ROLE_LABEL = { ADMIN: '系统管理员', ADVERTISER: '广告投放商', SLOT_PROVIDER: '广告位提供者' }
const HOME = { ADMIN: '/overview', ADVERTISER: '/ads', SLOT_PROVIDER: '/settlements' }

const NAV = {
  ADMIN: [
    {
      title: '总览',
      items: [{ key: '/overview', label: '数据总览', icon: DashboardOutlined }],
    },
    {
      title: '运营管理',
      items: [
        { key: '/members', label: '会员管理', icon: TeamOutlined },
        { key: '/review', label: '广告审核', icon: SafetyCertificateOutlined },
        { key: '/interests', label: '兴趣档案', icon: TagsOutlined },
      ],
    },
    {
      title: '业务视图',
      items: [
        { key: '/ads', label: '投放工作台', icon: RocketOutlined },
        { key: '/settlements', label: '结算中心', icon: AccountBookOutlined },
      ],
    },
  ],
  ADVERTISER: [
    { title: '投放管理', items: [{ key: '/ads', label: '我的投放', icon: RocketOutlined }] },
  ],
  SLOT_PROVIDER: [
    { title: '媒体变现', items: [{ key: '/settlements', label: '收益结算', icon: AccountBookOutlined }] },
  ],
}

const PAGE_META = {
  '/overview': { crumb: '数据总览' },
  '/members': { crumb: '运营管理 / 会员管理' },
  '/review': { crumb: '运营管理 / 广告审核' },
  '/interests': { crumb: '运营管理 / 兴趣档案' },
  '/ads': { crumb: '业务视图 / 投放工作台' },
  '/settlements': { crumb: '业务视图 / 结算中心' },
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

function SideNav({ user, path, onNavigate, onLogout }) {
  const groups = NAV[user.role] || []
  return (
    <div className="c-sidebar">
      <div className="c-brand">
        <div className="c-brand-mark" aria-hidden="true">A</div>
        <div>
          <div className="c-brand-name">广告平台</div>
          <div className="c-brand-sub">AD OPS CONSOLE</div>
        </div>
      </div>

      <nav className="c-nav" aria-label="主导航">
        {groups.map(group => (
          <div key={group.title}>
            <div className="c-nav-group-title">{group.title}</div>
            <div className="c-nav-list">
              {group.items.map(item => {
                const Icon = item.icon
                const active = path === item.key
                return (
                  <button key={item.key} type="button"
                    className={`c-nav-item${active ? ' is-active' : ''}`}
                    aria-current={active ? 'page' : undefined}
                    onClick={() => onNavigate(item.key)}>
                    <Icon /><span>{item.label}</span>
                  </button>
                )
              })}
            </div>
          </div>
        ))}
      </nav>

      <div className="c-side-foot">
        <div className="c-side-user">
          <div className="c-user-avatar">{user.username?.[0] || 'U'}</div>
          <div className="c-user-meta">
            <div className="c-user-name">{user.username}</div>
            <div className="c-user-role">{ROLE_LABEL[user.role] || user.role}</div>
          </div>
          <button type="button" className="c-icon-btn" onClick={onLogout} aria-label="退出登录" title="退出登录">
            <LogoutOutlined />
          </button>
        </div>
      </div>
    </div>
  )
}

function Shell({ user, onLogout }) {
  const navigate = useNavigate()
  const location = useLocation()
  const [navOpen, setNavOpen] = useState(false)
  const path = location.pathname || '/'
  const meta = PAGE_META[path] || { crumb: '控制台' }
  const go = (key) => { navigate(key); setNavOpen(false) }

  return (
    <div className="c-shell">
      <SideNav user={user} path={path} onNavigate={go} onLogout={onLogout} />
      <div className="c-main">
        <header className="c-topbar">
          <button type="button" className="c-icon-btn c-menu-btn" onClick={() => setNavOpen(true)} aria-label="打开导航">
            <MenuOutlined />
          </button>
          <div className="c-topbar-crumb">
            <span className="c-crumb-root">控制台</span>
            <span className="c-crumb-sep">/</span>
            <span className="c-crumb-cur">{meta.crumb}</span>
          </div>
          <div className="c-topbar-right">
            <span className="c-live"><i className="c-live-dot" aria-hidden="true" />LIVE DATA</span>
            <span className="c-topbar-user">{user.username} · {ROLE_LABEL[user.role] || user.role}</span>
          </div>
        </header>
        <main className="c-content">
          <Outlet />
        </main>
      </div>

      <Drawer open={navOpen} onClose={() => setNavOpen(false)} placement="left" width={272}
        closable={false} rootClassName="c-nav-drawer" styles={{ body: { padding: 0 } }}>
        <SideNav user={user} path={path} onNavigate={go} onLogout={onLogout} />
      </Drawer>
    </div>
  )
}

function NotFound() {
  return (
    <div style={{ textAlign: 'center', padding: '72px 16px' }}>
      <div className="c-kicker" style={{ justifyContent: 'center' }}>ERROR 404</div>
      <Title level={3} style={{ marginTop: 0 }}>页面不存在</Title>
      <Text type="secondary">请从左侧导航选择功能页</Text>
      <div style={{ marginTop: 18 }}>
        <Button type="primary" onClick={() => { window.location.hash = '#/' }}>返回控制台首页</Button>
      </div>
    </div>
  )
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
            <Route path="/overview" element={<Guard user={user} roles={['ADMIN']}><Overview /></Guard>} />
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
