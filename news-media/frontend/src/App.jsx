import React, { useEffect, useState } from 'react'
import { Layout, Typography, Card, List, Tag, Space, Image, Spin, Empty, Divider } from 'antd'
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
  if (!ad || !ad.creativeUrl) return null
  const onAdClick = () => {
    axios.post('api/events/click', { adId: ad.adId, uid, slotId: 'news-banner-1' }).catch(() => {})
  }
  return (
    <Card className="news-ad" size="small" onClick={onAdClick} hoverable>
      <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
        <div style={{ flex: 1 }}>
          <Text type="secondary" style={{ fontFamily: 'var(--font-mono)', fontSize: 10, letterSpacing: '.1em' }}>SPONSORED · 商业资讯</Text>
          <div className="news-title" style={{ fontSize: 18, margin: '4px 0' }}>{ad.title}</div>
          <Paragraph type="secondary" style={{ fontSize: 12, margin: 0 }}>{ad.matchReason}</Paragraph>
        </div>
        {ad.creativeUrl.startsWith('data:image/svg')
          ? <img alt={ad.title} src={ad.creativeUrl} style={{ width: 140, height: 70, objectFit: 'cover' }} />
          : <Image src={ad.creativeUrl} alt={ad.title} width={140} style={{ maxHeight: 70 }} />}
      </div>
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

  const today = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">新闻头条</span>
        <span className="spacer" />
        <Space>
          <IdentityLogin storageKey="news_token" onTokenChange={setToken} onIdentity={setMe} />
        </Space>
      </Header>
      <Content className="site-content">
        {!me ? <LoginPrompt feature="新闻与个性化广告" /> : <>
          <div className="news-masthead">
            <h1>THE DAILY BRIEF</h1>
            <div className="news-dateline"><span>{today}</span><span>第 01 版 · 今日要闻</span></div>
          </div>
          <AdBanner uid={effectiveUid} token={token} />
          <Divider orientation="left" plain style={{ fontFamily: 'var(--font-serif)', fontSize: 20, marginTop: 28 }}>今日要闻</Divider>
          {loading ? <div style={{ textAlign: 'center', padding: 40 }}><Spin /></div> : contents.length === 0 ? <Empty description="暂无新闻" /> : (
            <List
              dataSource={contents}
              renderItem={(item, i) => (
                <List.Item className="news-item">
                  <div>
                    <div className="news-title" style={{ fontSize: 22, lineHeight: 1.4 }}>{item.title}</div>
                    <Paragraph type="secondary" style={{ margin: '8px 0' }}>{item.summary}</Paragraph>
                    <Space size={4}>
                      <Text type="secondary" style={{ fontFamily: 'var(--font-mono)', fontSize: 11 }}>NO.{String(i + 1).padStart(2, '0')}</Text>
                      {(item.tags || '').split(',').filter(Boolean).map(t => <Tag key={t}>{t}</Tag>)}
                    </Space>
                  </div>
                </List.Item>
              )}
            />
          )}
        </>}
      </Content>
    </Layout>
  )
}
