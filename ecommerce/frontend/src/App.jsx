import React, { useEffect, useState } from 'react'
import { Layout, Typography, Card, Row, Col, InputNumber, Empty, Spin, message, Button, Space, Tag } from 'antd'
import axios from 'axios'

const { Header, Content } = Layout
const { Title, Text, Paragraph } = Typography

export default function App() {
  const [uid, setUid] = useState(() => localStorage.getItem('uid') || 'U001')
  const [products, setProducts] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => { localStorage.setItem('uid', uid) }, [uid])

  useEffect(() => {
    setLoading(true)
    axios.get('/api/products').then(r => setProducts(r.data)).catch(() => message.error('加载商品失败')).finally(() => setLoading(false))
  }, [])

  const openDetail = (id) => {
    window.location.href = `/product/${id}`
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header className="site-header">
        <span className="logo">精选商城</span>
        <span className="spacer" />
        <Space>
          <Text style={{ color: '#fff' }}>演示用户</Text>
          <InputNumber size="small" value={uid} onChange={v => setUid(String(v || 'U001'))} style={{ width: 100 }} />
        </Space>
      </Header>
      <Content className="site-content">
        <Title level={3}>今日精选</Title>
        <Paragraph type="secondary">浏览商品后，访问新闻站或图文站即可看到相关广告（使用同一演示用户）。</Paragraph>
        {loading ? <Spin /> : products.length === 0 ? <Empty /> : (
          <Row gutter={[16, 16]}>
            {products.map(p => (
              <Col key={p.id} xs={24} sm={12} md={8} lg={6}>
                <Card hoverable cover={p.imageUrl ? <img alt={p.name} src={p.imageUrl} style={{ height: 160, objectFit: 'cover' }} /> : null} onClick={() => openDetail(p.id)}>
                  <Card.Meta title={p.name} description={<><Text strong>¥{p.price}</Text><div><Tag>{p.category}</Tag></div></>} />
                </Card>
              </Col>
            ))}
          </Row>
        )}
      </Content>
    </Layout>
  )
}
