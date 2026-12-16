#!/usr/bin/env node
// 把 shared/frontend/ 的共享源码同步到四个站点的 frontend/src/shared/。
// 为什么需要副本：Docker 构建上下文是各站点目录（build: ./xxx，Dockerfile 只 COPY frontend/），
// 站点镜像拿不到仓库根的 shared/，所以把共享源码复制进每个 frontend/src/shared/ 随镜像一起构建。
// 修改共享源码后运行：node scripts/sync-frontend-shared.mjs
import { readdirSync, copyFileSync, mkdirSync, existsSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = dirname(dirname(fileURLToPath(import.meta.url)))
const src = join(root, 'shared', 'frontend')
const sites = ['ad-platform', 'ecommerce', 'news-media', 'feed-media']
const files = readdirSync(src).filter(f => !f.startsWith('.'))

if (files.length === 0) {
  console.error('shared/frontend/ 为空，终止同步')
  process.exit(1)
}

for (const site of sites) {
  const dest = join(root, site, 'frontend', 'src', 'shared')
  if (!existsSync(join(root, site, 'frontend', 'src'))) {
    console.error(`跳过 ${site}：src 目录不存在`)
    continue
  }
  mkdirSync(dest, { recursive: true })
  for (const f of files) copyFileSync(join(src, f), join(dest, f))
  console.log(`同步完成: ${site}/frontend/src/shared/  (${files.length} 个文件)`)
}
