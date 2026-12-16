import React, { useEffect, useState } from 'react'
import { Layout, Typography, Card, Row, Col, InputNumber, Empty, Spin, message, Button, Space, Tag, Table, Modal, Form, Input, Upload, Descriptions, Segmented } from 'antd'
import { UploadOutlined, ArrowLeftOutlined } from '@ant-design/icons'
import axios from 'axios'
import IdentityLogin, { getToken, LoginPrompt } from './IdentityLogin'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

function ProductList({ onBrowse }) {
  const [products, setProducts] = useState([])
  const [loading, setLoading] = useState(true)
  const [q, setQ] = useState('')
  const [cat, setCat] = useState('全部')
  useEffect(() => {
    axios.get('api/products').then(r => setProducts(r.data)).catch(() => message.error('加载商品失败')).finally(() => setLoading(false))
  }, [])
  const cats = ['全部', ...Array.from(new Set(products.map(p => p.category)))]
  const shown = products.filter(p =>
    (cat === '全部' || p.category === cat) &&
    (!q || p.name.toLowerCase().includes(q.toLowerCase()) || (p.tags || '').toLowerCase().includes(q.toLowerCase()))
  )
  return (
    <>
      <div className="mag-head">
        <div>
          <div className="mag-kicker">CURATED SELECTION · 精选</div>
          <Title className="mag-title">今日精选</Title>
          <Paragraph type="secondary">点击商品查看详情即上报浏览行为，媒体站据此推荐相关广告。</Paragraph>
        </div>
        <div className="mag-filters">
          <Input placeholder="搜索商品 / 标签" value={q} onChange={e => setQ(e.target.value)} allowClear style={{ width: 200 }} />
          <Segmented value={cat} onChange={setCat} options={cats} />
        </div>
      </div>
      {loading ? <div style={{ textAlign: 'center', padding: 48 }}><Spin /></div> : shown.length === 0 ? <Empty description="没有匹配的商品" /> : (
        <Row gutter={[20, 24]}>
          {shown.map((p, i) => (
            <Col key={p.id} xs={24} sm={12} md={8} lg={6}>
              <Card hoverable className="product-card" cover={
                <div className="product-cover">
                  {p.imageUrl
                    ? <img alt={p.name} src={p.imageUrl} loading="lazy"
                        onError={e => { e.currentTarget.style.display = 'none' }} />
                    : <span className="product-cover-fallback">{p.category}</span>}
                  <span className="product-index">{String(i + 1).padStart(2, '0')}</span>
                </div>
              } onClick={() => onBrowse(p)}>
                <Card.Meta title={<span className="product-name">{p.name}</span>}
                  description={
                    <>
                      <div className="product-price">¥{Number(p.price).toLocaleString()}</div>
                      <div><Tag color="default">{p.category}</Tag></div>
                    </>
                  } />
              </Card>
            </Col>
          ))}
        </Row>
      )}
    </>
  )
}

function ProductDetail({ product, uid, token, onBack }) {
  const [browsed, setBrowsed] = useState(false)
  const browse = () => {
    axios.post('api/browse', { uid, productId: product.id, token })
      .then(r => { setBrowsed(true); message.success(r.data?.identifiedBy === 'token' ? '已按登录身份上报浏览行为' : '浏览行为已上报平台') })
      .catch(() => message.error('上报失败'))
  }
  return (
    <Card className="detail-card" title={<Button type="link" icon={<ArrowLeftOutlined />} onClick={onBack}>返回精选</Button>} extra={<Tag>{product.category}</Tag>}>
      <div className="detail-grid">
        <div className="detail-media">
          {product.imageUrl
            ? <img alt={product.name} src={product.imageUrl} onError={e => { e.currentTarget.style.display = 'none' }} />
            : <span>{product.category}</span>}
        </div>
        <div>
          <div className="mag-kicker">ITEM · {String(product.id).padStart(3, '0')}</div>
          <Title level={2} className="mag-title">{product.name}</Title>
          <div className="detail-price">¥{Number(product.price).toLocaleString()}</div>
          <Descriptions column={1} bordered size="small" style={{ marginTop: 20 }}>
            <Descriptions.Item label="分类">{product.category}</Descriptions.Item>
            <Descriptions.Item label="标签">{product.tags}</Descriptions.Item>
          </Descriptions>
          <Space style={{ marginTop: 20 }}>
            <Button type="primary" onClick={browse} disabled={browsed}>{browsed ? '✓ 已上报浏览' : '浏览此商品（上报平台）'}</Button>
            {browsed && <Text type="success">现在去新闻站/信息流站看相关广告</Text>}
          </Space>
        </div>
      </div>
    </Card>
  )
}

function AdManage() {
  const [ads, setAds] = useState([])
  const [report, setReport] = useState([])
  const [open, setOpen] = useState(false)
  const [form] = Form.useForm()
  const [uploading, setUploading] = useState(false)

  const load = () => {
    axios.get('api/ads').then(r => setAds(r.data)).catch(() => {})
    axios.get('api/ads/report').then(r => setReport(r.data)).catch(() => {})
  }
  useEffect(() => { load() }, [])

  const submit = (values) => {
    axios.post('api/ads', values).then(() => { message.success('广告已提交平台审核'); setOpen(false); form.resetFields(); load() }).catch(() => message.error('提交失败'))
  }
  const beforeUpload = (file) => {
    const isImage = file.type && file.type.startsWith('image/')
    if (!isImage) { message.error('仅支持图片格式'); return false }
    if (file.size > 5 * 1024 * 1024) { message.error('图片不能超过 5MB'); return false }
    const fd = new FormData()
    fd.append('file', file)
    setUploading(true)
    axios.post('api/ads/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
      .then(r => { form.setFieldsValue({ creativeUrl: r.data.url }); message.success('素材上传成功'); setUploading(false) })
      .catch(() => { message.error('上传失败'); setUploading(false) })
    return false
  }

  const adColumns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '标题', dataIndex: 'title' },
    { title: '计费', dataIndex: 'billingType', width: 80 },
    { title: '预算', dataIndex: 'budget', width: 90 },
    { title: '定向标签', dataIndex: 'targetTags' },
    { title: '状态', dataIndex: 'status', width: 100, render: s => <Tag color={s === 'APPROVED' ? 'green' : s === 'REJECTED' ? 'red' : 'orange'}>{s}</Tag> },
    { title: '拒绝原因', dataIndex: 'rejectReason' },
  ]
  const reportColumns = [
    { title: '广告ID', dataIndex: 'adId' },
    { title: '标题', dataIndex: 'title' },
    { title: '曝光', dataIndex: 'impressions' },
    { title: '点击', dataIndex: 'clicks' },
    { title: 'CTR(%)', dataIndex: 'ctr' },
    { title: '剩余预算', dataIndex: 'budget' },
  ]

  return <>
    <Space style={{ marginBottom: 12 }}>
      <Button type="primary" onClick={() => setOpen(true)}>创建新广告</Button>
      <Button onClick={load}>刷新状态</Button>
    </Space>
    <Card title="我的广告" style={{ marginBottom: 16 }}>
      <Table rowKey="id" dataSource={ads} columns={adColumns} pagination={{ pageSize: 10, showSizeChanger: false }} size="small" />
    </Card>
    <Card title="投放数据">
      <Table rowKey="adId" dataSource={report} columns={reportColumns} pagination={{ pageSize: 10, showSizeChanger: false }} size="small" />
    </Card>
    <Modal title="创建广告" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()} width={560}>
      <Form form={form} layout="vertical" onFinish={submit} initialValues={{ billingType: 'CPC', budget: 500, bidPrice: 1 }}>
        <Form.Item name="title" label="广告标题" rules={[{ required: true, message: '请输入标题' }]}><Input /></Form.Item>
        <Form.Item name="creativeUrl" label="素材 URL（或上传图片）" rules={[{ required: true, message: '请提供素材' }]}><Input /></Form.Item>
        <Form.Item label="上传素材">
          <Upload beforeUpload={beforeUpload} maxCount={1} showUploadList={false} accept="image/*">
            <Button icon={<UploadOutlined />} loading={uploading}>{uploading ? '上传中' : '点击上传图片（≤5MB）'}</Button>
          </Upload>
        </Form.Item>
        <Form.Item name="targetTags" label="定向标签（逗号分隔）" rules={[{ required: true, message: '请输入定向标签' }]}><Input placeholder="手机,数码,拍照" /></Form.Item>
        <Form.Item name="billingType" label="计费方式"><Segmented options={[{ value: 'CPC', label: 'CPC 按点击' }, { value: 'CPM', label: 'CPM 按千次曝光' }]} /></Form.Item>
        <Form.Item name="budget" label="总预算" rules={[{ required: true }]}><InputNumber min={1} max={1000000} style={{ width: '100%' }} /></Form.Item>
        <Form.Item name="bidPrice" label="出价（CPC每次 / CPM每千次）" rules={[{ required: true }]}><InputNumber min={0.1} max={10000} step={0.5} style={{ width: '100%' }} /></Form.Item>
      </Form>
    </Modal>
  </>
}

const MERCHANT = { id: 'M001', name: '精选商城' }

export default function App() {
  const [identity, setIdentity] = useState(() => localStorage.getItem('shop_identity') || 'consumer')
  const [tab, setTab] = useState(() => (localStorage.getItem('shop_identity') || 'consumer') === 'merchant' ? 'ads' : 'products')
  const [detail, setDetail] = useState(null)
  const [token, setToken] = useState(() => getToken('shop_token'))
  const [me, setMe] = useState(null)
  const effectiveUid = me ? me.uid : ''

  useEffect(() => { localStorage.setItem('shop_identity', identity) }, [identity])
  const switchIdentity = (v) => { setIdentity(v); setDetail(null); setTab(v === 'merchant' ? 'ads' : 'products') }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">精选商城</span>
        <Segmented value={identity} onChange={switchIdentity} options={[{ label: '消费者', value: 'consumer' }, { label: '商家', value: 'merchant' }]} style={{ marginLeft: 24 }} />
        <span className="spacer" />
        {identity === 'consumer'
          ? <IdentityLogin storageKey="shop_token" onTokenChange={setToken} onIdentity={setMe} />
          : <Space><Text className="header-text-white">当前商家</Text><Tag color="blue">{MERCHANT.name}（{MERCHANT.id}）</Tag></Space>}
      </Header>
      <Content className="site-content">
        {identity === 'consumer' && tab === 'products' && (!me
          ? <LoginPrompt feature="商品（记录浏览行为）" />
          : (detail
            ? <ProductDetail product={detail} uid={effectiveUid} token={token} onBack={() => setDetail(null)} />
            : <ProductList onBrowse={setDetail} />))}
        {identity === 'merchant' && tab === 'ads' && <AdManage />}
      </Content>
    </Layout>
  )
}
