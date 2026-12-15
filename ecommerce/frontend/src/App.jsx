import React, { useEffect, useState } from 'react'
import { Layout, Menu, Typography, Card, Row, Col, InputNumber, Empty, Spin, message, Button, Space, Tag, Table, Modal, Form, Input, Upload, Descriptions, Select, Segmented } from 'antd'
import { UploadOutlined } from '@ant-design/icons'
import axios from 'axios'
import IdentityLogin, { getToken } from './IdentityLogin'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

function ProductList({ uid, onBrowse }) {
  const [products, setProducts] = useState([])
  const [loading, setLoading] = useState(true)
  useEffect(() => {
    axios.get('api/products').then(r => setProducts(r.data)).catch(() => message.error('加载商品失败')).finally(() => setLoading(false))
  }, [])
  return (
    <>
      <Title level={3}>今日精选</Title>
      <Paragraph type="secondary">点击商品查看详情即上报浏览行为，媒体站据此推荐相关广告。</Paragraph>
      {loading ? <Spin /> : products.length === 0 ? <Empty /> : (
        <Row gutter={[16, 16]}>
          {products.map(p => (
            <Col key={p.id} xs={24} sm={12} md={8} lg={6}>
              <Card hoverable cover={p.imageUrl ? <img alt={p.name} src={p.imageUrl} style={{ height: 160, objectFit: 'cover' }} /> : null} onClick={() => onBrowse(p)}>
                <Card.Meta title={p.name} description={<><Text strong>¥{p.price}</Text><div><Tag>{p.category}</Tag></div></>} />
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
    <Card title={<Button type="link" onClick={onBack}>← 返回商品列表</Button>} extra={<Tag>{product.category}</Tag>}>
      <Descriptions column={1} bordered>
        <Descriptions.Item label="商品名称">{product.name}</Descriptions.Item>
        <Descriptions.Item label="价格">¥{product.price}</Descriptions.Item>
        <Descriptions.Item label="标签">{product.tags}</Descriptions.Item>
      </Descriptions>
      <Space style={{ marginTop: 16 }}>
        <Button type="primary" onClick={browse} disabled={browsed}>{browsed ? '已上报浏览' : '浏览此商品（上报平台）'}</Button>
        {browsed && <Text type="success">现在去新闻站/信息流站（同 uid）看相关广告</Text>}
      </Space>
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
    const fd = new FormData()
    fd.append('file', file)
    setUploading(true)
    axios.post('api/ads/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
      .then(r => { form.setFieldsValue({ creativeUrl: r.data.url }); message.success('素材上传成功'); setUploading(false) })
      .catch(() => { message.error('上传失败'); setUploading(false) })
    return false
  }

  const adColumns = [
    { title: 'ID', dataIndex: 'id' },
    { title: '标题', dataIndex: 'title' },
    { title: '计费', dataIndex: 'billingType' },
    { title: '预算', dataIndex: 'budget' },
    { title: '定向标签', dataIndex: 'targetTags' },
    { title: '状态', dataIndex: 'status', render: s => <Tag color={s === 'APPROVED' ? 'green' : s === 'REJECTED' ? 'red' : 'orange'}>{s}</Tag> },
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
      <Table rowKey="id" dataSource={ads} columns={adColumns} pagination={false} size="small" />
    </Card>
    <Card title="投放数据">
      <Table rowKey="adId" dataSource={report} columns={reportColumns} pagination={false} size="small" />
    </Card>
    <Modal title="创建广告" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()}>
      <Form form={form} layout="vertical" onFinish={submit} initialValues={{ billingType: 'CPC', budget: 500, bidPrice: 1 }}>
        <Form.Item name="title" label="广告标题" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="creativeUrl" label="素材 URL（或上传图片）" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item label="上传素材">
          <Upload beforeUpload={beforeUpload} maxCount={1} showUploadList={false}>
            <Button icon={<UploadOutlined />} loading={uploading}>{uploading ? '上传中' : '点击上传'}</Button>
          </Upload>
        </Form.Item>
        <Form.Item name="targetTags" label="定向标签（逗号分隔）" rules={[{ required: true }]}><Input placeholder="手机,数码,拍照" /></Form.Item>
        <Form.Item name="billingType" label="计费方式"><Select options={[{ value: 'CPC', label: 'CPC 按点击' }, { value: 'CPM', label: 'CPM 按千次曝光' }]} /></Form.Item>
        <Form.Item name="budget" label="总预算"><InputNumber min={1} style={{ width: '100%' }} /></Form.Item>
        <Form.Item name="bidPrice" label="出价（CPC每次 / CPM每千次）"><InputNumber min={0.1} step={0.5} style={{ width: '100%' }} /></Form.Item>
      </Form>
    </Modal>
  </>
}

const MERCHANT = { id: 'M001', name: '精选商城' }

export default function App() {
  const [identity, setIdentity] = useState(() => localStorage.getItem('shop_identity') || 'consumer')
  const [uid, setUid] = useState(() => { const v = localStorage.getItem('shop_uid'); return v && /^U\d{3}$/.test(v) ? v : 'U001' })
  const [tab, setTab] = useState(() => (localStorage.getItem('shop_identity') || 'consumer') === 'merchant' ? 'ads' : 'products')
  const [detail, setDetail] = useState(null)
  const [token, setToken] = useState(() => getToken('shop_token'))
  const [me, setMe] = useState(null)
  const effectiveUid = me ? me.uid : uid

  useEffect(() => { localStorage.setItem('shop_uid', uid) }, [uid])
  useEffect(() => { localStorage.setItem('shop_identity', identity) }, [identity])

  const switchIdentity = (v) => {
    setIdentity(v)
    setDetail(null)
    setTab(v === 'merchant' ? 'ads' : 'products')
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">精选商城</span>
        <Segmented
          value={identity}
          onChange={switchIdentity}
          options={[{ label: '消费者', value: 'consumer' }, { label: '商家', value: 'merchant' }]}
          style={{ marginLeft: 24 }}
        />
        {identity === 'consumer' ? (
          <Menu theme="dark" mode="horizontal" selectedKeys={[tab]} onClick={e => { setTab(e.key); setDetail(null) }}
            style={{ background: 'transparent', marginLeft: 24 }}
            items={[{ key: 'products', label: '商品' }]} />
        ) : (
          <Menu theme="dark" mode="horizontal" selectedKeys={[tab]} onClick={e => { setTab(e.key); setDetail(null) }}
            style={{ background: 'transparent', marginLeft: 24 }}
            items={[{ key: 'ads', label: '我的广告' }]} />
        )}
        <span className="spacer" />
        {identity === 'consumer' ? (
          <Space>
            {!me && <>
              <Text style={{ color: '#fff' }}>演示用户</Text>
              <Select size="small" showSearch getPopupContainer={trigger => trigger.parentElement} value={uid} onChange={setUid} style={{ width: 110 }}
                options={Array.from({ length: 999 }, (_, i) => { const v = 'U' + String(i + 1).padStart(3, '0'); return { value: v, label: v } })} />
            </>}
            <IdentityLogin storageKey="shop_token" onTokenChange={setToken} onIdentity={setMe} />
          </Space>
        ) : (
          <Space>
            <Text style={{ color: '#fff' }}>当前商家</Text>
            <Tag color="blue">{MERCHANT.name}（{MERCHANT.id}）</Tag>
          </Space>
        )}
      </Header>
      <Content className="site-content">
        {identity === 'consumer' && tab === 'products' && (detail
          ? <ProductDetail product={detail} uid={effectiveUid} token={token} onBack={() => setDetail(null)} />
          : <ProductList uid={uid} onBrowse={setDetail} />)}
        {identity === 'merchant' && tab === 'ads' && <AdManage />}
      </Content>
    </Layout>
  )
}
