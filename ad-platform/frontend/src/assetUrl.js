/** 平台页面的素材预览地址解析：上传/商品素材由电商后端提供，端口直连时指到 8081。 */
export function assetPreviewUrl(value) {
  if (typeof value !== 'string' || (!value.startsWith('/uploads/') && !value.startsWith('/products/'))) return value || ''
  const { protocol, hostname, port } = window.location
  if (port && port !== '80' && port !== '443') return `${protocol}//${hostname}:8081${value}`
  return value
}

export function isPreviewableImage(value) {
  return typeof value === 'string' && (
    value.startsWith('data:image')
    || /^https?:\/\//.test(value)
    || value.startsWith('/uploads/')
    || value.startsWith('/products/')
  )
}
