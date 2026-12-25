import React, { useState } from 'react'
import { Form, Input, Button, Typography, Collapse, App as AntdApp } from 'antd'
import { LockOutlined, UserOutlined } from '@ant-design/icons'
import api from '../api'

const { Paragraph, Text } = Typography

function BrandLockup({ light = false }) {
  return (
    <div className={`c-brand${light ? ' is-light' : ''}`}>
      <div className="c-brand-mark c-brand-mark-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></div>
      <div>
        <div className="c-brand-name">广告平台</div>
        <div className="c-brand-sub">CONSOLE</div>
      </div>
    </div>
  )
}

export default function Login({ onLogin }) {
  const { message } = AntdApp.useApp()
  const [busy, setBusy] = useState(false)
  const submit = async (values) => {
    setBusy(true)
    try {
      const r = await api.post('/auth/login', values)
      onLogin(r.data)
      message.success('登录成功')
    } catch (e) {
      message.error(e.response?.data?.error || '登录失败')
    } finally { setBusy(false) }
  }

  return (
    <div className="c-login">
      <aside className="c-login-brand">
        <BrandLockup />

        <div className="c-login-body">
          <div className="c-login-eyebrow"><span aria-hidden="true" />OPERATIONS / COMMAND CENTER</div>
          <h1>把每一次曝光，<br /><em>算得清楚。</em></h1>
          <p className="c-login-lead">
            集中管理会员与角色、广告审核、用户兴趣画像、计费结算与投放报表，
            让每一次曝光和点击都有据可查。
          </p>
          <ul className="c-login-points">
            <li><span>01</span>实时兴趣画像与人工校准审计，精准匹配每一次投放</li>
            <li><span>02</span>广告素材审核闭环，拒绝原因直达投放商</li>
            <li><span>03</span>CPC / CPM 自动计费结算，报表数据可追踪</li>
          </ul>
        </div>

        <div className="c-login-foot">
          <span>3 ROLES</span>
          <span>ADMIN / ADVERTISER / PROVIDER</span>
        </div>
      </aside>

      <main className="c-login-main">
        <div className="c-login-card">
          <div className="c-login-mobile-brand"><BrandLockup light /></div>

          <div className="c-login-card-head">
            <div className="c-kicker">SIGN IN</div>
            <h2>登录控制台</h2>
            <p>使用平台分配的账号接入运营后台</p>
          </div>

          <Form layout="vertical" onFinish={submit} requiredMark={false}
            initialValues={{ username: 'admin', password: '123456' }}>
            <Form.Item label="账号" name="username" rules={[{ required: true, message: '请输入账号' }]}>
              <Input size="large" prefix={<UserOutlined className="c-dim" />}
                autoComplete="username" placeholder="请输入账号" />
            </Form.Item>
            <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password size="large" prefix={<LockOutlined className="c-dim" />}
                autoComplete="current-password" placeholder="请输入密码" />
            </Form.Item>
            <Button type="primary" size="large" htmlType="submit" block loading={busy}>登录控制台</Button>
          </Form>

          <div className="c-login-demo">
            <Collapse ghost items={[{
              key: 'demo',
              label: <Text type="secondary" style={{ fontSize: 12 }}>演示账号（答辩用，点击展开）</Text>,
              children: <Paragraph type="secondary" style={{ fontSize: 12, marginBottom: 0 }}>
                admin（管理员） / advertiser（投放商） / provider（新闻头条媒体主） / provider_feed（微光信息流媒体主），密码均为 123456
              </Paragraph>,
            }]} />
          </div>
        </div>
        <div className="c-login-copy">广告平台 · 运营控制台 · 角色隔离访问</div>
      </main>
    </div>
  )
}
