import React, { useEffect, useRef, useState } from 'react'
import {
  Layout, Typography, Card, List, Tag, Space, Image, Skeleton, Empty, Divider,
  Button, Select, Input, Segmented, message, Modal, Alert,
} from 'antd'
import axios from 'axios'
import { useIdentitySession, IdentityLoginPage, IdentityLoginLoading } from './IdentityLogin'
import { ErrorState } from './shared'
import { newRequestId, startAdEventQueue, submitAdEvent } from './shared/adEventQueue'

// 同页多个广告位：串行请求广告，并把本页已拿到（即将展示）的广告 id 作为 excludeAdIds
// 传给下一次 serve，避免顶部横幅和右栏等版位重复同一广告（页面级去重）。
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

// 直接端口模式（如 :8083）下，上传素材与商品实拍图由电商后端 :8081 提供；nginx 80 路径/子域名模式保持相对路径
const mediaAssetUrl = (v) => {
  if (typeof v !== 'string' || (!v.startsWith('/uploads/') && !v.startsWith('/products/'))) return v
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${v}`
  return v
}
const adCreativeUrl = (ad) => {
  const c = ad?.creativeUrl
  if (!c) return 'covers/real/tech-01.jpg'
  if (c.startsWith('data:image/')) return c
  return mediaAssetUrl(c)
}

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

const fmtTime = (v) => {
  if (!v) return ''
  const d = new Date(v)
  return isNaN(d.getTime()) ? String(v) : d.toLocaleString('zh-CN', {
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  })
}

/** 广告位：明确「广告」标识、素材加载兜底、曝光/点击上报失败可提示 */
function AdBanner({ uid, token, slot, contextTags = '', variant = 'banner', viewKey = '' }) {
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
    }).catch(() => { if (alive) setAd(null) })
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

  return (
    <Card className={`news-ad${variant === 'rail' ? ' news-ad-rail' : ''}`} size="small" onClick={onAdClick} hoverable role="button" tabIndex={0}
      aria-label={`广告：${ad.title}`}
      onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onAdClick() } }}>
      <div className="news-ad-inner">
        <div className="news-ad-copy">
          <div className="news-ad-top">
            <Text className="news-ad-label">广告 · SPONSORED</Text>
            <Text type="secondary" className="news-ad-sponsor">精选商城 · 官方旗舰店</Text>
          </div>
          <div className="news-title" style={{ fontSize: 18, margin: '4px 0' }}>{ad.title}</div>
          <Paragraph type="secondary" style={{ fontSize: 12, margin: 0 }}>{ad.matchReason}</Paragraph>
          <span className="news-ad-cta">立即选购 →</span>
        </div>
        <div className="news-ad-media">
          {!imgBroken
            ? <img alt={ad.title} src={adCreativeUrl(ad)} className="news-ad-img" onError={() => setImgBroken(true)} />
            : <div className="news-ad-img news-ad-img-fallback">商业资讯</div>}
        </div>
      </div>
    </Card>
  )
}

function NewsItem({ item, index, onOpen }) {
  const [coverBroken, setCoverBroken] = useState(false)
  return (
    <List.Item className={`news-item ${index === 0 ? 'news-item-lead' : ''}`}>
      <div className="news-item-row" role="button" tabIndex={0}
        aria-label={`阅读全文：${item.title}`}
        onClick={() => onOpen(item)}
        onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onOpen(item) } }}>
        <div className="news-item-cover">
          {item.coverUrl && !coverBroken
            ? <img alt="" src={item.coverUrl} loading="lazy" onError={() => setCoverBroken(true)} />
            : <div className="news-cover-fallback">{item.source || '本刊'}</div>}
        </div>
        <div className="news-item-body">
          <div className="news-title" style={{ fontSize: 21, lineHeight: 1.4 }}>
            {index === 0 && <span className="news-lead-flag">头条</span>}{item.title}
          </div>
          <Paragraph type="secondary" ellipsis={{ rows: 2 }} style={{ margin: '8px 0' }}>{item.summary}</Paragraph>
          <Space size={8} wrap className="news-meta">
            <Text type="secondary" className="news-mono">NO.{String(index + 1).padStart(2, '0')}</Text>
            <Text type="secondary" className="news-mono">{fmtTime(item.publishedAt)}</Text>
            <Text type="secondary">作者 {item.author || '编辑部'}</Text>
            <Text type="secondary">来源 {item.source || '本刊'}</Text>
            <Text type="secondary">阅读 {item.views ?? 0}</Text>
          </Space>
          <Space size={4} wrap style={{ marginTop: 8 }}>
            {(item.tags || '').split(',').filter(Boolean).map(t => <Tag key={t}>{t}</Tag>)}
          </Space>
        </div>
      </div>
    </List.Item>
  )
}

export default function App() {
  const [contents, setContents] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [category, setCategory] = useState('全部')
  const [categories, setCategories] = useState(['全部'])
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(5)
  const [detail, setDetail] = useState(null)
  const [slots, setSlots] = useState([])
  const { token, me, checking, acceptSession, logout } = useIdentitySession('news_token')
  const effectiveUid = me ? me.uid : ''
  const contextTags = category && category !== '全部' ? category : ''
  const adViewKey = `${me?.uid || ''}|${token || ''}|${contextTags}`

  useEffect(() => {
    if (!token || !effectiveUid) return
    startAdEventQueue(() => ({ token, uid: effectiveUid }))
  }, [token, effectiveUid])

  useEffect(() => {
    axios.get('api/content/categories').then(r => setCategories(['全部', ...(r.data || [])])).catch(() => {})
  }, [])
  useEffect(() => {
    // 广告位清单（含真实展示版位 placement）；由平台/媒体后端维护，前端只按版位渲染
    axios.get('api/slots').then(r => setSlots(Array.isArray(r.data) ? r.data : [])).catch(() => {})
  }, [])

  const load = () => {
    setLoading(true)
    setError(null)
    axios.get('api/content', { params: {
      q: q || undefined,
      category: category === '全部' ? undefined : category,
      page, size,
    } })
      .then(r => { setContents(r.data?.content || []); setTotal(r.data?.total || 0) })
      .catch(() => setError('加载新闻失败，请重试'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, category, page, size])

  const resetPage = (setter) => (value) => { setter(value); setPage(0) }
  const today = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })
  const hotList = contents.slice(0, 5)
  const editorPick = contents[0]
  // 真实阅读计数：打开详情时按平台登录身份上报一次，并把最新 views 同步回详情与列表
  const openDetail = (item) => {
    setDetail(item)
    if (!item || !token) return
    axios.post(`api/content/${item.id}/view`, { token })
      .then(r => {
        const views = r.data?.views
        if (typeof views !== 'number') return
        setDetail(cur => cur && cur.id === item.id ? { ...cur, views } : cur)
        setContents(list => list.map(c => c.id === item.id ? { ...c, views } : c))
      })
      .catch(e => {
        if (e.response?.status === 401) message.warning('登录已失效，请重新登录后再阅读')
      })
  }
  if (checking) return <IdentityLoginLoading site="news" />
  if (!me) return <IdentityLoginPage site="news" onSuccess={acceptSession} />

  const hasPlacement = slots.some(s => s.placement)
  const topSlots = hasPlacement ? slots.filter(s => s.placement === 'home-top') : (slots[0] ? [slots[0]] : [])
  const rightSlots = hasPlacement ? slots.filter(s => s.placement === 'home-right') : []

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo"><img className="logo-icon" src="./favicon.svg" alt="" />新闻头条</span>
        <span className="spacer" />
        <div className="site-user">
          <span className="site-user-dot" aria-hidden="true" />
          <span className="site-user-name">{me.username}</span>
          <span className="site-user-uid">{me.uid}</span>
          <Button size="small" onClick={logout}>退出</Button>
        </div>
      </Header>
      <Content className="site-content news-page">
        <div className="news-masthead">
          <div className="news-masthead-kicker">Independent · Curated · Daily</div>
          <h1>THE DAILY BRIEF</h1>
          <div className="news-dateline"><span>{today}</span><span>第 01 版 · 今日要闻</span></div>
        </div>
        <div className="news-section-nav" role="tablist" aria-label="新闻栏目">
          <button type="button" className={category === '全部' ? 'is-active' : ''}
            onClick={() => resetPage(setCategory)('全部')}>首页</button>
          {categories.filter(c => c !== '全部').slice(0, 6).map(c => (
            <button type="button" key={c} className={category === c ? 'is-active' : ''}
              onClick={() => resetPage(setCategory)(c)}>{c}</button>
          ))}
        </div>
        {topSlots.map(s => <AdBanner key={s.id} uid={effectiveUid} token={token} viewKey={adViewKey} slot={s} contextTags={contextTags} />)}

        <div className="news-page-grid">
          <main className="news-main-column">
            <Divider orientation="left" plain className="news-column-divider">今日要闻</Divider>
            <div className="news-filters">
              <Input placeholder="搜索标题 / 标签 / 作者" value={q} onChange={e => resetPage(setQ)(e.target.value)} allowClear style={{ width: 240 }} />
              <Segmented value={category} onChange={resetPage(setCategory)} options={categories} />
            </div>

            {error ? <ErrorState message={error} onRetry={load} />
              : loading ? (
                <div className="news-skeleton">
                  {Array.from({ length: 3 }).map((_, i) => <Card key={i} style={{ marginBottom: 12 }}><Skeleton active avatar paragraph={{ rows: 3 }} /></Card>)}
                </div>
              )
              : contents.length === 0 ? <Empty description="没有匹配的新闻，试试放宽筛选条件" />
              : (
                <>
                  <List dataSource={contents} renderItem={(item, i) => <NewsItem item={item} index={i} onOpen={openDetail} />} />
                  <div className="news-pagination">
                    <Text type="secondary">共 {total} 篇报道</Text>
                    <Select value={size} onChange={v => { setSize(v); setPage(0) }} style={{ width: 110 }}
                      options={[{ value: 5, label: '5 / 页' }, { value: 10, label: '10 / 页' }, { value: 20, label: '20 / 页' }]} />
                    <Button disabled={page <= 0} onClick={() => setPage(p => p - 1)}>上一版</Button>
                    <Text>{page + 1} / {Math.max(1, Math.ceil(total / size))}</Text>
                    <Button disabled={(page + 1) * size >= total} onClick={() => setPage(p => p + 1)}>下一版</Button>
                  </div>
                </>
              )}
          </main>

          <aside className="news-sidebar">
            <Card className="news-side-card" title="今日热榜" size="small">
              <ol className="news-hot-list">
                {hotList.map((item, i) => (
                  <li key={item.id} role="button" tabIndex={0}
                    onClick={() => openDetail(item)}
                    onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); openDetail(item) } }}>
                    <b>{String(i + 1).padStart(2, '0')}</b><span>{item.title}</span>
                  </li>
                ))}
              </ol>
            </Card>
            {rightSlots.map(s => <AdBanner key={s.id} uid={effectiveUid} token={token} viewKey={adViewKey} slot={s} contextTags={contextTags} variant="rail" />)}
            {editorPick && (
              <Card className="news-side-card news-editor-pick" title="编辑推荐" size="small">
                <div className="news-pick-cover">
                  {editorPick.coverUrl
                    ? <img src={editorPick.coverUrl} alt="" onError={e => e.currentTarget.classList.add('img-failed')} />
                    : <span>THE DAILY BRIEF</span>}
                </div>
                <b className="news-pick-title" role="button" tabIndex={0}
                  onClick={() => openDetail(editorPick)}
                  onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); openDetail(editorPick) } }}>
                  {editorPick.title}
                </b>
                <p>{editorPick.summary}</p>
              </Card>
            )}
            <Card className="news-side-card news-about-card" title="关于本刊" size="small">
              <p>THE DAILY BRIEF 每日更新，聚焦科技、财经、文化与生活。所有报道均由编辑部整理，广告内容明确标注「赞助」。</p>
              <div className="news-about-meta">NEWSROOM · 24H DESK</div>
            </Card>
          </aside>
        </div>
      </Content>

      <Modal title={null} open={!!detail} onCancel={() => setDetail(null)} footer={null} width={720}
        className="news-detail-modal">
        {detail && <>
          <div className="mag-kicker" style={{ marginBottom: 8 }}>THE DAILY BRIEF · 全文报道</div>
          <Title level={2} className="news-title">{detail.title}</Title>
          <div className="news-meta">
            <Text type="secondary" className="news-mono">{fmtTime(detail.publishedAt)}</Text>
            <Text type="secondary">作者 {detail.author || '编辑部'}</Text>
            <Text type="secondary">来源 {detail.source || '本刊'}</Text>
            <Text type="secondary">阅读 {detail.views ?? 0}</Text>
          </div>
          <Divider style={{ margin: '16px 0' }} />
          {(detail.body || '').split(/\n+/).filter(Boolean).map((para, i) => (
            <Paragraph key={i} className="news-body-p">{para}</Paragraph>
          ))}
          <Space size={4} wrap style={{ marginTop: 12 }}>
            {(detail.tags || '').split(',').filter(Boolean).map(t => <Tag key={t}>{t}</Tag>)}
          </Space>
        </>}
      </Modal>
    </Layout>
  )
}
