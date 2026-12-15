// 采集滑档案例页面截图（#34 / #35）。
// 前置：后端 8080、前端 5173 已启动；本机安装 Chrome。
// 用法：node scripts/capture_case_screenshots.mjs
import { spawn } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const CHROME = process.env.CHROME_PATH ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9333
const BASE = 'http://127.0.0.1:5173'
const OUT = resolve('docs/images')
const profile = mkdtempSync(join(tmpdir(), 'case-shot-'))

const sleep = (ms) => new Promise((done) => setTimeout(done, ms))
const chrome = spawn(CHROME, [
  '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
  `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`,
  '--window-size=1400,1200', 'about:blank',
], { stdio: 'ignore' })

let socket

async function waitJson(path, attempts = 50) {
  for (let i = 0; i < attempts; i++) {
    try {
      const response = await fetch(`http://127.0.0.1:${PORT}${path}`)
      if (response.ok) return await response.json()
    } catch { /* 浏览器还在启动 */ }
    await sleep(200)
  }
  throw new Error(`Chrome DevTools 未就绪: ${path}`)
}

let sequence = 0
const pending = new Map()
function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++sequence
    pending.set(id, { resolve, reject })
    socket.send(JSON.stringify({ id, method, params }))
  })
}

async function evaluate(expression) {
  const result = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (result.exceptionDetails) throw new Error(result.exceptionDetails.text)
  return result.result.value
}

async function waitForRows() {
  for (let i = 0; i < 100; i++) {
    if (await evaluate("document.querySelectorAll('.results tbody tr').length") >= 2) return
    await sleep(300)
  }
  throw new Error('对照结果在 30 秒内没有出现')
}

async function clickButton(label) {
  const clicked = await evaluate(`(() => {
    const button = [...document.querySelectorAll('button')].find(item => item.textContent.includes(${JSON.stringify(label)}));
    if (!button) return false;
    button.click();
    return true;
  })()`)
  if (!clicked) throw new Error(`找不到按钮: ${label}`)
}

async function screenshot(file) {
  const height = await evaluate('Math.ceil(document.documentElement.scrollHeight)')
  await send('Emulation.setDeviceMetricsOverride', { width: 1400, height, deviceScaleFactor: 1, mobile: false })
  await sleep(300)
  const image = await send('Page.captureScreenshot', { format: 'png', fromSurface: true })
  writeFileSync(join(OUT, file), Buffer.from(image.data, 'base64'))
  console.log(`已保存 docs/images/${file} (${height}px)`)
}

async function capture(caseLabel, file, runLabel) {
  await clickButton(caseLabel)
  await sleep(200)
  await clickButton(runLabel)
  await waitForRows()
  await sleep(500)
  await screenshot(file)
}

try {
  const version = await waitJson('/json/version')
  const targets = await waitJson('/json/list')
  const page = targets.find((target) => target.type === 'page') ?? targets[0]
  socket = new WebSocket(version.webSocketDebuggerUrl)
  await new Promise((resolve, reject) => {
    socket.addEventListener('open', resolve)
    socket.addEventListener('error', reject)
  })
  socket.addEventListener('message', (event) => {
    const message = JSON.parse(event.data)
    if (!message.id) return
    const waiter = pending.get(message.id)
    if (!waiter) return
    pending.delete(message.id)
    if (message.error) waiter.reject(new Error(message.error.message))
    else waiter.resolve(message.result)
  })

  // 页面级 WebSocket 直接发 Page/Runtime 命令。
  const pageSocket = new WebSocket(page.webSocketDebuggerUrl)
  await new Promise((resolve, reject) => {
    pageSocket.addEventListener('open', resolve)
    pageSocket.addEventListener('error', reject)
  })
  socket = pageSocket
  pending.clear()
  socket.addEventListener('message', (event) => {
    const message = JSON.parse(event.data)
    if (!message.id) return
    const waiter = pending.get(message.id)
    if (!waiter) return
    pending.delete(message.id)
    if (message.error) waiter.reject(new Error(message.error.message))
    else waiter.resolve(message.result)
  })

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1400, height: 1200, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: `${BASE}/case` })
  for (let i = 0; i < 100; i++) {
    if (await evaluate("document.querySelectorAll('button').length > 0")) break
    await sleep(200)
  }
  await sleep(1000)

  await capture('案例一：某批次未录取', 'case1-before-after.png', '运行两组对照')
  await capture('案例二：全部批次未录取', 'case2-before-after.png', '运行两组对照')
} finally {
  if (socket?.readyState === 1) {
    try { await send('Browser.close') } catch { /* 已关闭 */ }
  }
  chrome.kill()
  await sleep(500)
  rmSync(profile, { recursive: true, force: true })
}
