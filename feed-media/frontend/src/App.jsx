import React, { useEffect, useState } from 'react'
import { Select, Layout, Typography, Card, Avatar, Tag, Space, Spin } from 'antd'
import { UserOutlined } from '@ant-design/icons'
import axios from 'axios'
import IdentityLogin, { getToken } from './IdentityLogin'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

function AdCard({ uid, token }) {
  const [ad, setAd] = useState(null)
  useEffect(() => {
    axios.get('api/ads/serve', { params: { uid, token } }).then(r => {
      const a = r.data.ad
      setAd(a)
      if (a && a.adId) {
        axios.post('api/events/impression', { adId: a.adId, uid, slotId: 'feed-card-1' }).catch(() => {})
      }
    }).catch(() => {})
  }, [uid, token])
  if (!ad || !ad.creativeUrl) return null
  const onAdClick = () => {
    axios.post('api/events/click', { adId: ad.adId, uid, slotId: 'feed-card-1' }).catch(() => {})
  }
  return (
    <Card style={{ marginBottom: 16, border: '1px solid #91d5ff', background: '#f0f7ff' }} onClick={onAdClick}>
      <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
        <Avatar icon={<UserOutlined />} style={{ background: '#1890ff' }} />
        <div style={{ flex: 1 }}>
          <Text strong>{ad.title}</Text> <Tag color="blue">推广</Tag>
          {ad.creativeUrl.startsWith('data:image/svg') ? (
            <img alt={ad.title} src={ad.creativeUrl} style={{ width: '100%', height: 100, objectFit: 'cover', borderRadius: 6, marginTop: 8 }} />
          ) : (
            <Paragraph type="secondary">{ad.creativeUrl}</Paragraph>
          )}
          <Paragraph type="secondary" style={{ fontSize: 12, marginTop: 6 }}>{ad.matchReason}</Paragraph>
        </div>
      </div>
    </Card>
  )
}

export default function App() {
  const [uid, setUid] = useState(() => { const v = localStorage.getItem('feed_uid'); return v && /^U\d{3}$/.test(v) ? v : 'U001' })
  const [contents, setContents] = useState([])
  const [loading, setLoading] = useState(true)
  const [token, setToken] = useState(() => getToken('feed_token'))
  const [me, setMe] = useState(null)
  const effectiveUid = me ? me.uid : uid

  useEffect(() => { localStorage.setItem('feed_uid', uid) }, [uid])
  useEffect(() => {
    axios.get('api/content').then(r => setContents(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <Layout style={{ minHeight: '100vh', background: '#f0f2f5' }}>
      <Header className="site-header">
        <span className="logo">微光信息流</span>
        <span className="spacer" />
        <Space>
          {!me && <>
            <Text style={{ color: '#fff' }}>演示用户</Text>
            <Select size="small" showSearch getPopupContainer={trigger => trigger.parentElement} value={uid} onChange={setUid} style={{ width: 110 }}
              options={Array.from({ length: 999 }, (_, i) => { const v = 'U' + String(i + 1).padStart(3, '0'); return { value: v, label: v } })} />
          </>}
          <IdentityLogin storageKey="feed_token" onTokenChange={setToken} onIdentity={setMe} />
        </Space>
      </Header>
      <Content className="site-content" style={{ maxWidth: 640 }}>
        <Title level={4}>推荐</Title>
        {loading ? <Spin /> : contents.map((item, idx) => (
          <React.Fragment key={item.id}>
            <Card style={{ marginBottom: 16 }}>
              <Card.Meta
                avatar={<Avatar icon={<UserOutlined />} />}
                title={<Text strong>{item.title.split('：')[0]}</Text>}
                description={<>
                  <Paragraph>{item.title.split('：')[1] || item.title}</Paragraph>
                  <Paragraph type="secondary">{item.summary}</Paragraph>
                  <Space>{item.tags.split(',').map(t => <Tag key={t}>#{t}</Tag>)}</Space>
                </>}
              />
            </Card>
            {idx === 0 && <AdCard uid={effectiveUid} token={token} />}
          </React.Fragment>
        ))}
      </Content>
    </Layout>
  )
}
