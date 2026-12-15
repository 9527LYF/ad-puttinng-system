import React, { useState, useEffect } from 'react'
import { Button, Modal, Input, Space, Typography, message, Card } from 'antd'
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
      axios.get(`${platformApiBase()}/identity/me`, { params: { token } })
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
    localStorage.removeItem(storageKey)
    setMe(null)
    message.success('已退出登录')
    onIdentity && onIdentity(null)
    onTokenChange && onTokenChange('')
  }

  return <>
    {token
      ? <Space>
          <Text style={{ color: '#52c41a' }}>● {me?.username || '已登录'}</Text>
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
