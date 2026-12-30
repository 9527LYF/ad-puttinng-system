import React, { useEffect, useState } from 'react'
import { Button, Tag } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import api from '../api'
import { PageTable } from '../shared/components'
import { PageHeader, Panel } from '../components/ui'
import { fmtTime } from '../components/format'

const MEDIA_LABEL = { 2: '新闻头条', 3: '微光信息流' }
const PLACEMENT_LABEL = { 'home-top': '首页顶部横幅', 'home-right': '首页右栏', 'feed-inline': '信息流原生卡片', 'feed-spot': '发现页小广告位' }

/** 管理员只读查看各媒体登记到平台的广告位（媒体主在各媒体站管理自己的广告位） */
export default function SlotAdmin() {
  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)

  const load = () => {
    setLoading(true)
    api.get('/admin/slots')
      .then(r => setRows(Array.isArray(r.data) ? r.data : []))
      .catch(e => { setRows([]); console.warn('加载广告位失败：', e.response?.data?.error || e.message) })
      .finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [])

  const columns = [
    { title: 'ID', dataIndex: 'id', width: 70, render: id => <span className="c-mono c-dim">#{id}</span> },
    { title: '平台广告位 ID', dataIndex: 'slotKey', render: v => <span className="c-mono">{v}</span> },
    {
      title: '所属媒体', dataIndex: 'mediaMemberId', width: 140,
      render: id => <span>{MEDIA_LABEL[id] || `媒体 #${id}`}</span>,
    },
    { title: '名称', dataIndex: 'name', render: v => <span className="c-strong">{v}</span> },
    { title: '展示规格', dataIndex: 'size', width: 176 },
    {
      title: '展示位置', dataIndex: 'placement', width: 140,
      render: v => PLACEMENT_LABEL[v] || <span className="c-dim">未绑定版位</span>,
    },
    {
      title: '状态', dataIndex: 'enabled', width: 92,
      render: v => <Tag color={v === false ? 'default' : 'green'}>{v === false ? '停用' : '启用'}</Tag>,
    },
    {
      title: '最近同步', dataIndex: 'updatedAt', width: 168,
      render: t => <span className="c-mono c-dim" style={{ fontSize: 12 }}>{fmtTime(t)}</span>,
    },
  ]

  return (
    <div className="c-stack">
      <PageHeader kicker="PLACEMENTS" title="广告位管理"
        desc="媒体站登记到平台的广告位及其归属。媒体主在广告平台选择展示位置新增广告单元、改名或启停；规格由展示位置自动决定，平台只读查看。"
        actions={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新数据</Button>} />

      <Panel title="已登记广告位" hint={`共 ${rows.length} 个 · 归属媒体会员登记`} flush>
        <div className="c-table-wrap">
          <PageTable loading={loading} rowKey="id" dataSource={rows} columns={columns}
            scroll={{ x: 1000 }} emptyText="暂无媒体登记的广告位"
            pagination={{ pageSize: 10, showSizeChanger: false }} />
        </div>
      </Panel>
    </div>
  )
}
