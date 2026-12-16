import React, { useEffect, useState } from 'react'
import { Card, Table, Input, Button, Space, Tag, Modal, Form, message } from 'antd'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'

export default function MemberAdmin() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState(false)
  const [form] = Form.useForm()

  const load = () => {
    setLoading(true); setError(null)
    api.get('/admin/members', { params: { q, page, size: 10 } })
      .then(r => { setRows(r.data.content || []); setTotal(r.data.total || 0) })
      .catch(e => setError(e.response?.data?.error || '加载会员失败'))
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [q, page])

  const add = async (values) => {
    try {
      await api.post('/admin/members', values)
      message.success('会员已添加'); setOpen(false); form.resetFields(); load()
    } catch (e) { message.error(e.response?.data?.error || '添加失败') }
  }
  const remove = (id) => {
    api.delete(`/admin/members/${id}`).then(() => { message.success('已删除'); load() })
      .catch(() => message.error('删除失败'))
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '名称', dataIndex: 'name' },
    { title: '类型', dataIndex: 'type', render: t => <Tag color={t === 'ECOMMERCE' ? 'blue' : 'green'}>{t}</Tag> },
    { title: 'API Key', dataIndex: 'apiKey' },
    { title: '操作', width: 90, render: (_, r) => <Button danger size="small" onClick={() => remove(r.id)}>删除</Button> },
  ]

  return <Card title="会员管理（电商与媒体）" extra={
    <Space>
      <Input.Search allowClear placeholder="搜索名称/类型" value={q} onChange={e => { setQ(e.target.value); setPage(0) }}
        onSearch={() => { setPage(0); load() }} style={{ width: 200 }} />
      <Button type="primary" onClick={() => setOpen(true)}>新增会员</Button>
    </Space>
  }>
    {error ? <ErrorState message={error} onRetry={load} /> : (
      <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns} emptyText="暂无会员"
        pagination={{ current: page + 1, pageSize: 10, total, showSizeChanger: false, onChange: p => setPage(p - 1) }} />
    )}
    <Modal title="新增会员" open={open} onCancel={() => setOpen(false)} onOk={() => form.submit()}>
      <Form form={form} layout="vertical" onFinish={add}>
        <Form.Item name="name" label="名称" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="type" label="类型" rules={[{ required: true }]}>
          <Input placeholder="ECOMMERCE 或 MEDIA" />
        </Form.Item>
        <Form.Item name="apiKey" label="API Key" rules={[{ required: true }]}><Input /></Form.Item>
        <Form.Item name="secret" label="Secret" rules={[{ required: true }]}><Input /></Form.Item>
      </Form>
    </Modal>
  </Card>
}
