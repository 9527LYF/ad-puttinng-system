import React, { useEffect, useState } from 'react'
import { HashRouter, Routes, Route, Navigate, Outlet, useNavigate, useLocation } from 'react-router-dom'
import { Drawer, Button } from 'antd'
import {
  DashboardOutlined, TeamOutlined, SafetyCertificateOutlined, TagsOutlined,
  RocketOutlined, AccountBookOutlined, LogoutOutlined, MenuOutlined, CloseOutlined, AppstoreOutlined,
} from '@ant-design/icons'
import Login from './pages/Login'
import Overview from './pages/Overview'
import MemberAdmin from './pages/MemberAdmin'
import AdReview from './pages/AdReview'
import InterestAdmin from './pages/InterestAdmin'
import AdvertiserWorkbench from './pages/AdvertiserWorkbench'
import ProviderWorkbench from './pages/ProviderWorkbench'
import SlotAdmin from './pages/SlotAdmin'
import ProviderSlotAdmin from './pages/ProviderSlotAdmin'
import { ErrorBoundary } from './shared/components'
import api from './api'

const ROLE_LABEL = { ADMIN: '系统管理员', ADVERTISER: '广告投放商', SLOT_PROVIDER: '广告位提供者' }
const HOME = { ADMIN: '/overview', ADVERTISER: '/ads', SLOT_PROVIDER: '/slots' }

const NAV = {
  ADMIN: [
    {
      title: '概览',
      items: [{ key: '/overview', label: '数据总览', icon: DashboardOutlined }],
    },
    {
      title: '运营管理',
      items: [
        { key: '/members', label: '会员管理', icon: TeamOutlined },
        { key: '/review', label: '广告审核', icon: SafetyCertificateOutlined },
        { key: '/interests', label: '兴趣档案', icon: TagsOutlined },
        { key: '/slots', label: '广告位', icon: AppstoreOutlined },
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
    { title: '投放管理', items: [{ key: '/ads', label: '投放工作台', icon: RocketOutlined }] },
  ],
  SLOT_PROVIDER: [
    {
      title: '媒体变现',
      items: [
        { key: '/slots', label: '广告位管理', icon: AppstoreOutlined },
        { key: '/settlements', label: '结算中心', icon: AccountBookOutlined },
      ],
    },
  ],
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
  const location = useLocation()
  const [navOpen, setNavOpen] = useState(false)
  const [pendingCount, setPendingCount] = useState(null)
  const path = location.pathname || '/'
  const groups = NAV[user.role] || []
  const flatItems = groups.flatMap(group => group.items)

  // 顶栏「广告审核」待办角标：只读接口，失败时静默隐藏角标，不打扰页面主流程
  useEffect(() => {
    if (user.role !== 'ADMIN') { setPendingCount(null); return }
    let alive = true
    api.get('/admin/ads/pending').then(r => {
      if (!alive) return
      const d = r.data
      setPendingCount(Array.isArray(d) ? d.length : (typeof d?.total === 'number' ? d.total : null))
    }).catch(() => { if (alive) setPendingCount(null) })
    return () => { alive = false }
  }, [user.role, user.token, path])

  const go = (key) => { navigate(key); setNavOpen(false) }
  const logout = () => { setNavOpen(false); onLogout() }
  const avatarText = (user.username || 'U').slice(0, 1).toUpperCase()

  return (
    <div className="c-app">
      <header className="c-topbar">
        <button type="button" className="c-menu-btn" onClick={() => setNavOpen(true)} aria-label="打开导航">
          <MenuOutlined />
        </button>
        <div className="c-brand">
          <div className="c-brand-mark c-brand-mark-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></div>
          <div>
            <div className="c-brand-name">广告平台</div>
            <div className="c-brand-sub">CONSOLE</div>
          </div>
        </div>

        <nav className="c-topnav" aria-label="主导航">
          {flatItems.map(item => {
            const active = path === item.key
            return (
              <button key={item.key} type="button"
                className={`c-topnav-item${active ? ' is-active' : ''}`}
                aria-current={active ? 'page' : undefined}
                onClick={() => go(item.key)}>
                {item.label}
                {item.key === '/review' && pendingCount > 0 && <span className="c-topnav-badge">{pendingCount}</span>}
              </button>
            )
          })}
        </nav>

        <div className="c-topbar-right">
          <div className="c-topbar-user">
            <div className="c-topbar-avatar" aria-hidden="true">{avatarText}</div>
            <div className="c-topbar-usertext">
              <div className="c-topbar-username">{user.username}</div>
              <div className="c-topbar-userrole">{ROLE_LABEL[user.role] || user.role}</div>
            </div>
            <button type="button" className="c-topbar-logout" onClick={logout} aria-label="退出登录" title="退出登录">
              <LogoutOutlined />
            </button>
          </div>
        </div>
      </header>

      <main className="c-content">
        <Outlet />
      </main>

      <Drawer open={navOpen} onClose={() => setNavOpen(false)} placement="left" width={280}
        closable={false} rootClassName="c-nav-drawer" styles={{ body: { padding: 0 } }}>
        <div className="c-mobilenav">
          <div className="c-mobilenav-head">
            <div className="c-brand">
              <div className="c-brand-mark c-brand-mark-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></div>
              <div>
                <div className="c-brand-name">广告平台</div>
                <div className="c-brand-sub">CONSOLE</div>
              </div>
            </div>
            <button type="button" className="c-mobilenav-close" onClick={() => setNavOpen(false)} aria-label="关闭导航">
              <CloseOutlined />
            </button>
          </div>
          <div className="c-mobilenav-body">
            {groups.map(group => (
              <div className="c-mobilenav-group" key={group.title}>
                <div className="c-mobilenav-title">{group.title}</div>
                {group.items.map(item => {
                  const Icon = item.icon
                  const active = path === item.key
                  return (
                    <button key={item.key} type="button"
                      className={`c-mobilenav-item${active ? ' is-active' : ''}`}
                      aria-current={active ? 'page' : undefined}
                      onClick={() => go(item.key)}>
                      <Icon /><span>{item.label}</span>
                      {item.key === '/review' && pendingCount > 0 && <span className="c-mobilenav-badge">{pendingCount}</span>}
                    </button>
                  )
                })}
              </div>
            ))}
          </div>
          <div className="c-mobilenav-foot">
            <div className="c-topbar-avatar" aria-hidden="true">{avatarText}</div>
            <div className="c-mobilenav-usertext">
              <div className="c-mobilenav-username">{user.username}</div>
              <div className="c-mobilenav-userrole">{ROLE_LABEL[user.role] || user.role}</div>
            </div>
            <button type="button" className="c-mobilenav-logout" onClick={logout}>
              <LogoutOutlined />退出
            </button>
          </div>
        </div>
      </Drawer>
    </div>
  )
}

function NotFound() {
  return (
    <div className="c-notfound">
      <div className="c-kicker">ERROR 404</div>
      <h2>页面不存在</h2>
      <p>请从导航选择功能页</p>
      <Button type="primary" onClick={() => { window.location.hash = '#/' }}>返回控制台首页</Button>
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

  useEffect(() => {
    const handleUnauthorized = () => setUser(null)
    window.addEventListener('platform:unauthorized', handleUnauthorized)
    return () => window.removeEventListener('platform:unauthorized', handleUnauthorized)
  }, [])

  const login = (data) => {
    localStorage.setItem('platformToken', data.token)
    localStorage.setItem('platformRole', data.role)
    localStorage.setItem('platformUsername', data.username)
    setUser(data)
  }
  // 只清本站 key，不误伤其他子站点的消费者登录态
  const logout = () => {
    const token = localStorage.getItem('platformToken')
    // 退出请求显式带当前 token，避免清 localStorage 后拦截器取不到 token
    if (token) {
      api.post('/auth/logout', {}, { headers: { 'X-Token': token } }).catch(() => {})
    }
    ['platformToken', 'platformRole', 'platformUsername'].forEach(k => localStorage.removeItem(k))
    setUser(null)
    // 强制回到平台登录页，确保按钮立即生效
    window.location.hash = '#/login'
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
            <Route path="/slots" element={<Guard user={user} roles={['ADMIN', 'SLOT_PROVIDER']}>
              {user?.role === 'SLOT_PROVIDER' ? <ProviderSlotAdmin /> : <SlotAdmin />}
            </Guard>} />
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
