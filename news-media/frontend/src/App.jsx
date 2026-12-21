import React, { useEffect, useState } from 'react'
import {
  Layout, Typography, Card, List, Tag, Space, Image, Skeleton, Empty, Divider,
  Button, Select, Input, Segmented, message, Modal, Alert,
} from 'antd'
import axios from 'axios'
import { useIdentitySession, IdentityLoginPage, IdentityLoginLoading } from './IdentityLogin'
import { ErrorState } from './shared'

// 直接端口模式（如 :8083）下，上传素材仍由电商后端 :8081 提供；nginx 80 路径/子域名模式保持相对路径
const mediaAssetUrl = (v) => {
  if (typeof v !== 'string' || !v.startsWith('/uploads/')) return v
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${v}`
  return v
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
function AdBanner({ uid, token }) {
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
      const a = r.data.ad
      setAd(a && a.adId ? a : null)
      if (a && a.adId) {
        axios.post('api/events/impression', { adId: a.adId, uid, slotId })
          .catch(() => message.warning('曝光上报暂不可用，已本地记录'))
      }
    }).catch(() => setAd(null))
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
    <Card className="news-ad" size="small" onClick={onAdClick} hoverable role="button" tabIndex={0}
      aria-label={`广告：${ad.title}`}
      onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onAdClick() } }}>
      <div className="news-ad-inner">
        <div style={{ flex: 1, minWidth: 0 }}>
          <Text className="news-ad-label">广告 · SPONSORED</Text>
          <div className="news-title" style={{ fontSize: 18, margin: '4px 0' }}>{ad.title}</div>
          <Paragraph type="secondary" style={{ fontSize: 12, margin: 0 }}>{ad.matchReason}</Paragraph>
        </div>
        {ad.creativeUrl && !imgBroken
            ? <img alt={ad.title} src={mediaAssetUrl(ad.creativeUrl)} className="news-ad-img" onError={() => setImgBroken(true)} />
          : <div className="news-ad-img news-ad-img-fallback">商业资讯</div>}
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
  const { token, me, checking, acceptSession, logout } = useIdentitySession('news_token')
  const effectiveUid = me ? me.uid : ''

  useEffect(() => {
    axios.get('api/content/categories').then(r => setCategories(['全部', ...(r.data || [])])).catch(() => {})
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
  if (checking) return <IdentityLoginLoading site="news" />
  if (!me) return <IdentityLoginPage site="news" onSuccess={acceptSession} />

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">新闻头条</span>
        <span className="spacer" />
        <div className="site-user">
          <span className="site-user-dot" aria-hidden="true" />
          <span className="site-user-name">{me.username}</span>
          <span className="site-user-uid">{me.uid}</span>
          <Button size="small" onClick={logout}>退出</Button>
        </div>
      </Header>
      <Content className="site-content">
        <>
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
          <AdBanner uid={effectiveUid} token={token} />
          <Divider orientation="left" plain style={{ fontFamily: 'var(--font-serif)', fontSize: 20, marginTop: 28 }}>今日要闻</Divider>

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
                <List dataSource={contents} renderItem={(item, i) => <NewsItem item={item} index={i} onOpen={setDetail} />} />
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
        </>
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
