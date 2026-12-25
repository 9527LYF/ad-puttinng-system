import React, { useState } from 'react'
import { Form, Input, Button } from 'antd'
import { UserOutlined, LockOutlined, ArrowRightOutlined } from '@ant-design/icons'
import axios from 'axios'
import { platformApiBase } from './IdentityLogin'

/** 电商商家登录：使用平台商家账号（ADVERTISER / memberId=1），token 单独存 shop_merchant_token */
export default function MerchantLogin({ onSuccess, onConsumer }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const submit = async (values) => {
    setBusy(true)
    setError('')
    try {
      const r = await axios.post(`${platformApiBase()}/auth/login`, {
        username: (values.username || '').trim(),
        password: values.password || '',
      })
      if (r.data?.token && r.data.role === 'ADVERTISER' && String(r.data.memberId) === '1') {
        onSuccess(r.data)
      } else {
        setError('该账号不是电商商家账号，请使用商家账号登录')
      }
    } catch (e) {
      setError(e.response?.data?.error || '连接平台失败，请稍后重试')
    } finally { setBusy(false) }
  }

  return (
    <div className="idp idp-ecommerce merchant-login">
      <aside className="idp-visual">
        <div className="idp-brand">
          <span className="idp-brand-seal idp-brand-seal-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></span>
          <div>
            <div className="idp-brand-name">精选商城</div>
            <div className="idp-brand-sub">MERCHANT CONSOLE</div>
          </div>
        </div>
        <div className="idp-showcase">
          <div className="idp-kicker">MERCHANT CONSOLE · 商家后台</div>
          <h1>把好物，<br /><em>摆上货架。</em></h1>
          <p className="idp-lead">登录商家后台，管理商品与广告投放。消费者账号与商家账号分开，互不影响。</p>
        </div>
        <div className="idp-foot"><span>JINGXUAN · MERCHANT CONSOLE</span><span>精选商城 · 商家运营</span></div>
      </aside>

      <main className="idp-main">
        <div className="idp-card">
          <div className="idp-mobile-brand">
            <div className="idp-brand">
              <span className="idp-brand-seal idp-brand-seal-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></span>
              <div>
                <div className="idp-brand-name">精选商城</div>
                <div className="idp-brand-sub">MERCHANT CONSOLE</div>
              </div>
            </div>
          </div>
          <div className="idp-eyebrow">MERCHANT SIGN IN</div>
          <h2>商家登录</h2>
          <p className="idp-desc">使用平台分配的商家账号进入经营后台。</p>

          <Form layout="vertical" requiredMark={false} onFinish={submit}
            onValuesChange={() => { if (error) setError('') }}>
            <Form.Item label="商家账号" name="username" rules={[{ required: true, whitespace: true, message: '请输入商家账号' }]}>
              <Input size="large" prefix={<UserOutlined />} placeholder="请输入商家账号" autoComplete="username" />
            </Form.Item>
            <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password size="large" prefix={<LockOutlined />} placeholder="请输入密码" autoComplete="current-password" />
            </Form.Item>
            {error && <div className="idp-error" role="alert">{error}</div>}
            <Button type="primary" size="large" htmlType="submit" block loading={busy} className="idp-submit">
              进入商家后台<ArrowRightOutlined />
            </Button>
          </Form>

          <div className="idp-helper merchant-login-links">
            <span>演示账号：merchant / 123456</span>
            {onConsumer && (
              <button type="button" className="idp-merchant" onClick={onConsumer}>
                我是消费者，前往消费者登录<ArrowRightOutlined />
              </button>
            )}
          </div>
        </div>
        <div className="idp-copy">精选商城 · 商家后台 · 仅用于本店商品与投放管理</div>
      </main>
    </div>
  )
}
