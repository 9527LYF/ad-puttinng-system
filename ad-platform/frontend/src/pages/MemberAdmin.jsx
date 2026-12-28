import React, { useEffect, useState } from 'react'
import { Input, Button, Tag, Modal, Form, Popconfirm, Select, App as AntdApp } from 'antd'
import { PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable, ErrorState } from '../shared/components'
import { PageHeader, Panel } from '../components/ui'

export default function MemberAdmin() {
  const { message } = AntdApp.useApp()
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState(false)
  const [saving, setSaving] = useState(false)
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
    setSaving(true)
    try {
      await api.post('/admin/members', values)
      message.success('会员已添加'); setOpen(false); form.resetFields(); load()
    } catch (e) { message.error(e.response?.data?.error || '添加失败') }
    finally { setSaving(false) }
  }
  const remove = (id) => {
    api.delete(`/admin/members/${id}`).then(() => { message.success('已删除'); load() })
      .catch(e => message.error(e.response?.data?.error || '删除失败'))
  }

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 74, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '名称', dataIndex: 'name', render: n => <span className="c-strong">{n}</span> },
    {
      title: '类型', dataIndex: 'type', width: 150,
      render: t => <Tag color={t === 'ECOMMERCE' ? 'blue' : 'green'} className="c-mono">{t}</Tag>,
    },
    {
      title: 'API Key', dataIndex: 'apiKey',
      render: k => <code className="c-key" title={k}>{k}</code>,
    },
    {
      title: '操作', width: 96, align: 'right',
      render: (_, r) => (
        <Popconfirm title="删除该会员？" description="删除后该会员将无法接入平台"
          okText="确认删除" okButtonProps={{ danger: true }} cancelText="取消" onConfirm={() => remove(r.id)}>
          <Button danger size="small" type="text" disabled={[1, 2, 3].includes(r.id)}
            title={[1, 2, 3].includes(r.id) ? '系统内置会员不可删除' : undefined}>删除</Button>
        </Popconfirm>
      ),
    },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="MEMBERS" title="会员管理"
        desc="管理接入平台的电商与媒体会员身份及 API 凭证。"
        actions={<>
          <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setOpen(true)}>新增会员</Button>
        </>} />

      <Panel title="会员列表" hint={`共 ${total} 个会员`}
        extra={
          <Input.Search allowClear placeholder="搜索名称 / 类型" value={q}
            onChange={e => { setQ(e.target.value); setPage(0) }}
            onSearch={() => { setPage(0); load() }} style={{ width: 220 }} />
        }>
        {error ? <ErrorState message={error} onRetry={load} /> : (
          <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns} emptyText="暂无会员"
            scroll={{ x: 760 }}
            pagination={{ current: page + 1, pageSize: 10, total, showSizeChanger: false, onChange: p => setPage(p - 1) }} />
        )}
      </Panel>

      <Modal title="新增会员" open={open} onCancel={() => setOpen(false)}
        onOk={() => form.submit()} okText="确认添加" cancelText="取消" confirmLoading={saving} destroyOnHidden>
        <Form form={form} layout="vertical" onFinish={add} requiredMark={false} preserve={false}>
          <Form.Item name="name" label="名称" rules={[{ required: true, message: '请输入会员名称' }]}>
            <Input placeholder="例如：优选电商 / 晨光新闻" />
          </Form.Item>
          <Form.Item name="type" label="类型" rules={[{ required: true, message: '请选择会员类型' }]}>
            <Select placeholder="选择会员类型" options={[
              { value: 'ECOMMERCE', label: '电商会员（ECOMMERCE）' },
              { value: 'MEDIA', label: '媒体会员（MEDIA）' },
            ]} />
          </Form.Item>
          <Form.Item name="apiKey" label="API Key" rules={[{ required: true, message: '请输入 API Key' }]}>
            <Input className="c-mono" placeholder="接入凭证 Key" />
          </Form.Item>
          <Form.Item name="secret" label="Secret" rules={[{ required: true, message: '请输入 Secret' }]}>
            <Input className="c-mono" placeholder="接入凭证 Secret" />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  )
}
