import React, { useEffect, useState } from 'react'
import { Card, Typography } from 'antd'
import api from '../api'
import { PageTable, StatusTag } from '../shared/components'
import Dashboard from './Dashboard'

const { Paragraph } = Typography

export default function AdvertiserWorkbench() {
  const [ads, setAds] = useState([])
  const [report, setReport] = useState([])
  useEffect(() => {
    api.get('/advertiser/ads').then(r => setAds(r.data || [])).catch(() => {})
    api.get('/report/ads').then(r => setReport(r.data || [])).catch(() => {})
  }, [])

  const adColumns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: '标题', dataIndex: 'title' },
    { title: '计费', dataIndex: 'billingType', width: 80 },
    { title: '预算', dataIndex: 'budget', width: 90 },
    { title: '定向标签', dataIndex: 'targetTags' },
    { title: '状态', dataIndex: 'status', width: 100, render: s => <StatusTag status={s} /> },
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
    <Dashboard />
    <Card title="我的投放" style={{ marginTop: 16 }}>
      <PageTable rowKey="id" dataSource={ads} columns={adColumns} emptyText="尚无广告，请在电商站创建" pagination={{ pageSize: 10, showSizeChanger: false }} />
      <Paragraph type="secondary" style={{ marginTop: 12 }}>广告在电商站「我的广告」创建并提交审核。</Paragraph>
    </Card>
    <Card title="投放数据" style={{ marginTop: 16 }}>
      <PageTable rowKey="adId" dataSource={report} columns={reportColumns} pagination={{ pageSize: 10, showSizeChanger: false }} />
    </Card>
  </>
}
