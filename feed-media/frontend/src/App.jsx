import React, { useEffect, useRef, useState } from 'react'
import {
  Layout, Typography, Card, Avatar, Tag, Space, Skeleton, Empty, Button, Input,
  Segmented, Select, message, Alert, Modal, Divider, Spin,
} from 'antd'
import { HeartOutlined, HeartFilled, CommentOutlined, RetweetOutlined } from '@ant-design/icons'
import axios from 'axios'
import { useIdentitySession, IdentityLoginPage, IdentityLoginLoading } from './IdentityLogin'
import { ErrorState } from './shared'
import { newRequestId, startAdEventQueue, submitAdEvent } from './shared/adEventQueue'

// 同页多个广告位：串行请求广告，并把本页已拿到（即将展示）的广告 id 作为 excludeAdIds
// 传给下一次 serve，避免原生大卡与小广告位重复同一广告（页面级去重）。
let pageAdChain = Promise.resolve()
let pageUsedAdIds = []
let lastAdViewKey = null
function ensurePageAdView(viewKey) {
  if (viewKey === lastAdViewKey) return
  lastAdViewKey = viewKey
  pageAdChain = Promise.resolve()
  pageUsedAdIds = []
}
function serveSlotAd(params) {
  const { token, viewKey, ...query } = params
  ensurePageAdView(viewKey || '')
  const run = () => {
    const excludeAdIds = pageUsedAdIds.length ? pageUsedAdIds.join(',') : undefined
    return axios.get('api/ads/serve', {
      params: { ...query, excludeAdIds },
      headers: token ? { 'X-Token': token } : undefined,
    }).then(r => {
      const id = r.data?.ad?.adId
      if (id && !pageUsedAdIds.includes(id)) pageUsedAdIds.push(id)
      return r
    })
  }
  const pending = pageAdChain.then(run, run)
  pageAdChain = pending.catch(() => {})
  return pending
}

// 直接端口模式（如 :8084）下，上传素材与商品实拍图由电商后端 :8081 提供；nginx 80 路径/子域名模式保持相对路径
const mediaAssetUrl = (v) => {
  if (typeof v !== 'string' || (!v.startsWith('/uploads/') && !v.startsWith('/products/'))) return v
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${v}`
  return v
}
const adCreativeUrl = (ad) => {
  const c = ad?.creativeUrl
  if (!c) return 'covers/real/travel-01.jpg'
  if (c.startsWith('data:image/')) return c
  return mediaAssetUrl(c)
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
function AdCard({ uid, token, slot, contextTags = '', variant = 'inline', viewKey = '' }) {
  const [ad, setAd] = useState(null)
  const [imgBroken, setImgBroken] = useState(false)
  const [reported, setReported] = useState(false)
  const impressionReqRef = useRef('')
  const clickReqRef = useRef('')
  const slotId = slot?.platformSlotId || ''

  useEffect(() => {
    if (!slotId) return
    let alive = true
    setImgBroken(false)
    setReported(false)
    impressionReqRef.current = ''
    clickReqRef.current = ''
    serveSlotAd({ uid, token, slotId, contextTags: contextTags || undefined, viewKey }).then(r => {
      if (!alive) return
      const a = r.data?.ad
      setAd(a && a.adId ? a : null)
      if (r.data.degraded) message.warning('个性化广告暂不可用，稍后再试')
      if (a && a.adId) {
        impressionReqRef.current = newRequestId()
        clickReqRef.current = newRequestId()
        submitAdEvent({
          type: 'impression', adId: a.adId, serveId: a.serveId, slotId,
          requestId: impressionReqRef.current, ownerUid: uid,
        }, { token, uid }).then(outcome => {
          if (alive && outcome.state === 'retry') {
            message.warning('曝光上报暂不可用，已加入重试队列')
          }
        })
      }
    }).catch(() => { if (alive) message.warning('广告服务暂不可用') })
    return () => { alive = false }
  }, [uid, token, slotId, contextTags])

  if (!ad) return null

  const onAdClick = () => {
    if (reported) return
    setReported(true)
    if (!clickReqRef.current) clickReqRef.current = newRequestId()
    submitAdEvent({
      type: 'click', adId: ad.adId, serveId: ad.serveId, slotId,
      requestId: clickReqRef.current, ownerUid: uid,
    }, { token, uid })
      .then(outcome => {
        if (outcome.state === 'accepted') {
          if (outcome.result === 'OK') message.success('已记录点击')
          else message.info('该次点击已记录，无需重复上报')
        } else if (outcome.state === 'retry') {
          message.info('点击上报已排队，网络恢复后会自动重试')
        } else {
          setReported(false)
          message.warning(outcome.error || '点击记录失败，请稍后再点击广告重试')
        }
      })
  }

  if (variant === 'spot') {
    return (
      <Card className="feed-ad feed-ad-spot" size="small" onClick={onAdClick} hoverable role="button" tabIndex={0}
        aria-label={`推广：${ad.title}`}
        onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onAdClick() } }}>
        <div className="feed-spot-top">
          <span className="feed-spot-label">推广 · 小卡</span>
          <span className="feed-spot-source">精选商城</span>
        </div>
        <div className="feed-spot-body">
          <div className="feed-spot-copy">
            <div className="feed-ad-title">{ad.title}</div>
            <div className="feed-match">{ad.matchReason}</div>
            <span className="feed-ad-cta">立即选购 →</span>
          </div>
          {!imgBroken
            ? <img alt={ad.title} src={adCreativeUrl(ad)} className="feed-spot-thumb" loading="lazy" onError={() => setImgBroken(true)} />
            : <div className="feed-spot-thumb feed-spot-img-fallback">商</div>}
        </div>
      </Card>
    )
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

function PostCard({ item, token, onPatch }) {
  const [coverBroken, setCoverBroken] = useState(false)
  const [busyLike, setBusyLike] = useState(false)
  const [busyShare, setBusyShare] = useState(false)
  const [commentOpen, setCommentOpen] = useState(false)
  const [commentText, setCommentText] = useState('')
  const [comments, setComments] = useState([])
  const [commentLoading, setCommentLoading] = useState(false)
  const [commentSending, setCommentSending] = useState(false)

  const showAuthError = (e, fallback) => {
    message.warning(e.response?.data?.error || fallback)
  }
  const toggleLike = () => {
    if (busyLike) return
    setBusyLike(true)
    axios.post(`api/content/${item.id}/like`, { token })
      .then(r => onPatch(item.id, { likes: r.data.likes, likedByMe: r.data.liked }))
      .catch(e => showAuthError(e, '点赞失败，请稍后重试'))
      .finally(() => setBusyLike(false))
  }
  const toggleShare = () => {
    if (busyShare) return
    setBusyShare(true)
    axios.post(`api/content/${item.id}/share`, { token })
      .then(r => onPatch(item.id, { shares: r.data.shares, sharedByMe: r.data.shared }))
      .catch(e => showAuthError(e, '转发失败，请稍后重试'))
      .finally(() => setBusyShare(false))
  }
  const openComments = () => {
    setCommentOpen(true)
    setCommentLoading(true)
    axios.get(`api/content/${item.id}/comments`)
      .then(r => setComments(r.data?.comments || []))
      .catch(() => message.warning('评论加载失败，请稍后重试'))
      .finally(() => setCommentLoading(false))
  }
  const submitComment = () => {
    const text = commentText.trim()
    if (!text) { message.info('请输入评论内容'); return }
    setCommentSending(true)
    axios.post(`api/content/${item.id}/comments`, { token, body: text })
      .then(r => {
        setComments(list => [...list, r.data.comment])
        onPatch(item.id, { comments: r.data.comments })
        setCommentText('')
        message.success('评论已发布')
      })
      .catch(e => showAuthError(e, '评论发布失败，请稍后重试'))
      .finally(() => setCommentSending(false))
  }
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
        <Button type="text" icon={<RetweetOutlined />} loading={busyShare}
          className={item.sharedByMe ? 'is-active' : ''} onClick={toggleShare}>{item.shares ?? 0} 转发</Button>
        <Button type="text" icon={<CommentOutlined />} onClick={openComments}>{item.comments ?? 0} 评论</Button>
        <Button type="text" icon={item.likedByMe ? <HeartFilled /> : <HeartOutlined />} loading={busyLike}
          className={item.likedByMe ? 'is-active' : ''} onClick={toggleLike}>{item.likes ?? 0} 赞</Button>
      </div>
      <Modal title={`评论 · ${item.title}`} open={commentOpen} onCancel={() => setCommentOpen(false)}
        footer={null} destroyOnHidden width={520}>
        <div className="feed-comment-list">
          {commentLoading ? <div className="feed-comment-loading"><Spin /></div>
            : comments.length === 0
              ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有用户评论，来写第一条吧" />
              : comments.map(cm => (
                <div key={cm.id} className="feed-comment-item">
                  <Avatar className="feed-avatar" size={32}>{(cm.username || '微')[0]}</Avatar>
                  <div className="feed-comment-main">
                    <div className="feed-comment-head">
                      <Text strong>{cm.username || '微光用户'}</Text>
                      <Text type="secondary" className="feed-time">{timeAgo(cm.createdAt)}</Text>
                    </div>
                    <div className="feed-comment-body">{cm.body}</div>
                  </div>
                </div>
              ))}
        </div>
        <Divider style={{ margin: '14px 0' }} />
        <Input.TextArea rows={3} maxLength={500} showCount placeholder="说说你的看法…"
          value={commentText} onChange={e => setCommentText(e.target.value)} />
        <div className="feed-comment-actions">
          <Button type="primary" loading={commentSending} onClick={submitComment}>发表评论</Button>
        </div>
      </Modal>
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
  const [sortMode, setSortMode] = useState('latest')
  const [slots, setSlots] = useState([])
  const { token, me, checking, acceptSession, logout } = useIdentitySession('feed_token')
  const effectiveUid = me ? me.uid : ''
  const contextTags = tag && tag !== '全部' ? tag : ''
  const adViewKey = `${me?.uid || ''}|${token || ''}|${q}|${tag}|${page}|${size}|${contextTags}`

  useEffect(() => {
    if (!token || !effectiveUid) return
    startAdEventQueue(() => ({ token, uid: effectiveUid }))
  }, [token, effectiveUid])

  useEffect(() => {
    axios.get('api/content/tags').then(r => setTags(['全部', ...(r.data || [])])).catch(() => {})
  }, [])
  useEffect(() => {
    // 广告位清单（含真实展示版位 placement）；由平台/媒体后端维护，前端只按版位渲染
    axios.get('api/slots').then(r => setSlots(Array.isArray(r.data) ? r.data : [])).catch(() => {})
  }, [])

  const load = () => {
    setLoading(true)
    setError(null)
    axios.get('api/content', {
      params: {
        q: q || undefined,
        tag: tag === '全部' ? undefined : tag,
        page, size,
      },
      headers: token ? { 'X-Token': token } : undefined,
    })
      .then(r => { setContents(r.data?.content || []); setTotal(r.data?.total || 0) })
      .catch(() => setError('加载动态失败，请重试'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, tag, page, size, token])

  const resetPage = (setter) => (value) => { setter(value); setPage(0) }
  const patchItem = (id, patch) => {
    setContents(list => list.map(item => item.id === id ? { ...item, ...patch } : item))
  }
  const displayContents = sortMode === 'hot'
    ? [...contents].sort((a, b) => (b.likes || 0) - (a.likes || 0))
    : contents
  if (checking) return <IdentityLoginLoading site="feed" />
  if (!me) return <IdentityLoginPage site="feed" onSuccess={acceptSession} />

  const hasPlacement = slots.some(s => s.placement)
  const inlineSlots = hasPlacement ? slots.filter(s => s.placement === 'feed-inline') : (slots[0] ? [slots[0]] : [])
  const spotSlots = hasPlacement ? slots.filter(s => s.placement === 'feed-spot') : []

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo"><img className="logo-icon" src="./favicon.svg" alt="" />微光 · 信息流</span>
        <span className="spacer" />
        <div className="site-user">
          <span className="site-user-dot" aria-hidden="true" />
          <span className="site-user-name">{me.username}</span>
          <span className="site-user-uid">{me.uid}</span>
          <Button size="small" onClick={logout}>退出</Button>
        </div>
      </Header>
      <Content className="site-content feed-page">
        <div className="feed-discover">
          <div className="feed-discover-head">
            <div className="feed-intro"><span className="dot" /><Text type="secondary">发现同频的日常</Text></div>
            <Segmented className="feed-sort" value={sortMode} onChange={setSortMode}
              options={[{ label: '最新', value: 'latest' }, { label: '热门', value: 'hot' }]} />
          </div>
          <div className={`feed-stories-row${spotSlots.length ? '' : ' is-single'}`}>
            <div className="feed-stories" aria-label="热门话题">
              {tags.filter(t => t !== '全部').slice(0, 6).map((t, i) => (
                <button type="button" key={t} className={`feed-story ${tag === t ? 'is-active' : ''}`}
                  onClick={() => resetPage(setTag)(t)}>
                  <span className={`feed-story-ring feed-story-ring-${i % 3}`}><span>{t.slice(0, 1)}</span></span>
                  <small>{t}</small>
                </button>
              ))}
            </div>
            {spotSlots.length > 0 && (
              <div className="feed-spot" aria-label="发现页小广告位">
                {spotSlots.map(s => <AdCard key={s.id} uid={effectiveUid} token={token} viewKey={adViewKey} slot={s} contextTags={contextTags} variant="spot" />)}
              </div>
            )}
          </div>
          <div className="feed-filters">
            <Input placeholder="搜索动态 / 作者 / 话题" value={q} onChange={e => resetPage(setQ)(e.target.value)} allowClear style={{ width: 240 }} />
            <Segmented className="feed-tag-filter" value={tag} onChange={resetPage(setTag)} options={tags} />
          </div>
          <div className="feed-trend-strip" aria-label="热门话题标签">
            <span className="feed-trend-label">TRENDING</span>
            {tags.filter(t => t !== '全部').slice(0, 10).map(t => (
              <button type="button" key={t} className={tag === t ? 'is-active' : ''}
                onClick={() => resetPage(setTag)(t)}>#{t}</button>
            ))}
          </div>

          {error ? <ErrorState message={error} onRetry={load} />
            : loading ? (
              <div className="feed-skeleton">
                {Array.from({ length: 3 }).map((_, i) => <Card key={i} style={{ marginBottom: 12 }}><Skeleton active avatar paragraph={{ rows: 3 }} /></Card>)}
              </div>
            )
            : displayContents.length === 0 ? <Empty description="暂无动态，试试放宽筛选" />
            : (
              <>
                <div className="feed-masonry">
                  {displayContents.map((item, idx) => (
                    <React.Fragment key={item.id}>
                      <PostCard item={item} token={token} onPatch={patchItem} />
                      {idx === 0 && inlineSlots.map(s => <AdCard key={s.id} uid={effectiveUid} token={token} viewKey={adViewKey} slot={s} contextTags={contextTags} />)}
                    </React.Fragment>
                  ))}
                </div>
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
        </div>
      </Content>
    </Layout>
  )
}
