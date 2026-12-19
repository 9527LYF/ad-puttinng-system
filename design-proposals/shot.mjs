// 用本机 Chrome 无头模式给设计样机拍全页截图（仅用于方案预览，不参与产品构建）
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const chrome = process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const port = 9347
const profile = path.join(here, '.chrome-profile-shot')
const outDir = path.join(here, 'screenshots')
fs.mkdirSync(outDir, { recursive: true })

const targets = process.argv.slice(2)
const list = (targets.length ? targets : ['option-a', 'option-b', 'option-c', 'option-d']).map((name) => ({
  name,
  file: path.join(here, `${name}.html`),
}))

const child = spawn(chrome, [
  '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', '--disable-crash-reporter',
  '--log-level=3', `--remote-debugging-port=${port}`, `--user-data-dir=${profile}`, 'about:blank',
], { stdio: 'ignore' })

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function waitForEndpoint() {
  for (let i = 0; i < 120; i++) {
    try {
      const res = await fetch(`http://127.0.0.1:${port}/json/version`)
      if (res.ok) return await res.json()
    } catch { /* not ready yet */ }
    await sleep(250)
  }
  throw new Error('Chrome DevTools endpoint not ready')
}

function connect(url) {
  const ws = new WebSocket(url)
  let seq = 0
  const pending = new Map()
  const listeners = new Map()
  ws.addEventListener('message', (ev) => {
    const msg = JSON.parse(ev.data)
    if (msg.id) {
      const { resolve, reject } = pending.get(msg.id) || {}
      pending.delete(msg.id)
      if (msg.error) reject(new Error(JSON.stringify(msg.error)))
      else resolve(msg.result)
    } else if (msg.method) {
      for (const fn of listeners.get(msg.method) || []) fn(msg.params)
    }
  })
  const opened = new Promise((resolve, reject) => {
    ws.addEventListener('open', resolve, { once: true })
    ws.addEventListener('error', reject, { once: true })
  })
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++seq
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
  const once = (method) => new Promise((resolve) => {
    const fn = (params) => {
      listeners.set(method, (listeners.get(method) || []).filter((f) => f !== fn))
      resolve(params)
    }
    listeners.set(method, [...(listeners.get(method) || []), fn])
  })
  return { ws, opened, send, once }
}

try {
  await waitForEndpoint()
  for (const item of list) {
    const created = await (await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: 'PUT' })).json()
    const cdp = connect(created.webSocketDebuggerUrl)
    await cdp.opened
    await cdp.send('Page.enable')
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
    const loaded = cdp.once('Page.loadEventFired')
    const url = 'file:///' + item.file.replace(/\\/g, '/')
    await cdp.send('Page.navigate', { url })
    await loaded
    await cdp.send('Runtime.evaluate', {
      expression: '(async () => { await document.fonts.ready; await new Promise(r => setTimeout(r, 120)); return true })()',
      awaitPromise: true, returnByValue: true,
    })
    const evalHeight = async () => {
      const r = await cdp.send('Runtime.evaluate', { expression: 'Math.max(document.documentElement.scrollHeight, document.body.scrollHeight)', returnByValue: true })
      return Math.ceil(r.result.value)
    }
    let height = await evalHeight()
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1440, height, deviceScaleFactor: 1, mobile: false })
    await sleep(120)
    height = await evalHeight()
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1440, height, deviceScaleFactor: 1, mobile: false })
    await sleep(80)
    const shot = await cdp.send('Page.captureScreenshot', {
      format: 'png', captureBeyondViewport: true,
      clip: { x: 0, y: 0, width: 1440, height, scale: 1 },
    })
    const out = path.join(outDir, `${item.name}.png`)
    fs.writeFileSync(out, Buffer.from(shot.data, 'base64'))
    console.log(`${item.name}: ${1440}x${height} -> ${path.relative(here, out)}`)
    cdp.ws.close()
    await fetch(`http://127.0.0.1:${port}/json/close/${created.id}`).catch(() => {})
  }
  await fetch(`http://127.0.0.1:${port}/json/version`).catch(() => {})
} finally {
  child.kill()
  await sleep(300)
}
