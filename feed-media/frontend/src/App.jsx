import React, { useEffect, useState } from 'react'
import { Layout, Typography, Card, Avatar, Tag, Space, Spin, Empty, Button } from 'antd'
import { UserOutlined, HeartOutlined, CommentOutlined, RetweetOutlined } from '@ant-design/icons'
import axios from 'axios'
import IdentityLogin, { getToken, LoginPrompt } from './IdentityLogin'

const { Header, Content } = Layout
const { Text, Paragraph } = Typography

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
    <Card className="feed-ad" onClick={onAdClick} hoverable>
      <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
        <Avatar className="feed-avatar" icon={<UserOutlined />} size={42} />
        <div style={{ flex: 1, minWidth: 0 }}>
          <Space size={6} wrap>
            <Text strong>{ad.title}</Text>
            <Tag color="purple" style={{ margin: 0 }}>推广</Tag>
          </Space>
          {ad.creativeUrl.startsWith('data:image/svg')
            ? <img alt={ad.title} src={ad.creativeUrl} className="feed-ad-image" />
            : <Paragraph type="secondary" style={{ margin: '6px 0 0' }}>{ad.creativeUrl}</Paragraph>}
          <div className="feed-match">{ad.matchReason}</div>
        </div>
      </div>
    </Card>
  )
}

function PostCard({ item }) {
  // 不再依赖 title.split('：')：整段标题作为正文首句，summary 作为续文
  return (
    <Card className="feed-card" hoverable>
      <Card.Meta
        avatar={<Avatar icon={<UserOutlined />} size={42} />}
        title={<Text strong>{item.title}</Text>}
        description={
          <>
            <Paragraph className="feed-body" style={{ margin: '8px 0' }}>{item.summary}</Paragraph>
            <Space size={6} wrap>{item.tags.split(',').filter(Boolean).map(t => <Tag key={t} color="blue">#{t}</Tag>)}</Space>
          </>
        }
      />
      <div className="feed-actions">
        <Button type="text" icon={<RetweetOutlined />}>转发</Button>
        <Button type="text" icon={<CommentOutlined />}>评论</Button>
        <Button type="text" icon={<HeartOutlined />}>赞</Button>
      </div>
    </Card>
  )
}

export default function App() {
  const [contents, setContents] = useState([])
  const [loading, setLoading] = useState(true)
  const [token, setToken] = useState(() => getToken('feed_token'))
  const [me, setMe] = useState(null)
  const effectiveUid = me ? me.uid : ''

  useEffect(() => {
    axios.get('api/content').then(r => setContents(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">微光 · 信息流</span>
        <span className="spacer" />
        <Space>
          <IdentityLogin storageKey="feed_token" onTokenChange={setToken} onIdentity={setMe} />
        </Space>
      </Header>
      <Content className="site-content">
        {!me ? <LoginPrompt feature="信息流与个性化广告" /> : <>
          <div className="feed-intro"><span className="dot" /><Text type="secondary">为你推荐</Text></div>
          {loading ? <div style={{ textAlign: 'center', padding: 40 }}><Spin /></div> : contents.length === 0 ? <Empty description="暂无动态" /> : contents.map((item, idx) => (
            <React.Fragment key={item.id}>
              <PostCard item={item} />
              {idx === 0 && <AdCard uid={effectiveUid} token={token} />}
            </React.Fragment>
          ))}
        </>}
      </Content>
    </Layout>
  )
}
