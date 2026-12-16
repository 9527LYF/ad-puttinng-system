// 四站通用 UI 组件：状态标签、加载/空/错误三态、错误边界、分页表格。由同步脚本复制到各站 src/shared/。
import React from 'react'
import { Tag, Spin, Empty, Alert, Button, Table } from 'antd'

export function StatusTag({ status }) {
  const color = status === 'APPROVED' ? 'green' : status === 'REJECTED' ? 'red' : 'orange'
  return <Tag color={color}>{status}</Tag>
}

export function LoadingState({ tip = '加载中' }) {
  return <div style={{ textAlign: 'center', padding: 32 }}><Spin tip={tip} /></div>
}

export function ErrorState({ message = '加载失败', onRetry }) {
  return <Alert type="error" message={message}
    action={onRetry ? <Button size="small" onClick={onRetry}>重试</Button> : null} />
}

/** 统一三态：loading / error / empty 都不命中时渲染 children */
export function PageState({ loading, error, empty, onRetry, emptyText = '暂无数据', children }) {
  if (loading) return <LoadingState />
  if (error) return <ErrorState message={typeof error === 'string' ? error : '加载失败'} onRetry={onRetry} />
  if (empty) return <Empty description={emptyText} />
  return children
}

/** 表格统一空态与加载态，pagination 默认开启（调用方可覆盖） */
export function PageTable({ loading, emptyText = '暂无数据', pagination = { pageSize: 10, showSizeChanger: false }, dataSource = [], ...rest }) {
  return <Table
    rowKey="id"
    loading={loading}
    dataSource={dataSource}
    pagination={pagination}
    locale={{ emptyText: <Empty description={emptyText} /> }}
    {...rest}
  />
}

export class ErrorBoundary extends React.Component {
  constructor(props) { super(props); this.state = { error: null } }
  static getDerivedStateFromError(error) { return { error } }
  componentDidCatch(error, info) { console.error('页面渲染异常', error, info) }
  render() {
    if (this.state.error) {
      return <Alert type="error" message="页面出错了"
        description={String(this.state.error?.message || this.state.error)}
        action={<Button size="small" onClick={() => this.setState({ error: null })}>重试</Button>} />
    }
    return this.props.children
  }
}
