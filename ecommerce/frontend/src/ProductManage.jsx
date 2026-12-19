import React, { useEffect, useState } from 'react'
import { Table, Button, Space, Modal, Form, Input, InputNumber, Popconfirm, Card, Typography, App as AntdApp } from 'antd'
import { PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import axios from 'axios'

const { Text } = Typography

/** 电商商家商品管理：列表 + 新增/编辑/删除。写接口带商家 token（shop_merchant_token）。 */
export default function ProductManage({ token }) {
  const { message } = AntdApp.useApp()
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(false)
  const [open, setOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [form] = Form.useForm()

  const load = () => {
    setLoading(true)
    axios.get('api/products')
      .then(r => setRows(Array.isArray(r.data) ? r.data : (r.data?.content || [])))
      .catch(e => message.error(e.response?.data?.error || '加载商品失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [])

  const openCreate = () => { setEditing(null); form.resetFields(); setOpen(true) }
  const openEdit = (record) => { setEditing(record); form.setFieldsValue({ ...record }); setOpen(true) }

  const submit = (values) => {
    setSaving(true)
    const payload = {
      ...values,
      name: (values.name || '').trim(),
      category: (values.category || '').trim(),
      price: Number(values.price),
      sales: values.sales == null ? 0 : Number(values.sales),
    }
    const config = { headers: { 'X-Token': token } }
    const req = editing
      ? axios.put(`api/products/${editing.id}`, payload, config)
      : axios.post('api/products', payload, config)
    req
      .then(() => { message.success(editing ? '商品已更新' : '商品已添加'); setOpen(false); form.resetFields(); load() })
      .catch(e => message.error(e.response?.data?.error || '保存失败，请稍后重试'))
      .finally(() => setSaving(false))
  }

  const remove = (id) => {
    axios.delete(`api/products/${id}`, { headers: { 'X-Token': token } })
      .then(() => { message.success('商品已删除'); load() })
      .catch(e => message.error(e.response?.data?.error || '删除失败，请稍后重试'))
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 64, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '商品', dataIndex: 'name', render: (name, r) => (
      <div>
        <div className="c-strong">{name}</div>
        <div className="text-hint">{r.brand || '—'}</div>
      </div>
    ) },
    { title: '分类', dataIndex: 'category', width: 90 },
    { title: '价格', dataIndex: 'price', width: 100, render: v => <span className="c-mono">¥{Number(v).toLocaleString()}</span> },
    { title: '标签', dataIndex: 'tags', ellipsis: true },
    { title: '销量', dataIndex: 'sales', width: 82, render: v => <span className="c-mono">{v ?? 0}</span> },
    { title: '操作', width: 126, align: 'right', render: (_, r) => (
      <Space size={4}>
        <Button size="small" type="link" onClick={() => openEdit(r)}>编辑</Button>
        <Popconfirm title="删除该商品？" okText="确认删除" cancelText="取消" okButtonProps={{ danger: true }}
          onConfirm={() => remove(r.id)}>
          <Button size="small" type="text" danger>删除</Button>
        </Popconfirm>
      </Space>
    ) },
  ]

  return (
    <div className="product-manage">
      <Space style={{ marginBottom: 12 }} wrap>
        <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>新增商品</Button>
        <Button icon={<ReloadOutlined />} onClick={load}>刷新商品</Button>
        <Text>共 {rows.length} 件商品</Text>
      </Space>
      <Card title="商品管理" extra={<Text type="secondary">新增、编辑、删除商品后，消费者端会立即看到变化</Text>}>
        <Table rowKey="id" dataSource={rows} columns={columns} loading={loading} size="middle"
          scroll={{ x: 'max-content' }}
          pagination={{ pageSize: 10, showSizeChanger: false }} />
      </Card>

      <Modal title={editing ? '编辑商品' : '新增商品'} open={open} onCancel={() => setOpen(false)}
        onOk={() => form.submit()} okText={editing ? '保存修改' : '添加商品'} cancelText="取消"
        confirmLoading={saving} destroyOnHidden width={560}>
        <Form form={form} layout="vertical" onFinish={submit} requiredMark={false}
          initialValues={{ price: 0, sales: 0 }}>
          <Form.Item name="name" label="商品名称" rules={[{ required: true, whitespace: true, message: '请输入商品名称' }, { max: 80, message: '名称不超过 80 字' }]}>
            <Input placeholder="例如：手冲咖啡豆 500g" />
          </Form.Item>
          <Form.Item name="category" label="分类" rules={[{ required: true, whitespace: true, message: '请输入分类' }]}>
            <Input placeholder="例如：食品 / 数码 / 家居" />
          </Form.Item>
          <Space size={12} style={{ width: '100%' }} align="start">
            <Form.Item name="price" label="价格" rules={[{ required: true, message: '请输入价格' }]}>
              <InputNumber min={0} precision={2} addonAfter="元" style={{ width: 170 }} />
            </Form.Item>
            <Form.Item name="sales" label="销量" rules={[{ type: 'number', min: 0, message: '销量需为非负整数' }]}>
              <InputNumber min={0} precision={0} style={{ width: 150 }} />
            </Form.Item>
          </Space>
          <Form.Item name="tags" label="标签（逗号分隔）">
            <Input placeholder="咖啡,食品,饮品" />
          </Form.Item>
          <Form.Item name="brand" label="品牌">
            <Input placeholder="可选" />
          </Form.Item>
          <Form.Item name="imageUrl" label="图片地址（可选）">
            <Input placeholder="可留空；例如 products/5-coffee.webp 或上传后的 /uploads/xxx.png" />
          </Form.Item>
          <Form.Item name="description" label="商品描述">
            <Input.TextArea rows={3} placeholder="可选，供商品详情页展示" />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  )
}
