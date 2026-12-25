import React, { useState, useEffect, useCallback, useRef } from 'react'
import { Button, Modal, Input, Space, Typography, Card, Form, Spin, Select, App as AntdApp } from 'antd'
import { UserOutlined, LockOutlined, ArrowRightOutlined, HeartOutlined, CommentOutlined, RetweetOutlined } from '@ant-design/icons'
import axios from 'axios'

const { Text, Paragraph } = Typography

/** 平台身份中心 API 根：走 nginx 时用 /platform 前缀（同域），直连端口时用 8082 */
export const platformApiBase = () => {
  const { protocol, hostname, port } = window.location
  // 本地直连端口（如 localhost:8081）
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8082/api`
  // 线上子域名部署：shop.example.com -> platform.example.com（把首段替换为 platform）
  const parts = hostname.split('.')
  if (parts.length >= 3 && parts[0] !== 'platform') return `${protocol}//platform.${parts.slice(1).join('.')}/api`
  // 本地 nginx 路径模式（localhost/xxx）或平台站自身
  if (parts[0] === 'platform') return `${protocol}//${hostname}/api`
  return `${protocol}//${hostname}/platform/api`
}

export const getToken = (key) => localStorage.getItem(key) || ''

/** 登录/注册入口。登录后签发带签名的 token，跨站请求携带它即可被平台识别为同一用户。 */
export default function IdentityLogin({ storageKey, onTokenChange, onIdentity }) {
  const { message } = AntdApp.useApp()
  const [open, setOpen] = useState(false)
  const [mode, setMode] = useState('login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [me, setMe] = useState(null)
  const token = getToken(storageKey)

  // 挂载时用已有 token 恢复登录态（刷新页面后仍知道当前账号）
  useEffect(() => {
    if (token) {
      axios.get(`${platformApiBase()}/identity/me`, { headers: { 'X-Token': token } })
        .then(r => { if (r.data.ok) { setMe(r.data); onIdentity && onIdentity(r.data) } })
        .catch(() => {})
    }
  }, [])

  const submit = async () => {
    if (!username || !password) { message.warning('请输入账号和密码'); return }
    setBusy(true)
    try {
      const r = await axios.post(`${platformApiBase()}/identity/${mode}`, { username, password })
      if (r.data.ok && r.data.token) {
        localStorage.setItem(storageKey, r.data.token)
        message.success(mode === 'login' ? '登录成功，跨站身份已打通' : '注册成功，已自动登录')
        setOpen(false)
        const info = { uid: r.data.uid, username: r.data.username }
        setMe(info)
        onIdentity && onIdentity(info)
        onTokenChange && onTokenChange(r.data.token)
      } else {
        message.error(r.data.error || '操作失败')
      }
    } catch (e) {
      message.error(e.response?.data?.error || '连接身份中心失败，请确认平台已启动')
    } finally { setBusy(false) }
  }

  const logout = () => {
    axios.post(`${platformApiBase()}/identity/logout`, { token }, { headers: { 'X-Token': token } }).catch(() => {})
    localStorage.removeItem(storageKey)
    setMe(null)
    message.success('已退出登录')
    onIdentity && onIdentity(null)
    onTokenChange && onTokenChange('')
  }

  return <>
    {token
      ? <Space>
          <Text className="identity-ok">● {me?.username || '已登录'}</Text>
          <Button size="small" onClick={logout}>退出</Button>
        </Space>
      : <Button size="small" type="primary" onClick={() => setOpen(true)}>登录/注册</Button>}
    <Modal open={open} onCancel={() => setOpen(false)} footer={null} title="消费者身份中心" width={420}>
      <Paragraph type="secondary">登录后平台签发签名身份，浏览和媒体站广告请求自动识别为同一用户，无需手填 uid。</Paragraph>
      <Space direction="vertical" style={{ width: '100%' }} size="middle">
        <Input placeholder="账号" value={username} onChange={e => setUsername(e.target.value)} />
        <Input.Password placeholder="密码" value={password} onChange={e => setPassword(e.target.value)} onPressEnter={submit} />
        <Space>
          <Button type="primary" loading={busy} onClick={submit}>{mode === 'login' ? '登录' : '注册'}</Button>
          <Button type="link" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? '没有账号？去注册' : '已有账号？去登录'}
          </Button>
        </Space>
      </Space>
    </Modal>
  </>
}

/** 未登录时的引导卡片：提示用户先登录再操作 */
export function LoginPrompt({ feature }) {
  return (
    <Card style={{ maxWidth: 520, margin: '80px auto', textAlign: 'center' }}>
      <div style={{ fontSize: 40, marginBottom: 16 }}>🔒</div>
      <Typography.Title level={4}>请先登录</Typography.Title>
      <Paragraph type="secondary">
        浏览「{feature}」需要先登录账号，登录后平台才能识别你的身份并记录兴趣、推荐相关广告。
      </Paragraph>
      <Text type="secondary">请点击页面右上角的「登录 / 注册」</Text>
    </Card>
  )
}

/* ============================================================================
   消费者三站（电商 / 新闻 / 信息流）统一登录页 + 会话钩子
   ----------------------------------------------------------------------------
   - 身份接口与 platformApiBase() 完全沿用原有约定；token 决定 uid，页面不提供手填 uid。
   - IdentityLoginPage 只负责账号 / 密码（登录或注册），成功后通过 onSuccess 交回 token；
     useIdentitySession 负责写入本站 key（shop_token / news_token / feed_token）并恢复登录态。
   - 视觉由 body[data-site="..."] 作用域下的 idp-* 样式定义（shared/site-styles.css）。
   ============================================================================ */

/**
 * 站内会话：用本站 localStorage key 保存 token，挂载 / 刷新时调 /identity/me 恢复登录态。
 * 无效或过期的 token（401）会被清掉并回到登录页；网络抖动时保留 token 但停在登录页。
 */
export function useIdentitySession(storageKey) {
  const [token, setToken] = useState(() => getToken(storageKey))
  const [me, setMe] = useState(null)
  const [checking, setChecking] = useState(() => !!getToken(storageKey))
  const verifiedTokenRef = useRef('')

  useEffect(() => {
    if (!token) { setMe(null); setChecking(false); return undefined }
    if (verifiedTokenRef.current === token) { setChecking(false); return undefined }
    let alive = true
    setChecking(true)
    axios.get(`${platformApiBase()}/identity/me`, { headers: { 'X-Token': token } })
      .then(r => {
        if (!alive) return
        if (r.data?.ok) {
          verifiedTokenRef.current = token
          setMe({ uid: r.data.uid, username: r.data.username })
        } else {
          localStorage.removeItem(storageKey)
          setToken('')
          setMe(null)
        }
      })
      .catch(e => {
        if (!alive) return
        if (e.response?.status === 401) {
          localStorage.removeItem(storageKey)
          setToken('')
          setMe(null)
        }
      })
      .finally(() => { if (alive) setChecking(false) })
    return () => { alive = false }
  }, [token, storageKey])

  const acceptSession = useCallback((data) => {
    if (!data?.token) return false
    localStorage.setItem(storageKey, data.token)
    verifiedTokenRef.current = data.token
    setToken(data.token)
    setMe({ uid: data.uid, username: data.username })
    setChecking(false)
    return true
  }, [storageKey])

  const logout = useCallback(() => {
    const currentToken = getToken(storageKey)
    if (currentToken) {
      axios.post(`${platformApiBase()}/identity/logout`, { token: currentToken },
        { headers: { 'X-Token': currentToken } }).catch(() => {})
    }
    localStorage.removeItem(storageKey)
    verifiedTokenRef.current = ''
    setToken('')
    setMe(null)
    setChecking(false)
  }, [storageKey])

  return { token, me, checking, acceptSession, logout }
}

/** 有 token 但仍在向身份中心确认时的占位屏，避免登录页闪现 */
export function IdentityLoginLoading({ site }) {
  return (
    <div className={`idp-loading idp-loading-${site}`} role="status" aria-live="polite">
      <Spin size="large" />
      <p>正在确认登录状态…</p>
    </div>
  )
}

const IDP_COPY = {
  ecommerce: {
    brand: '精选商城', brandSub: 'CURATED GOODS', seal: '精',
    loginEyebrow: 'MEMBER ACCESS', registerEyebrow: 'JOIN THE EDIT',
    loginTitle: '欢迎回来', registerTitle: '加入精选会员',
    loginDesc: '登录后，继续慢慢挑你喜欢的好物。',
    registerDesc: '创建平台消费者账号，把喜欢的风格慢慢收进生活。',
    submitLogin: '进入精选商城', submitRegister: '创建会员账号',
    helper: '账号由平台身份中心签发，登录后自动识别你的 uid，无需手填。',
    copyright: '精选商城 · 认真挑选每一件好物',
  },
  news: {
    brand: '新闻头条', brandSub: 'THE DAILY BRIEF', seal: '闻',
    loginEyebrow: 'SUBSCRIBER ACCESS', registerEyebrow: 'NEW READER',
    loginTitle: '读者登录', registerTitle: '新读者登记',
    loginDesc: '登录后，继续今天的阅读。',
    registerDesc: '登记成为读者，让新闻更贴近你的兴趣。',
    submitLogin: '开始阅读', submitRegister: '成为读者',
    helper: '账号由平台身份中心签发，登录后自动识别你的 uid，无需手填。',
    copyright: '新闻头条 · THE DAILY BRIEF',
  },
  feed: {
    brand: '微光 · 信息流', brandSub: 'WEIGUANG FEED', seal: '光',
    loginEyebrow: 'WELCOME BACK', registerEyebrow: 'JOIN WEIGUANG',
    loginTitle: '欢迎来到微光', registerTitle: '加入微光',
    loginDesc: '登录后，发现更多与你同频的内容。',
    registerDesc: '创建平台消费者账号，分享此刻，也发现同好。',
    submitLogin: '进入微光', submitRegister: '加入微光',
    helper: '账号由平台身份中心签发，登录后自动识别你的 uid，无需手填。',
    copyright: '微光 · 让内容更懂你',
  },
}

function IdentityBrand({ site }) {
  const c = IDP_COPY[site] || IDP_COPY.ecommerce
  return (
    <div className="idp-brand">
      <span className="idp-brand-seal idp-brand-seal-icon" aria-hidden="true">
        <img src="./favicon.svg" alt="" />
      </span>
      <div>
        <div className="idp-brand-name">{c.brand}</div>
        <div className="idp-brand-sub">{c.brandSub}</div>
      </div>
    </div>
  )
}

/** 左侧品牌宣言区：三站共用骨架，内容与装饰各自定制 */
function IdentityShowcase({ site }) {
  if (site === 'news') {
    const today = new Date().toLocaleDateString('zh-CN', {
      year: 'numeric', month: 'long', day: 'numeric', weekday: 'long',
    })
    return (
      <>
        <div className="news-login-top">
          <span>今日刊 · {today}</span>
          <span>第 01 版 · 今日要闻</span>
        </div>
        <div className="idp-showcase">
          <div className="idp-kicker">LEAD STORY · 今日头条</div>
          <h1>每天的头条，<br /><em>值得被认真读。</em></h1>
          <p className="idp-lead">不追着热点跑，只把重要的事讲清楚。登录后，新闻与推荐都会更贴近你的兴趣。</p>
          <div className="news-login-byline">本报编辑部 <span>·</span> 每日更新</div>
        </div>
        <div className="news-login-sections">
          <div><span>01</span><b>今日要闻</b><small>重要的事，先看这里</small></div>
          <div><span>02</span><b>深度报道</b><small>多问一步，多想一层</small></div>
          <div><span>03</span><b>个性推荐</b><small>你关心的，值得被看见</small></div>
        </div>
      </>
    )
  }

  if (site === 'feed') {
    return (
      <>
        <div className="idp-showcase">
          <div className="idp-kicker">WELCOME TO WEIGUANG</div>
          <h1>在这里，<br /><em>遇见同频的内容。</em></h1>
          <p className="idp-lead">把生活里的小发现分享出来，也看看别人的今天。登录微光，让每一次刷到都刚刚好。</p>
        </div>
        <div className="fd-login-cards" aria-hidden="true">
          <div className="fd-post fd-post-main">
            <div className="fd-post-head">
              <span className="fd-post-avatar">光</span>
              <div><b>微光用户</b><small>刚刚</small></div>
            </div>
            <p>今天的咖啡，和一本读到一半的书。</p>
            <div className="fd-post-tags"><span>#咖啡</span><span>#阅读</span></div>
            <div className="fd-post-actions">
              <span><HeartOutlined /> 12</span>
              <span><CommentOutlined /> 3</span>
              <span><RetweetOutlined /> 1</span>
            </div>
          </div>
          <div className="fd-post fd-post-side">
            <div className="fd-post-head">
              <span className="fd-post-avatar fd-post-avatar--alt">书</span>
              <div><b>阅读同好</b><small>刚刚加入</small></div>
            </div>
            <p>把今天读到的一句话，分享给懂的人。</p>
            <div className="fd-post-people"><span>光</span><span>书</span><span>咖</span><span>+</span></div>
          </div>
        </div>
      </>
    )
  }

  return (
    <>
      <div className="idp-showcase">
        <div className="idp-kicker">MEMBERSHIP · 会员入口</div>
        <h1>好东西，<br /><em>值得慢慢挑。</em></h1>
        <p className="idp-lead">从一日三餐到出行装备，精选经得起比较的好物。登录后，我们会记住你偏爱的风格。</p>
      </div>
      <div className="ec-login-gallery">
        <figure className="ec-shot ec-shot--tall">
          <img src="products/3-earbuds.jpg" alt="" loading="lazy" />
          <figcaption><span>01</span>数码 · 无线耳机</figcaption>
        </figure>
        <figure className="ec-shot ec-shot--top">
          <img src="products/5-coffee.webp" alt="" loading="lazy" />
          <figcaption><span>02</span>食品 · 手冲咖啡</figcaption>
        </figure>
        <figure className="ec-shot ec-shot--bottom">
          <img src="products/6-backpack.jpg" alt="" loading="lazy" />
          <figcaption><span>03</span>户外 · 登山包</figcaption>
        </figure>
      </div>
    </>
  )
}

/**
 * 消费者三站专用登录页。onSuccess 收到 { token, uid, username }，由调用方写入会话；
 * merchantEntry 仅电商站传入：点击进入不要求消费者登录的商家演示身份。
 */
export function IdentityLoginPage({ site = 'ecommerce', onSuccess, merchantEntry }) {
  const c = IDP_COPY[site] || IDP_COPY.ecommerce
  const { message } = AntdApp.useApp()
  const [mode, setMode] = useState('login')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [form] = Form.useForm()
  const [onboarding, setOnboarding] = useState(null)

  const switchMode = (next) => {
    if (next === mode) return
    setMode(next)
    setError('')
  }

  const finishRegistration = (pending) => {
    if (!pending) return
    message.success('注册成功，已自动登录')
    setOnboarding(null)
    onSuccess && onSuccess({ token: pending.token, uid: pending.uid, username: pending.username })
  }

  const loadOnboardingOptions = (pending) => {
    axios.get(`${platformApiBase()}/identity/interest-options`)
      .then(res => {
        setOnboarding(cur => cur && cur.token === pending.token
          ? { ...cur, options: Array.isArray(res.data) ? res.data : [], loading: false, optionError: '' }
          : cur)
      })
      .catch(() => {
        setOnboarding(cur => cur && cur.token === pending.token
          ? { ...cur, loading: false, optionError: '标签选项加载失败，可点击重新加载或直接跳过进入站点' }
          : cur)
      })
  }

  const skipOnboarding = () => {
    if (!onboarding || onboarding.submitting) return
    finishRegistration(onboarding)
  }

  const submitOnboarding = async () => {
    const pending = onboarding
    if (!pending || pending.submitting || pending.loading || !pending.selected.length) return
    setOnboarding(cur => cur && cur.token === pending.token ? { ...cur, submitting: true, error: '' } : cur)
    try {
      const r = await axios.post(`${platformApiBase()}/identity/onboarding`, {
        token: pending.token,
        tags: pending.selected,
      })
      if (r.data?.ok) {
        finishRegistration(pending)
      } else {
        setOnboarding(cur => cur && cur.token === pending.token
          ? { ...cur, submitting: false, error: r.data?.error || '保存失败，请重试或跳过' }
          : cur)
      }
    } catch (e) {
      // 409：账号已有兴趣标签（例如重复提交/并发），按已完成处理进入站点
      if (e.response?.status === 409) {
        finishRegistration(pending)
        return
      }
      setOnboarding(cur => cur && cur.token === pending.token
        ? { ...cur, submitting: false, error: e.response?.data?.error || '保存失败，请重试或跳过' }
        : cur)
    }
  }

  const handleOnboardingSelect = (vals) => {
    const list = Array.isArray(vals) ? vals : []
    if (list.length > 10) message.warning('最多选择 10 个兴趣标签')
    setOnboarding(cur => cur ? { ...cur, selected: list.slice(0, 10), error: '' } : cur)
  }

  const submit = async (values) => {
    setBusy(true)
    setError('')
    try {
      const r = await axios.post(`${platformApiBase()}/identity/${mode}`, {
        username: (values.username || '').trim(),
        password: values.password || '',
      })
      if (r.data?.ok && r.data.token) {
        if (mode === 'register') {
          const pending = { token: r.data.token, uid: r.data.uid, username: r.data.username }
          setOnboarding({ ...pending, options: [], selected: [], loading: true, submitting: false, error: '', optionError: '' })
          loadOnboardingOptions(pending)
        } else {
          message.success('登录成功，正在进入…')
          onSuccess && onSuccess({ token: r.data.token, uid: r.data.uid, username: r.data.username })
        }
      } else {
        setError(r.data?.error || '操作失败，请稍后重试')
      }
    } catch (e) {
      setError(e.response?.data?.error || '连接身份中心失败，请确认平台已启动')
    } finally { setBusy(false) }
  }

  const foot = site === 'news'
    ? ['THE DAILY BRIEF', '第 01 版 / 今日要闻']
    : site === 'feed'
      ? ['WEIGUANG · 微光', '分享此刻，遇见同频']
      : ['JINGXUAN · CURATED GOODS', '优选好物 / 认真生活']

  const onboardingOptions = (onboarding?.options || [])
    .filter(o => o && o.tag)
    .map(o => ({
      value: o.tag,
      label: o.userCount != null ? `${o.tag}（${o.userCount} 位用户）` : o.tag,
    }))

  return (
    <>
    <div className={`idp idp-${site}`}>
      <aside className="idp-visual">
        <IdentityBrand site={site} />
        <IdentityShowcase site={site} />
        <div className="idp-foot"><span>{foot[0]}</span><span>{foot[1]}</span></div>
      </aside>

      <main className="idp-main">
        <div className="idp-card">
          <div className="idp-mobile-brand"><IdentityBrand site={site} /></div>
          <div className="idp-eyebrow">{mode === 'login' ? c.loginEyebrow : c.registerEyebrow}</div>
          <h2>{mode === 'login' ? c.loginTitle : c.registerTitle}</h2>
          <p className="idp-desc">{mode === 'login' ? c.loginDesc : c.registerDesc}</p>

          <div className="idp-tabs" role="tablist" aria-label="登录或注册">
            <button type="button" role="tab" aria-selected={mode === 'login'}
              className={mode === 'login' ? 'is-active' : ''} onClick={() => switchMode('login')}>登录</button>
            <button type="button" role="tab" aria-selected={mode === 'register'}
              className={mode === 'register' ? 'is-active' : ''} onClick={() => switchMode('register')}>注册</button>
          </div>

          <Form form={form} layout="vertical" requiredMark={false} onFinish={submit}
            onValuesChange={() => { if (error) setError('') }}>
            <Form.Item label="账号" name="username" rules={[{ required: true, whitespace: true, message: '请输入账号' }]}>
              <Input size="large" prefix={<UserOutlined />} placeholder="请输入账号"
                autoComplete="username" />
            </Form.Item>
            <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password size="large" prefix={<LockOutlined />} placeholder="请输入密码"
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'} />
            </Form.Item>
            {error && <div className="idp-error" role="alert">{error}</div>}
            <Button type="primary" size="large" htmlType="submit" block loading={busy} className="idp-submit">
              {mode === 'login' ? c.submitLogin : c.submitRegister}<ArrowRightOutlined />
            </Button>
          </Form>

          {merchantEntry && (
            <button type="button" className="idp-merchant" onClick={merchantEntry}>
              我是商家，前往商家登录<ArrowRightOutlined />
            </button>
          )}

          <div className="idp-helper">{c.helper}</div>
        </div>
        <div className="idp-copy">{c.copyright}</div>
      </main>
    </div>
    <Modal
      open={!!onboarding}
      title="选择你感兴趣的话题"
      okText="保存并进入"
      cancelText="跳过"
      onOk={submitOnboarding}
      onCancel={skipOnboarding}
      confirmLoading={!!onboarding?.submitting}
      okButtonProps={{ disabled: !!onboarding?.submitting || !!onboarding?.loading || !(onboarding?.selected?.length) }}
      cancelButtonProps={{ disabled: !!onboarding?.submitting }}
      closable={!onboarding?.submitting}
      keyboard={!onboarding?.submitting}
      maskClosable={false}
      width={560}
    >
      {onboarding && (
        <div>
          <Paragraph type="secondary" style={{ marginTop: 0 }}>
            选择 1–10 个你关注的话题，之后广告会优先匹配这些兴趣；也可以直接跳过，稍后通过浏览内容积累兴趣。
          </Paragraph>
          {onboarding.optionError && (
            <div className="idp-error" role="alert" style={{ marginBottom: 12 }}>
              {onboarding.optionError}{' '}
              <Button type="link" size="small" style={{ padding: 0 }}
                onClick={() => {
                  setOnboarding(cur => cur ? { ...cur, loading: true, optionError: '' } : cur)
                  loadOnboardingOptions(onboarding)
                }}>重新加载</Button>
            </div>
          )}
          <Select
            mode="multiple"
            showSearch
            allowClear
            optionFilterProp="label"
            placeholder="搜索并选择兴趣标签"
            value={onboarding.selected}
            onChange={handleOnboardingSelect}
            options={onboardingOptions}
            loading={onboarding.loading}
            maxTagCount="responsive"
            style={{ width: '100%' }}
            notFoundContent={onboarding.loading ? '加载中…' : '暂无可选标签，可直接跳过'}
          />
          {onboarding.error && (
            <div className="idp-error" role="alert" style={{ marginTop: 12 }}>{onboarding.error}</div>
          )}
          <div style={{ marginTop: 8, fontSize: 12, color: 'rgba(0,0,0,.45)' }}>
            已选 {onboarding.selected.length}/10；标签来自系统真实兴趣标签库。
          </div>
        </div>
      )}
    </Modal>
    </>
  )
}
