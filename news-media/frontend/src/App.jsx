import React, { useEffect, useState } from 'react'
import { Select, Layout, Typography, Card, List, Tag, Space, Image, Spin } from 'antd'
import axios from 'axios'
import IdentityLogin, { getToken, LoginPrompt } from './IdentityLogin'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

function AdBanner({ uid, token }) {
  const [ad, setAd] = useState(null)
  useEffect(() => {
    axios.get('api/ads/serve', { params: { uid, token } }).then(r => {
      const a = r.data.ad
      setAd(a)
      if (a && a.adId) {
        axios.post('api/events/impression', { adId: a.adId, uid, slotId: 'news-banner-1' }).catch(() => {})
      }
    }).catch(() => {})
  }, [uid, token])
  if (!ad || !ad.creativeUrl) return <Card size="small">广告位（暂无广告）</Card>
  const onAdClick = () => {
    axios.post('api/events/click', { adId: ad.adId, uid, slotId: 'news-banner-1' }).catch(() => {})
  }
  return (
    <Card
      size="small"
      title={<span><Tag color="gold">广告</Tag>{ad.title}</span>}
      style={{ marginBottom: 16, background: '#fafafa' }}
      onClick={onAdClick}
    >
      {ad.creativeUrl.startsWith('data:image/svg') ? (
        <img alt={ad.title} src={ad.creativeUrl} style={{ width: '100%', height: 80, objectFit: 'cover', borderRadius: 4, cursor: 'pointer' }} />
      ) : (
        <Image src={ad.creativeUrl} alt={ad.title} style={{ maxHeight: 80 }} />
      )}
      <Paragraph type="secondary" style={{ marginTop: 8, fontSize: 12 }}>{ad.matchReason}</Paragraph>
    </Card>
  )
}

export default function App() {
  const [contents, setContents] = useState([])
  const [loading, setLoading] = useState(true)
  const [token, setToken] = useState(() => getToken('news_token'))
  const [me, setMe] = useState(null)
  const effectiveUid = me ? me.uid : ''

  useEffect(() => {
    axios.get('api/content').then(r => setContents(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">新闻头条</span>
        <span className="spacer" />
        <Space>
          <IdentityLogin storageKey="news_token" onTokenChange={setToken} onIdentity={setMe} />
        </Space>
      </Header>
      <Content className="site-content" style={{ maxWidth: 860 }}>
        {!me ? <LoginPrompt feature="新闻与个性化广告" /> : <>
        <AdBanner uid={effectiveUid} token={token} />
        <Title level={3}>今日要闻</Title>
        {loading ? <Spin /> : (
          <List
            dataSource={contents}
            renderItem={item => (
              <Card key={item.id} style={{ marginBottom: 12 }} hoverable>
                <Card.Meta
                  title={item.title}
                  description={<>
                    <Paragraph>{item.summary}</Paragraph>
                    <Space>{item.tags.split(',').map(t => <Tag key={t}>{t}</Tag>)}</Space>
                  </>}
                />
              </Card>
            )}
          />
        )}
        </>}
      </Content>
    </Layout>
  )
}
