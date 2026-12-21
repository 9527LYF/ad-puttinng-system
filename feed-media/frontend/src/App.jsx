import React, { useEffect, useState } from 'react'
import {
  Layout, Typography, Card, Avatar, Tag, Space, Skeleton, Empty, Button, Input,
  Segmented, Select, message, Alert,
} from 'antd'
import { HeartOutlined, CommentOutlined, RetweetOutlined } from '@ant-design/icons'
import axios from 'axios'
import { useIdentitySession, IdentityLoginPage, IdentityLoginLoading } from './IdentityLogin'
import { ErrorState } from './shared'

// 直接端口模式（如 :8084）下，上传素材与商品实拍图由电商后端 :8081 提供；nginx 80 路径/子域名模式保持相对路径
const mediaAssetUrl = (v) => {
  if (typeof v !== 'string' || (!v.startsWith('/uploads/') && !v.startsWith('/products/'))) return v
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${v}`
  return v
}
const adCreativeUrl = (ad) => {
  const c = ad?.creativeUrl
  return c && !c.startsWith('data:') ? mediaAssetUrl(c) : 'covers/real/travel-01.jpg'
}

const { Header, Content } = Layout
const { Text, Paragraph } = Typography

const timeAgo = (v) => {
  if (!v) return ''
  const diff = Date.now() - new Date(v).getTime()
  if (isNaN(diff)) return String(v)
  const m = Math.floor(diff / 60000)
  if (m < 1) return '刚刚'
  if (m < 60) return `${m} 分钟前`
  const h = Math.floor(m / 60)
  if (h < 24) return `${h} 小时前`
  return `${Math.floor(h / 24)} 天前`
}

/** 原生广告卡：融入信息流但保留「推广」标识、键盘可达、上报失败可提示 */
function AdCard({ uid, token }) {
  const [ad, setAd] = useState(null)
  const [imgBroken, setImgBroken] = useState(false)
  const [reported, setReported] = useState(false)
  const [slotId, setSlotId] = useState('')

  useEffect(() => {
    let alive = true
    // 第三轮：广告位从本媒体的广告位接口读取，不在前端硬编码 slotId
    axios.get('api/slots').then(r => {
      const first = Array.isArray(r.data) ? r.data[0] : null
      if (alive && first && first.platformSlotId) setSlotId(first.platformSlotId)
    }).catch(() => {})
    return () => { alive = false }
  }, [])

  useEffect(() => {
    if (!slotId) return
    setImgBroken(false)
    setReported(false)
    axios.get('api/ads/serve', { params: { uid, token, slotId } }).then(r => {
      setAd(r.data.ad && r.data.ad.adId ? r.data.ad : null)
      if (r.data.degraded) message.warning('个性化广告暂不可用，稍后再试')
      if (r.data.ad && r.data.ad.adId) {
        axios.post('api/events/impression', { adId: r.data.ad.adId, uid, slotId })
          .then(res => { if (res.data?.result === 'FORWARD_FAILED') message.warning('曝光上报暂不可用，已本地记录') })
          .catch(() => message.warning('曝光上报暂不可用，已本地记录'))
      }
    }).catch(() => message.warning('广告服务暂不可用'))
  }, [uid, token, slotId])

  if (!ad) return null

  const onAdClick = () => {
    if (reported) return
    setReported(true)
    axios.post('api/events/click', { adId: ad.adId, uid, slotId })
      .then(res => {
        const result = res.data?.result
        if (result === 'OK') message.success('已记录点击')
        else if (result === 'DUPLICATE') message.info('该次点击已记录，无需重复上报')
        else {
          setReported(false)
          if (result === 'FORWARD_FAILED') message.warning('点击上报暂不可用，请稍后再点击广告重试')
          else message.warning(res.data?.error || '点击记录失败，请稍后再点击广告重试')
        }
      })
      .catch(() => {
        setReported(false)
        message.warning('点击上报暂不可用，请稍后再点击广告重试')
      })
  }

  return (
    <Card className="feed-ad" onClick={onAdClick} hoverable role="button" tabIndex={0}
      aria-label={`推广：${ad.title}`}
      onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onAdClick() } }}>
      <div className="feed-ad-inner">
        <Avatar className="feed-avatar" size={42}>旗</Avatar>
        <div className="feed-ad-body">
          <div className="feed-ad-head">
            <Text strong>精选商城 · 官方旗舰店</Text>
            <Tag color="purple" className="feed-ad-badge">推广</Tag>
          </div>
          <div className="feed-ad-title">{ad.title}</div>
          {!imgBroken
            ? <img alt={ad.title} src={adCreativeUrl(ad)} className="feed-ad-image" loading="lazy" onError={() => setImgBroken(true)} />
            : <div className="feed-ad-image feed-ad-img-fallback">商业推广</div>}
          <div className="feed-ad-foot">
            <span className="feed-match">{ad.matchReason}</span>
            <span className="feed-ad-cta">立即选购 →</span>
          </div>
        </div>
      </div>
    </Card>
  )
}

function PostCard({ item }) {
  const [coverBroken, setCoverBroken] = useState(false)
  return (
    <Card className="feed-card" hoverable>
      <Card.Meta
        avatar={<Avatar className="feed-avatar" size={42}>{item.avatar || item.author?.[0] || 'U'}</Avatar>}
        title={<Space size={8} wrap><Text strong>{item.author || '微光用户'}</Text>
          <Text type="secondary" className="feed-time">{timeAgo(item.publishedAt)}</Text></Space>}
        description={
          <>
            {/* 结构化字段：整段 title 作为正文首句，不再 title.split('：') */}
            <Paragraph className="feed-body" style={{ margin: '8px 0', fontWeight: 600 }}>{item.title}</Paragraph>
            <Paragraph className="feed-body" type="secondary" style={{ margin: '4px 0' }}>{item.summary}</Paragraph>
            {item.coverUrl && !coverBroken && (
              <img alt="" src={item.coverUrl} className="feed-cover" loading="lazy" onError={() => setCoverBroken(true)} />
            )}
            <Space size={6} wrap style={{ marginTop: 8 }}>
              {(item.tags || '').split(',').filter(Boolean).map(t => <Tag key={t} color="blue">#{t}</Tag>)}
            </Space>
          </>
        }
      />
      <div className="feed-actions">
        <Button type="text" icon={<RetweetOutlined />}>{item.likes ?? 0} 转发</Button>
        <Button type="text" icon={<CommentOutlined />}>{item.comments ?? 0} 评论</Button>
        <Button type="text" icon={<HeartOutlined />}>赞</Button>
      </div>
    </Card>
  )
}

export default function App() {
  const [contents, setContents] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [tag, setTag] = useState('全部')
  const [tags, setTags] = useState(['全部'])
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(5)
  const { token, me, checking, acceptSession, logout } = useIdentitySession('feed_token')
  const effectiveUid = me ? me.uid : ''

  useEffect(() => {
    axios.get('api/content/tags').then(r => setTags(['全部', ...(r.data || [])])).catch(() => {})
  }, [])

  const load = () => {
    setLoading(true)
    setError(null)
    axios.get('api/content', { params: {
      q: q || undefined,
      tag: tag === '全部' ? undefined : tag,
      page, size,
    } })
      .then(r => { setContents(r.data?.content || []); setTotal(r.data?.total || 0) })
      .catch(() => setError('加载动态失败，请重试'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, tag, page, size])

  const resetPage = (setter) => (value) => { setter(value); setPage(0) }
  const authors = [...new Set(contents.map(c => c.author || '微光用户').filter(Boolean))].slice(0, 5)
  if (checking) return <IdentityLoginLoading site="feed" />
  if (!me) return <IdentityLoginPage site="feed" onSuccess={acceptSession} />

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">微光 · 信息流</span>
        <span className="spacer" />
        <div className="site-user">
          <span className="site-user-dot" aria-hidden="true" />
          <span className="site-user-name">{me.username}</span>
          <span className="site-user-uid">{me.uid}</span>
          <Button size="small" onClick={logout}>退出</Button>
        </div>
      </Header>
      <Content className="site-content feed-page">
        <div className="feed-page-grid">
          <main className="feed-main-column">
            <div className="feed-intro"><span className="dot" /><Text type="secondary">为你推荐</Text></div>
            <div className="feed-stories" aria-label="热门话题">
              {tags.filter(t => t !== '全部').slice(0, 6).map((t, i) => (
                <button type="button" key={t} className={`feed-story ${tag === t ? 'is-active' : ''}`}
                  onClick={() => resetPage(setTag)(t)}>
                  <span className={`feed-story-ring feed-story-ring-${i % 3}`}><span>{t.slice(0, 1)}</span></span>
                  <small>{t}</small>
                </button>
              ))}
            </div>
            <div className="feed-filters">
              <Input placeholder="搜索动态 / 作者 / 话题" value={q} onChange={e => resetPage(setQ)(e.target.value)} allowClear style={{ width: 240 }} />
              <Segmented className="feed-tag-filter" value={tag} onChange={resetPage(setTag)} options={tags} />
            </div>

            {error ? <ErrorState message={error} onRetry={load} />
              : loading ? (
                <div className="feed-skeleton">
                  {Array.from({ length: 3 }).map((_, i) => <Card key={i} style={{ marginBottom: 12 }}><Skeleton active avatar paragraph={{ rows: 3 }} /></Card>)}
                </div>
              )
              : contents.length === 0 ? <Empty description="暂无动态，试试放宽筛选" />
              : (
                <>
                  {contents.map((item, idx) => (
                    <React.Fragment key={item.id}>
                      <PostCard item={item} />
                      {idx === 0 && <AdCard uid={effectiveUid} token={token} />}
                    </React.Fragment>
                  ))}
                  <div className="feed-pagination">
                    <Text type="secondary">共 {total} 条动态</Text>
                    <Select value={size} onChange={v => { setSize(v); setPage(0) }} style={{ width: 110 }}
                      options={[{ value: 5, label: '5 / 页' }, { value: 10, label: '10 / 页' }, { value: 20, label: '20 / 页' }]} />
                    <Button disabled={page <= 0} onClick={() => setPage(p => p - 1)}>上一页</Button>
                    <Text>{page + 1} / {Math.max(1, Math.ceil(total / size))}</Text>
                    <Button disabled={(page + 1) * size >= total} onClick={() => setPage(p => p + 1)}>下一页</Button>
                  </div>
                </>
              )}
          </main>

          <aside className="feed-sidebar">
            <Card className="feed-side-card" title="热门话题" size="small">
              <div className="feed-topic-cloud">
                {tags.filter(t => t !== '全部').slice(0, 12).map(t => (
                  <button type="button" key={t} className={tag === t ? 'is-active' : ''}
                    onClick={() => resetPage(setTag)(t)}>#{t}</button>
                ))}
              </div>
            </Card>
            <Card className="feed-side-card" title="正在关注" size="small">
              <ul className="feed-author-list">
                {authors.map(a => (
                  <li key={a} role="button" tabIndex={0}
                    onClick={() => resetPage(setQ)(a)}
                    onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); resetPage(setQ)(a) } }}>
                    <Avatar size={28} className="feed-side-avatar">{a.slice(0, 1)}</Avatar>
                    <span>{a}</span>
                  </li>
                ))}
              </ul>
            </Card>
            <Card className="feed-side-card feed-community-card" title="微光社区" size="small">
              <p>在这里，日常发现也值得被认真分享。搜索作者或话题，找到和你同频的人。</p>
              <div className="feed-community-meta">WEIGUANG · DAILY</div>
            </Card>
          </aside>
        </div>
      </Content>
    </Layout>
  )
}
