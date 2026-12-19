import React, { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Segmented } from 'antd'
import {
  ReloadOutlined, SafetyCertificateOutlined, RocketOutlined, TeamOutlined,
  UserOutlined, ArrowRightOutlined, CalendarOutlined,
} from '@ant-design/icons'
import api from '../api'
import TrendChart from '../components/TrendChart'
import { PageHeader, Panel, MetricCard, AdStatus, BillingTag } from '../components/ui'
import { ErrorState } from '../shared/components'
import { fmtInt, fmtMoney, fmtCtr, fmtTime } from '../components/format'

/** 管理员数据总览：汇总投放指标、近 7 日趋势、运营待办与待审核广告 */
export default function Overview() {
  const navigate = useNavigate()
  const [summary, setSummary] = useState(null)
  const [series, setSeries] = useState([])
  const [metric, setMetric] = useState('impressions')
  const [pending, setPending] = useState([])
  const [counts, setCounts] = useState({ ads: null, members: null, users: null })
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)

  const load = () => {
    setError(null)
    setLoading(true)
    Promise.allSettled([
      api.get('/report/summary'),
      api.get('/report/timeseries', { params: { days: 7 } }),
      api.get('/admin/ads/pending'),
      api.get('/admin/ads/all'),
      api.get('/admin/members', { params: { page: 0, size: 1 } }),
      api.get('/identity/users'),
    ]).then(([s, t, p, a, m, u]) => {
      if (s.status === 'fulfilled') setSummary(s.value.data)
      else setError(s.reason?.response?.data?.error || '加载汇总失败')
      if (t.status === 'fulfilled') setSeries(t.value.data || [])
      if (p.status === 'fulfilled') setPending(p.value.data || [])
      if (a.status === 'fulfilled') {
        const d = a.value.data
        setCounts(c => ({ ...c, ads: Array.isArray(d) ? d.length : (d?.total ?? 0) }))
      }
      if (m.status === 'fulfilled') setCounts(c => ({ ...c, members: m.value.data?.total ?? 0 }))
      if (u.status === 'fulfilled') {
        const d = u.value.data
        setCounts(c => ({ ...c, users: Array.isArray(d) ? d.length : 0 }))
      }
    }).finally(() => setLoading(false))
  }
  useEffect(() => { load() }, [])

  if (error) {
    return (
      <div className="c-stack">
        <PageHeader kicker="OVERVIEW · 运营总览" title="数据总览" desc="平台投放表现、审核待办与业务规模一览。" />
        <ErrorState message={error} onRetry={load} />
      </div>
    )
  }

  const summaryLoading = loading || !summary
  const { activeAds, settlements } = summary || {}

  return (
    <div className="c-stack">
      <PageHeader kicker="OVERVIEW · 运营总览" title="数据总览"
        desc="平台投放表现、审核待办与业务规模一览。"
        actions={<>
          <span className="c-chip-note"><CalendarOutlined />近 7 天</span>
          <Button type="primary" icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新数据</Button>
        </>} />

      <div className="c-metrics">
        <MetricCard label="曝光次数" en="IMPRESSIONS" tone="cyan" loading={summaryLoading}
          value={fmtInt(summary?.impressions)} foot="平台累计广告曝光次数" />
        <MetricCard label="点击次数" en="CLICKS" tone="violet" loading={summaryLoading}
          value={fmtInt(summary?.clicks)} foot="平台累计有效点击次数" />
        <MetricCard label="点击率 CTR" en="CTR" tone="green" loading={summaryLoading}
          value={fmtCtr(summary?.ctr)} suffix="%" foot="点击量 / 曝光量" />
        <MetricCard label="累计消耗" en="SPEND" tone="amber" loading={summaryLoading}
          value={fmtMoney(summary?.spend)} foot="累计结算金额" />
      </div>

      <div className="c-overview-grid">
        <Panel title="投放趋势"
          hint={summaryLoading ? '加载中…' : `近 7 日曝光与点击变化 · 在投广告 ${activeAds ?? 0} 个 · 结算单 ${settlements ?? 0} 条`}
          extra={
            <Segmented value={metric} onChange={setMetric}
              options={[{ label: '曝光', value: 'impressions' }, { label: '点击', value: 'clicks' }]} />
          }>
          <TrendChart rows={series} metric={metric} height={260} />
        </Panel>

        <Panel title="运营待办" hint="需要你关注的 4 项事务" extra={<span className="c-panel-meta">TO-DO / 04</span>}>
          <div className="c-ops-list">
            <button type="button" className="c-ops-row" onClick={() => navigate('/review')}>
              <span className="c-ops-icon tone-amber"><SafetyCertificateOutlined /></span>
              <div>
                <div className="c-ops-label">待审核广告</div>
                <div className="c-ops-value is-accent">{loading ? '—' : pending.length}</div>
              </div>
              <ArrowRightOutlined className="c-ops-arrow" />
            </button>
            <button type="button" className="c-ops-row" onClick={() => navigate('/ads')}>
              <span className="c-ops-icon"><RocketOutlined /></span>
              <div>
                <div className="c-ops-label">广告计划总数</div>
                <div className="c-ops-value">{counts.ads ?? '—'}</div>
              </div>
              <ArrowRightOutlined className="c-ops-arrow" />
            </button>
            <button type="button" className="c-ops-row" onClick={() => navigate('/members')}>
              <span className="c-ops-icon"><TeamOutlined /></span>
              <div>
                <div className="c-ops-label">会员总数</div>
                <div className="c-ops-value">{counts.members ?? '—'}</div>
              </div>
              <ArrowRightOutlined className="c-ops-arrow" />
            </button>
            <button type="button" className="c-ops-row" onClick={() => navigate('/interests')}>
              <span className="c-ops-icon"><UserOutlined /></span>
              <div>
                <div className="c-ops-label">注册用户</div>
                <div className="c-ops-value">{counts.users ?? '—'}</div>
              </div>
              <ArrowRightOutlined className="c-ops-arrow" />
            </button>
          </div>
          <div className="c-ops-foot">
            <span>点击即可跳转对应模块</span>
            <button type="button" className="c-textlink" onClick={() => navigate('/review')}>
              查看全部<ArrowRightOutlined />
            </button>
          </div>
        </Panel>
      </div>

      <Panel title="待审核广告" hint="按提交顺序展示最新待审内容" flush
        extra={<Button type="text" onClick={() => navigate('/review')}>全部审核 <ArrowRightOutlined /></Button>}>
        {pending.length === 0 ? (
          <div className="c-empty">当前没有待审核的广告</div>
        ) : (
          <div className="c-table-wrap">
            <table className="c-data-table c-pending-table">
              <thead>
                <tr>
                  <th>广告</th>
                  <th>计费方式</th>
                  <th>预算</th>
                  <th>定向标签</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {pending.slice(0, 4).map(ad => (
                  <tr key={ad.id}>
                    <td>
                      <div className="c-ad-cell">
                        <div className="c-ad-mark">{(ad.title || '广').slice(0, 1)}</div>
                        <div>
                          <div className="c-ad-title">{ad.title || '未命名广告'}</div>
                          <div className="c-ad-sub">#{ad.id}{ad.createdAt ? ` · ${fmtTime(ad.createdAt)}` : ''}</div>
                        </div>
                      </div>
                    </td>
                    <td><BillingTag type={ad.billingType} /></td>
                    <td><span className="c-mono">{fmtMoney(ad.budget)}</span></td>
                    <td>
                      <div className="c-td-tags">
                        {(ad.targetTags || '').split(',').map(t => t.trim()).filter(Boolean).slice(0, 4).map(t => (
                          <span key={t} className="c-tag-chip">{t}</span>
                        ))}
                      </div>
                    </td>
                    <td><AdStatus status={ad.status} /></td>
                    <td><Button size="small" onClick={() => navigate('/review')}>审核</Button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  )
}
