import React, { useEffect, useRef, useState } from 'react'
import {
  Layout, Typography, Card, Row, Col, Input, InputNumber, Empty, Skeleton, message,
  Button, Space, Tag, Table, Modal, Form, Upload, Descriptions, Segmented, Select,
} from 'antd'
import { UploadOutlined, ArrowLeftOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons'
import axios from 'axios'
import { useIdentitySession, IdentityLoginPage, IdentityLoginLoading, platformApiBase } from './IdentityLogin'
import MerchantLogin from './MerchantLogin'
import ProductManage from './ProductManage'
import { ErrorState } from './shared'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

const MAX_UPLOAD = 5 * 1024 * 1024
const ALLOWED_EXT = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp']

function ProductCover({ product, index, broken, onFail }) {
  return (
    <div className="product-cover">
      {product.imageUrl && !broken
        ? <img alt={product.name} src={product.imageUrl} loading="lazy" onError={() => onFail(product.id)} />
        : <span className="product-cover-fallback">{product.category}</span>}
      <span className="product-index">{String(index + 1).padStart(2, '0')}</span>
    </div>
  )
}

function ProductList({ onBrowse }) {
  const [products, setProducts] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [cats, setCats] = useState(['全部'])
  const [q, setQ] = useState('')
  const [cat, setCat] = useState('全部')
  const [sort, setSort] = useState('default')
  const [minPrice, setMinPrice] = useState(null)
  const [maxPrice, setMaxPrice] = useState(null)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(12)
  const [failedImages, setFailedImages] = useState(() => new Set())

  useEffect(() => {
    axios.get('api/products/categories').then(r => setCats(['全部', ...(r.data || [])])).catch(() => {})
  }, [])

  const load = () => {
    setLoading(true)
    setError(null)
    const params = {
      q: q || undefined,
      category: cat === '全部' ? undefined : cat,
      tag: undefined,
      sort,
      minPrice: minPrice ?? undefined,
      maxPrice: maxPrice ?? undefined,
      page,
      size,
    }
    axios.get('api/products', { params })
      .then(r => { setProducts(r.data?.content || []); setTotal(r.data?.total || 0) })
      .catch(() => setError('加载商品失败，请重试'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, cat, sort, minPrice, maxPrice, page, size])

  const resetPage = (setter) => (value) => { setter(value); setPage(0) }
  const markImageFailed = (id) => setFailedImages(prev => { const next = new Set(prev); next.add(id); return next })

  const skeleton = (
    <Row gutter={[20, 24]}>
      {Array.from({ length: 8 }).map((_, i) => (
        <Col key={i} xs={24} sm={12} md={8} lg={6}>
          <Card className="product-card"><Skeleton active avatar paragraph={{ rows: 2 }} /></Card>
        </Col>
      ))}
    </Row>
  )

  return (
    <>
      <section className="shop-hero">
        <div className="shop-hero-copy">
          <div className="shop-hero-kicker">FRESH PICKS · 今日精选</div>
          <Title className="shop-hero-title">好物，<em>一眼心动</em></Title>
          <Paragraph className="shop-hero-desc">点击商品查看详情，浏览行为会自动上报平台；媒体站会据此为你推荐更懂你的广告。</Paragraph>
          <div className="shop-hero-perks">
            <span>正品保障</span><span>品质精选</span><span>兴趣推荐</span>
          </div>
        </div>
        <div className="shop-hero-gallery" aria-hidden="true">
          <div className="shop-hero-photo shop-hero-photo-main"><img src="products/real/gadget-01.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} /></div>
          <div className="shop-hero-photo shop-hero-photo-side"><img src="products/real/home-02.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} /></div>
          <div className="shop-hero-photo shop-hero-photo-tiny"><img src="products/real/food-03.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} /></div>
          <div className="shop-hero-gallery-label"><b>FRESH FINDS</b><span>本周精选</span></div>
        </div>
      </section>

      <section className="shop-curation" aria-label="本周专题">
        <article className="shop-curation-item">
          <img src="products/real/home-01.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} />
          <div className="shop-curation-copy">
            <span>01 / LIVING</span><b>让家更有呼吸感</b><small>家居 · 收纳 · 质感日常</small>
          </div>
        </article>
        <article className="shop-curation-item">
          <img src="products/real/gadget-04.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} />
          <div className="shop-curation-copy">
            <span>02 / TECH</span><b>随身数码灵感</b><small>效率 · 影像 · 移动生活</small>
          </div>
        </article>
        <article className="shop-curation-item">
          <img src="products/real/outdoor-03.jpg" alt="" onError={e => e.currentTarget.classList.add('img-failed')} />
          <div className="shop-curation-copy">
            <span>03 / OUTDOOR</span><b>去户外透口气</b><small>出行 · 露营 · 轻装出发</small>
          </div>
        </article>
      </section>

      <section className="shop-toolbar" aria-label="商品筛选">
        <div className="shop-toolbar-row">
          <Input className="shop-search" size="large" prefix={<SearchOutlined />} placeholder="搜索名称 / 品牌 / 标签"
            value={q} onChange={e => resetPage(setQ)(e.target.value)} allowClear />
          <Select value={sort} onChange={resetPage(setSort)} style={{ width: 150 }}
            options={[
              { value: 'default', label: '综合排序' },
              { value: 'priceAsc', label: '价格从低到高' },
              { value: 'priceDesc', label: '价格从高到低' },
              { value: 'salesDesc', label: '销量优先' },
              { value: 'nameAsc', label: '名称排序' },
            ]} />
          <div className="shop-price-group">
            <InputNumber placeholder="最低价" min={0} value={minPrice} onChange={v => resetPage(setMinPrice)(v)} style={{ width: 100 }} />
            <Text type="secondary">—</Text>
            <InputNumber placeholder="最高价" min={0} value={maxPrice} onChange={v => resetPage(setMaxPrice)(v)} style={{ width: 100 }} />
          </div>
        </div>
        <div className="shop-cat-row">
          <Text className="shop-filter-label">商品分类</Text>
          <Segmented value={cat} onChange={resetPage(setCat)} options={cats} />
        </div>
      </section>

      {error ? <ErrorState message={error} onRetry={load} />
        : loading ? skeleton
        : products.length === 0 ? <Empty description="没有匹配的商品，试试放宽筛选条件" />
        : (
          <>
            <Row gutter={[20, 24]} className="shop-grid">
              {products.map((p, i) => (
                <Col key={p.id} xs={24} sm={12} md={8} lg={6}>
                  <Card hoverable className="product-card" role="button" tabIndex={0}
                    aria-label={`查看商品详情：${p.name}`}
                    onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onBrowse(p) } }}
                    onClick={() => onBrowse(p)}
                    cover={<ProductCover product={p} index={i} broken={failedImages.has(p.id)} onFail={markImageFailed} />}>
                    <div className="shop-card-cat">{p.category}</div>
                    <div className="product-name">{p.name}</div>
                    <div className="shop-card-sub">
                      {p.brand || '精选好物'}{p.sales != null ? ` · 已售 ${p.sales}` : ''}
                    </div>
                    <div className="shop-card-bottom">
                      <div className="product-price"><small>¥</small>{Number(p.price).toLocaleString()}</div>
                      <span className="shop-card-cta">查看详情 →</span>
                    </div>
                  </Card>
                </Col>
              ))}
            </Row>
            <div className="shop-pagination">
              <Text type="secondary">共 {total} 件商品</Text>
              <Select value={size} onChange={v => { setSize(v); setPage(0) }} style={{ width: 100 }}
                options={[{ value: 8, label: '8 / 页' }, { value: 12, label: '12 / 页' }, { value: 24, label: '24 / 页' }]} />
              <Button disabled={page <= 0} onClick={() => setPage(p => p - 1)}>上一页</Button>
              <Text>{page + 1} / {Math.max(1, Math.ceil(total / size))}</Text>
              <Button disabled={(page + 1) * size >= total} onClick={() => setPage(p => p + 1)}>下一页</Button>
            </div>
          </>
        )}
    </>
  )
}

function ProductDetail({ product, uid, token, onBack }) {
  const [reportState, setReportState] = useState('pending')
  const [imgBroken, setImgBroken] = useState(false)
  const reportedFor = useRef(null)
  const browse = () => {
    setReportState('pending')
    axios.post('api/browse', { uid, productId: product.id, token })
      .then(() => setReportState('sent'))
      .catch(() => setReportState('error'))
  }
  // 进入详情即自动上报一次；ref 防止 React StrictMode 的双重 effect 重复累加兴趣权重
  useEffect(() => {
    if (reportedFor.current === product.id) return
    reportedFor.current = product.id
    browse()
  }, [product.id])
  return (
    <Card className="detail-card shop-detail" title={<Button type="link" icon={<ArrowLeftOutlined />} onClick={onBack}>返回精选</Button>} extra={<Tag>{product.category}</Tag>}>
      <div className="detail-grid">
        <div className="detail-media">
          {product.imageUrl && !imgBroken
            ? <img alt={product.name} src={product.imageUrl} onError={() => setImgBroken(true)} />
            : <span>{product.category}</span>}
        </div>
        <div className="shop-detail-info">
          <div className="shop-kicker">ITEM · {String(product.id).padStart(3, '0')}</div>
          <Title level={2} className="shop-detail-title">{product.name}</Title>
          <div className="detail-price"><small>¥</small>{Number(product.price).toLocaleString()}</div>
          <div className="shop-detail-perks"><span>正品保障</span><span>品质精选</span><span>极速发货</span></div>
          <Descriptions className="shop-descriptions" column={1} bordered size="small">
            <Descriptions.Item label="分类">{product.category}</Descriptions.Item>
            <Descriptions.Item label="品牌">{product.brand || '—'}</Descriptions.Item>
            <Descriptions.Item label="标签">{product.tags}</Descriptions.Item>
            <Descriptions.Item label="销量">{product.sales ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="商品描述">{product.description || '暂无详细描述'}</Descriptions.Item>
          </Descriptions>
          <div className="shop-detail-actions">
            <Button type="primary" size="large" onClick={browse} loading={reportState === 'pending'} disabled={reportState === 'sent'}>
              {reportState === 'sent' ? '✓ 已自动上报浏览' : reportState === 'error' ? '上报失败，点击重试' : '正在上报浏览…'}
            </Button>
            {reportState === 'sent' && <Text type="success">现在去新闻站/信息流站看相关广告</Text>}
            {reportState === 'error' && <Text type="danger">上报失败，可点击按钮重试</Text>}
          </div>
        </div>
      </div>
    </Card>
  )
}

function AdManage({ token }) {
  const [ads, setAds] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [status, setStatus] = useState('ALL')
  const [report, setReport] = useState([])
  const [tagOptions, setTagOptions] = useState([])
  const [tagsLoading, setTagsLoading] = useState(true)
  const [tagsError, setTagsError] = useState(null)
  const [listLoading, setListLoading] = useState(false)
  const [open, setOpen] = useState(false)
  const [form] = Form.useForm()
  const [uploading, setUploading] = useState(false)
  const [uploadPercent, setUploadPercent] = useState(0)

  const authConfig = { headers: token ? { 'X-Token': token } : undefined }
  const loadAds = () => {
    setListLoading(true)
    axios.get('api/ads', { params: { status, page, size }, ...authConfig })
      .then(r => { setAds(r.data?.content || []); setTotal(r.data?.total || 0) })
      .catch(() => message.error('加载广告列表失败'))
      .finally(() => setListLoading(false))
  }
  const loadReport = () => axios.get('api/ads/report', authConfig).then(r => setReport(r.data || [])).catch(() => {})
  const loadTags = () => {
    setTagsLoading(true); setTagsError(null)
    axios.get('api/ads/tags', authConfig)
      .then(r => {
        const rows = Array.isArray(r.data) ? r.data : []
        setTagOptions(rows.map(t => ({ value: t.tag, label: `${t.tag}（${t.userCount} 位用户）`, userCount: t.userCount })))
      })
      .catch(e => setTagsError(e.response?.data?.error || '加载标签选项失败'))
      .finally(() => setTagsLoading(false))
  }
  const load = () => { loadAds(); loadReport(); loadTags() }
  useEffect(() => { loadAds() }, [status, page, size, token])
  useEffect(() => { loadReport() }, [])
  useEffect(() => { loadTags() }, [])

  const submit = (values) => {
    const payload = {
      ...values,
      targetTags: Array.isArray(values.targetTags) ? values.targetTags.join(',') : values.targetTags,
    }
    axios.post('api/ads', payload, { headers: token ? { 'X-Token': token } : undefined })
      .then(() => { message.success('广告已提交平台审核'); setOpen(false); form.resetFields(); setPage(0); loadAds() })
      .catch(() => message.error('提交失败，请稍后重试'))
  }

  const beforeUpload = (file) => {
    const isImage = file.type && file.type.startsWith('image/')
    const ext = (file.name || '').split('.').pop()?.toLowerCase()
    if (!isImage || !ALLOWED_EXT.includes(ext || '')) { message.error('仅支持 jpg/png/gif/webp/bmp 图片'); return false }
    if (file.size > MAX_UPLOAD) { message.error('图片不能超过 5MB'); return false }
    const fd = new FormData()
    fd.append('file', file)
    setUploading(true)
    setUploadPercent(0)
    axios.post('api/ads/upload', fd, {
      headers: { 'Content-Type': 'multipart/form-data', ...(token ? { 'X-Token': token } : {}) },
      onUploadProgress: e => { if (e.total) setUploadPercent(Math.round(e.loaded * 100 / e.total)) },
    })
      .then(r => { form.setFieldsValue({ creativeUrl: r.data.url }); message.success('素材上传成功') })
      .catch(err => message.error(err.response?.data?.error || '上传失败'))
      .finally(() => { setUploading(false); setUploadPercent(0) })
    return false
  }

  const adColumns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '标题', dataIndex: 'title', ellipsis: true },
    { title: '计费', dataIndex: 'billingType', width: 80 },
    { title: '预算', dataIndex: 'budget', width: 90 },
    { title: '定向标签', dataIndex: 'targetTags', ellipsis: true },
    {
      title: '状态', dataIndex: 'status', width: 100,
      render: s => {
        const labels = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝', PAUSED: '已暂停' }
        const color = s === 'APPROVED' ? 'green' : s === 'REJECTED' ? 'red' : s === 'PAUSED' ? 'blue' : 'orange'
        return <Tag color={color}>{labels[s] || s}</Tag>
      },
    },
    { title: '拒绝原因', dataIndex: 'rejectReason', width: 160, ellipsis: true, render: v => v || <Text type="secondary">—</Text> },
  ]
  const reportColumns = [
    { title: '广告ID', dataIndex: 'adId' },
    { title: '标题', dataIndex: 'title', ellipsis: true },
    { title: '曝光', dataIndex: 'impressions' },
    { title: '点击', dataIndex: 'clicks' },
    { title: 'CTR(%)', dataIndex: 'ctr' },
    { title: '剩余预算', dataIndex: 'budget' },
  ]

  return <>
    <Space style={{ marginBottom: 12 }} wrap>
      <Button type="primary" onClick={() => setOpen(true)}>创建新广告</Button>
      <Button icon={<ReloadOutlined />} onClick={load}>刷新状态</Button>
      <Select value={status} onChange={v => { setStatus(v); setPage(0) }} style={{ width: 150 }}
        options={[
          { value: 'ALL', label: '全部状态' },
          { value: 'PENDING', label: '待审核' },
          { value: 'APPROVED', label: '已通过' },
          { value: 'PAUSED', label: '已暂停' },
          { value: 'REJECTED', label: '已拒绝' },
        ]} />
    </Space>
    <Card title="我的广告" style={{ marginBottom: 16 }}>
      <Table rowKey="id" dataSource={ads} columns={adColumns} loading={listLoading} size="small"
        scroll={{ x: 'max-content' }}
        pagination={{
          current: page + 1, pageSize: size, total,
          showSizeChanger: true, pageSizeOptions: ['5', '10', '20'],
          onChange: (p, s) => { setPage(p - 1); setSize(s) },
        }}
        locale={{ emptyText: <Empty description="还没有广告，创建一条试试" /> }} />
    </Card>
    <Card title="投放数据">
      <Table rowKey="adId" dataSource={report} columns={reportColumns} scroll={{ x: 'max-content' }} pagination={{ pageSize: 10, showSizeChanger: false }} size="small"
        locale={{ emptyText: <Empty description="暂无投放数据" /> }} />
    </Card>
    <Modal title="创建广告" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()} width={560}
      okText="提交审核" cancelText="取消">
      <Form form={form} layout="vertical" onFinish={submit} initialValues={{ billingType: 'CPC', budget: 500, bidPrice: 1 }}>
        <Form.Item name="title" label="广告标题" rules={[{ required: true, message: '请输入标题' }, { max: 60, message: '标题不超过 60 字' }]}>
          <Input placeholder="一句话说明推广内容" />
        </Form.Item>
        <Form.Item name="creativeUrl" label="素材 URL（或上传图片）" rules={[{ required: true, message: '请提供素材地址或上传图片' }]}>
          <Input placeholder="/uploads/xxx.png 或 https://..." />
        </Form.Item>
        <Form.Item label="上传素材">
          <Upload beforeUpload={beforeUpload} maxCount={1} showUploadList={false} accept="image/jpeg,image/png,image/gif,image/webp,image/bmp">
            <Button icon={<UploadOutlined />} loading={uploading}>{uploading ? `上传中 ${uploadPercent}%` : '点击上传图片（≤5MB）'}</Button>
          </Upload>
          {uploading && <div style={{ marginTop: 6 }}><div className="upload-progress"><span style={{ width: `${uploadPercent}%` }} /></div></div>}
        </Form.Item>
        <Form.Item name="targetTags" label="定向标签（可多选）"
          rules={[{ required: true, type: 'array', min: 1, message: '请至少选择一个定向标签' }]}
          extra={tagsError ? (
            <span>{tagsError}，<Button type="link" size="small" style={{ padding: 0, height: 'auto' }} onClick={loadTags} loading={tagsLoading}>重试加载</Button></span>
          ) : `选项来自真实用户兴趣标签库，共 ${tagOptions.length} 个可用标签；可搜索多选`}>
          <Select mode="multiple" showSearch optionFilterProp="label" allowClear maxTagCount="responsive"
            placeholder="选择真实用户兴趣标签（可搜索）" loading={tagsLoading}
            options={tagOptions} notFoundContent={tagsLoading ? '加载中…' : '暂无可选兴趣标签'} />
        </Form.Item>
        <Form.Item name="billingType" label="计费方式"><Segmented options={[{ value: 'CPC', label: 'CPC 按点击' }, { value: 'CPM', label: 'CPM 按千次曝光' }]} /></Form.Item>
        <Form.Item name="budget" label="总预算" rules={[{ required: true, message: '请输入预算' }, { type: 'number', min: 1, max: 1000000, message: '预算需在 1–1,000,000 之间' }]}>
          <InputNumber min={1} max={1000000} style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="bidPrice" label="出价（CPC 每次 / CPM 每千次）" rules={[{ required: true, message: '请输入出价' }, { type: 'number', min: 0.1, max: 10000, message: '出价需在 0.1–10,000 之间' }]}>
          <InputNumber min={0.1} max={10000} step={0.5} style={{ width: '100%' }} />
        </Form.Item>
      </Form>
    </Modal>
  </>
}

const MERCHANT = { id: 'M001', name: '精选商城' }
const MERCHANT_TOKEN_KEY = 'shop_merchant_token'

/** 商家会话：平台账号 merchant（ADVERTISER / memberId=1），token 单独保存，和消费者 shop_token 互不影响。 */
function useMerchantSession() {
  const [token, setToken] = useState(() => localStorage.getItem(MERCHANT_TOKEN_KEY) || '')
  const [me, setMe] = useState(null)
  const [checking, setChecking] = useState(() => !!localStorage.getItem(MERCHANT_TOKEN_KEY))

  useEffect(() => {
    let alive = true
    if (!token) { setMe(null); setChecking(false); return () => { alive = false } }
    setChecking(true)
    axios.get(`${platformApiBase()}/auth/me`, { headers: { 'X-Token': token } })
      .then(r => {
        if (!alive) return
        if (r.data?.ok && r.data.role === 'ADVERTISER' && String(r.data.memberId) === '1') {
          setMe({ username: r.data.username, role: r.data.role, memberId: r.data.memberId })
        } else {
          localStorage.removeItem(MERCHANT_TOKEN_KEY); setToken(''); setMe(null)
        }
      })
      .catch(e => {
        if (!alive) return
        if (e.response?.status === 401) {
          localStorage.removeItem(MERCHANT_TOKEN_KEY); setToken(''); setMe(null)
        }
      })
      .finally(() => { if (alive) setChecking(false) })
    return () => { alive = false }
  }, [token])

  const accept = (data) => {
    localStorage.setItem(MERCHANT_TOKEN_KEY, data.token)
    setToken(data.token)
    setMe({ username: data.username, role: data.role, memberId: data.memberId })
    setChecking(false)
  }
  const logout = () => {
    const currentToken = token || localStorage.getItem(MERCHANT_TOKEN_KEY)
    if (currentToken) {
      axios.post(`${platformApiBase()}/auth/logout`, {}, {
        headers: { 'X-Token': currentToken },
      }).catch(() => {})
    }
    localStorage.removeItem(MERCHANT_TOKEN_KEY)
    setToken(''); setMe(null); setChecking(false)
  }
  return { token, me, checking, accept, logout }
}

export default function App() {
  const [identity, setIdentity] = useState(() => localStorage.getItem('shop_identity') || 'consumer')
  const [tab, setTab] = useState('products')
  const [detail, setDetail] = useState(null)
  const { token, me, checking, acceptSession, logout } = useIdentitySession('shop_token')
  const merchant = useMerchantSession()
  const effectiveUid = me ? me.uid : ''

  useEffect(() => { localStorage.setItem('shop_identity', identity) }, [identity])
  const switchIdentity = (v) => { setIdentity(v); setDetail(null); setTab('products') }

  // 消费者需先登录；商家必须使用平台商家账号（merchant）登录，两套 token 分开
  if (identity === 'consumer' && checking) return <IdentityLoginLoading site="ecommerce" />
  if (identity === 'consumer' && !me) {
    return <IdentityLoginPage site="ecommerce" onSuccess={acceptSession}
      merchantEntry={() => switchIdentity('merchant')} />
  }
  if (identity === 'merchant' && merchant.checking) return <IdentityLoginLoading site="ecommerce" />
  if (identity === 'merchant' && !merchant.me) {
    return <MerchantLogin onSuccess={merchant.accept} onConsumer={() => switchIdentity('consumer')} />
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <div className="shop-announce">
        <b>精选商城 · FRESH FINDS</b>
        <span>登录后浏览商品，平台将根据你的兴趣推荐相关好物</span>
      </div>
      <Header className="site-header shop-header">
        <div className="shop-brand">
          <span className="shop-brand-mark shop-brand-mark-icon" aria-hidden="true"><img src="./favicon.svg" alt="" /></span>
          <span className="shop-brand-copy">
            <span className="shop-brand-name">精选商城</span>
            <span className="shop-brand-sub">FRESH FINDS</span>
          </span>
        </div>
        <span className="spacer" />
        {identity === 'consumer'
          ? <div className="site-user">
              <span className="site-user-dot" aria-hidden="true" />
              <span className="site-user-name">{me.username}</span>
              <span className="site-user-uid">{me.uid}</span>
              <Button size="small" onClick={logout}>退出</Button>
            </div>
          : <Space wrap>
              <Text className="header-text-white">当前商家</Text>
              <Tag color="blue">{MERCHANT.name}（{MERCHANT.id}）</Tag>
              <span className="site-user-name">{merchant.me.username}</span>
              <Button size="small" onClick={merchant.logout}>退出商家</Button>
            </Space>}
      </Header>
      <Content className="site-content">
        {identity === 'consumer' && tab === 'products' && (
          <>
            <div style={{ display: detail ? 'none' : 'block' }}>
              <ProductList onBrowse={setDetail} />
            </div>
            {detail && <ProductDetail product={detail} uid={effectiveUid} token={token} onBack={() => setDetail(null)} />}
          </>
        )}
        {identity === 'merchant' && (
          <div className="shop-merchant">
            <div className="shop-merchant-banner">
              <div>
                <span className="shop-eyebrow">MERCHANT CENTER · 商家后台</span>
                <h3>商家工作台</h3>
                <Text type="secondary">管理商品与广告投放；消费者端会立即看到商品变化。</Text>
              </div>
              <Segmented value={tab} onChange={setTab}
                options={[{ label: '商品管理', value: 'products' }, { label: '广告投放', value: 'ads' }]} />
            </div>
            {tab === 'products' ? <ProductManage token={merchant.token} /> : <AdManage token={merchant.token} />}
          </div>
        )}
      </Content>
    </Layout>
  )
}
