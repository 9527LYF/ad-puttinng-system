import React, { useState } from 'react'
import { Card, Form, Input, Button, Typography, Collapse, message } from 'antd'
import api from '../api'

const { Paragraph, Text } = Typography

export default function Login({ onLogin }) {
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
    <div style={{ maxWidth: 420, margin: '64px auto' }}>
      <div style={{ textAlign: 'center', marginBottom: 22 }}>
        <div style={{ fontFamily: 'var(--font-mono)', fontSize: 11, letterSpacing: '.2em', color: 'var(--brand)' }}>AD ECOSYSTEM · CONTROL CENTER</div>
        <div style={{ fontFamily: 'var(--font-mono)', fontSize: 22, color: 'var(--ink)', marginTop: 6 }}>广告平台</div>
      </div>
      <Card title="登录控制台" bordered={false}>
        <Form layout="vertical" onFinish={submit} initialValues={{ username: 'admin', password: '123456' }}>
          <Form.Item label="账号" name="username" rules={[{ required: true, message: '请输入账号' }]}>
            <Input autoComplete="username" />
          </Form.Item>
          <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
            <Input.Password autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={busy}>登录</Button>
        </Form>
        <Collapse ghost style={{ marginTop: 12 }} items={[{
          key: 'demo',
          label: <Text type="secondary" style={{ fontSize: 12 }}>演示账号（答辩用，点击展开）</Text>,
          children: <Paragraph type="secondary" style={{ fontSize: 12, marginBottom: 0 }}>
            admin（管理员） / advertiser（投放商） / provider（媒体主），密码均为 123456
          </Paragraph>,
        }]} />
      </Card>
    </div>
  )
}
