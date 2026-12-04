// 对已部署测试系统执行真实 UI 点单；默认仅预检，--run 才允许下单。
const fs = require('node:fs'), path = require('node:path')
const { report } = require('./report.cjs')
const backend = 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'
const env = process.env
const required = name => { if (!env[name]) throw Error(`缺少环境变量 ${name}`); return env[name] }
const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function allowedSubmission(data, config, submitted, traceId) {
  return submitted < config.count && String(data.tableId) === config.tableId
    && data.productId?.length === 1 && String(data.productId[0]) === config.productId
    && data.number?.length === 1 && Number(data.number[0]) === 1 && data.useGift !== true && !data.couponId
    && /^[A-Za-z0-9-]{8,80}$/.test(traceId || '')
}

function sessionAllowed(profile, permissions, username, client) {
  return profile.code === 0 && String(profile.data?.username).toLowerCase() === username.toLowerCase()
    && permissions.code === 0 && (client !== 'tablet' || (permissions.data?.production === true && permissions.data?.viewAll === true))
}

function settings() {
  const urls = Object.fromEntries(['CUSTOMER', 'STAFF', 'TABLET'].map(name => [name.toLowerCase(), required(`ORDER_TIMING_${name}_URL`)]))
  const allowed = required('ORDER_TIMING_UI_ORIGINS').split(',').map(value => new URL(value.trim()).origin)
  for (const value of Object.values(urls)) {
    const url = new URL(value)
    if (url.protocol !== 'https:' || !allowed.includes(url.origin)) throw Error('采样页面必须为明确列入清单的 HTTPS 测试系统地址')
  }
  const count = Number(env.ORDER_TIMING_SAMPLES || 3)
  if (!Number.isInteger(count) || count < 1 || count > 10) throw Error('单次采样只允许 1～10 次，不作为压力测试')
  const tableId = required('ORDER_TIMING_TABLE_ID'), productId = required('ORDER_TIMING_PRODUCT_ID')
  if (!/^\d+$/.test(tableId) || !/^\d+$/.test(productId)) throw Error('测试桌台和商品编号必须为正整数')
  return { urls, allowed, count, tableId, productId, productName: required('ORDER_TIMING_PRODUCT_NAME') }
}

async function run(options = {}) {
  const config = settings(), execute = options.execute === true || process.argv.includes('--run')
  const sessions = {}
  for (const client of ['staff', 'tablet']) {
    const token = options.access?.[client]
    if (!token) continue
    const headers = { Authorization: `Bearer ${token}` }
    const profile = await (await fetch(`${backend}/admin-api/system/user/profile/get`, { headers })).json()
    const permissions = await (await fetch(`${backend}/app-api/staff/dine-order/permissions`, { headers })).json()
    const expected = required(`ORDER_TIMING_${client.toUpperCase()}_USERNAME`)
    if (!sessionAllowed(profile, permissions, expected, client))
      throw Error(`${client} 提供的登录态与指定账号或所需权限不一致，停止；未下单`)
    sessions[client] = { token, userId: profile.data.id, username: profile.data.username }
  }
  const clock = await fetch(`${backend}/app-api/dine-order/timing/clock`, { signal: AbortSignal.timeout(15000), cache: 'no-store' })
  const clockBody = await clock.json()
  if (!clock.ok || clockBody?.code !== 0 || !Number.isFinite(clockBody.data?.serverAt))
    throw Error('测试后端尚未部署耗时采样功能，停止；未下单')
  if (!execute) {
    console.log('预检通过：测试后端采样端点可用，页面地址已限定；未登录、未点单。执行 --run 前须指定专用桌台和测试商品。')
    return
  }
  if (required('ORDER_TIMING_CONFIRMED_TEST_TABLE') !== config.tableId)
    throw Error('专用测试桌台确认值不匹配，停止；未下单')
  const modulePath = required('ORDER_TIMING_PLAYWRIGHT_MODULE')
  const { chromium } = require(modulePath)
  const output = path.resolve(env.ORDER_TIMING_OUTPUT || path.join(__dirname, '../../tmp-order-timing-results', new Date().toISOString().replace(/[:.]/g, '-')))
  if (fs.existsSync(output)) throw Error('输出目录必须是新的独立目录')
  fs.mkdirSync(output, { recursive: true })
  const records = [], contexts = [], traces = new Map()
  const stream = fs.createWriteStream(path.join(output, 'samples.ndjson'), { flags: 'wx' })
  const browser = await chromium.launch({ channel: env.ORDER_TIMING_BROWSER || 'chrome', headless: true })
  let submitted = 0, stage = '打开页面'
  const add = record => {
    records.push(record); stream.write(JSON.stringify(record) + '\n')
  }
  try {
    const pages = {}
    for (const client of ['customer', 'staff', 'tablet']) {
      const storageState = env[`ORDER_TIMING_${client.toUpperCase()}_STATE`]
      const context = await browser.newContext({ viewport: { width: 1440, height: 1600 }, ...(storageState ? { storageState } : {}) })
      contexts.push(context)
      await context.addInitScript(() => { globalThis.__orderTimingEnabled = true })
      await context.route('**/*', async route => {
        const request = route.request(), url = new URL(request.url())
        if (['GET', 'HEAD', 'OPTIONS'].includes(request.method())) return route.continue()
        if (url.origin !== backend) return route.abort('blockedbyclient')
        if (request.method() === 'POST' && url.pathname === '/app-api/staff/auth/login' && sessions[client]) {
          // 复用已由真实服务端核验的登录态，仅跳过密码换票；后续鉴权、权限、业务读写和 WS 均访问真实测试后端。
          return route.fulfill({ json: { code: 0, data: { accessToken: sessions[client].token, userId: sessions[client].userId } } })
        }
        if (request.method() === 'POST' && ['/app-api/staff/auth/login', '/app-api/member/auth/refresh-token'].includes(url.pathname)) return route.continue()
        if (client === 'customer' && request.method() === 'POST' && url.pathname === '/app-api/dine-order/v2/benefit-preview') return route.continue()
        if (client === 'customer' && request.method() === 'POST'
            && /^\/app-api\/dine-order\/v2\/(submit|guest\/submit|submit-with-benefits)$/.test(url.pathname)) {
          const data = request.postDataJSON()
          if (!allowedSubmission(data, config, submitted, request.headers()['x-order-timing-id'])) return route.abort('blockedbyclient')
          submitted++
          return route.continue()
        }
        // 自动采样不制作、不收款、不清台、不删订单；其他业务写入全部阻断。
        return route.abort('blockedbyclient')
      })
      const page = await context.newPage()
      page.setDefaultTimeout(30000)
      page.on('console', message => {
        if (!message.text().startsWith('ORDER_TIMING ')) return
        try {
          const value = JSON.parse(message.text().slice('ORDER_TIMING '.length))
          if (value.stage && /^[A-Za-z0-9-]{8,80}$/.test(value.traceId)) add({ ...value, page: client })
        } catch {}
      })
      if (client !== 'customer') page.on('response', async response => {
        try {
          const url = new URL(response.url())
          if (url.origin !== backend || response.request().method() !== 'GET'
              || !/\/(tablet\/staff\/overview|staff\/dine-order\/table\/\d+\/overview)$/.test(url.pathname)) return
          const body = await response.json()
          if (body?.code !== 0) return
          const contains = (value, batchId) => value && typeof value === 'object'
            && (String(value.batchId) === String(batchId) || Object.values(value).some(child => contains(child, batchId)))
          for (const [traceId, trace] of traces) if (trace.batchId && contains(body.data, trace.batchId)) {
            const timing = response.request().timing()
            add({ stage: 'refresh_return', traceId, client, page: client, matched: true,
              at: await page.evaluate(() => Date.now()), durationMs: Math.max(0, timing.responseEnd), source: 'browser-network' })
          }
        } catch { /* 页面关闭或响应解析失败保持该阶段未知。 */ }
      })
      pages[client] = page
      await page.goto(config.urls[client], { waitUntil: 'domcontentloaded' })
    }
    stage = '验证员工登录与在线同步'
    if (config.urls.staff.includes('/pages/login/index')) {
      await pages.staff.getByText('进入服务工作台', { exact: true }).waitFor()
      await pages.staff.locator('.card input').nth(0).fill(required('ORDER_TIMING_STAFF_USERNAME'))
      await pages.staff.locator('.card input').nth(1).fill(sessions.staff ? 'reuse-existing-session' : required('ORDER_TIMING_STAFF_PASSWORD'))
      await pages.staff.getByText('进入服务工作台', { exact: true }).click()
      await pages.staff.waitForURL(/pages\/workbench\/index/)
    }
    await pages.tablet.locator('.production').waitFor()
    if (await pages.tablet.getByPlaceholder('请输入员工账号').isVisible()) {
      await pages.tablet.getByPlaceholder('请输入员工账号').fill(required('ORDER_TIMING_TABLET_USERNAME'))
      await pages.tablet.getByPlaceholder('请输入密码', { exact: true }).fill(sessions.tablet ? 'reuse-existing-session' : required('ORDER_TIMING_TABLET_PASSWORD'))
      await pages.tablet.getByRole('button', { name: '进入出品屏' }).click()
    }
    const staffDetail = new URL(config.urls.staff)
    staffDetail.hash = `/pages/order/detail?tableId=${config.tableId}`
    await pages.staff.goto(staffDetail.toString(), { waitUntil: 'domcontentloaded' })
    await pages.staff.getByText('订单信息自动更新', { exact: true }).waitFor()
    await pages.tablet.getByText('实时同步中', { exact: false }).first().waitFor()
    await pages.tablet.getByRole('tab', { name: '订单流水' }).click()
    for (const page of Object.values(pages)) await page.waitForFunction(() => globalThis.__orderTimingVersion === 1)
    for (let i = 0; i < config.count; i++) {
      stage = `第 ${i + 1} 次点单`
      if (i) await pages.customer.goto(config.urls.customer, { waitUntil: 'domcontentloaded' })
      const product = pages.customer.locator('.good').filter({ has: pages.customer.getByText(config.productName, { exact: true }) })
      await product.first().waitFor({ state: 'visible' })
      if (await product.count() !== 1) throw Error('未唯一定位已确认的测试商品；停止')
      if (await pages.customer.locator('.cart-caption').count()) throw Error('购物车已有商品；停止，避免提交其他商品')
      await product.locator('.property_btn').click()
      if (env.ORDER_TIMING_SPEC_NAME) await pages.customer.getByText(env.ORDER_TIMING_SPEC_NAME, { exact: true }).click()
      await pages.customer.getByText('加入购物车', { exact: true }).click()
      await pages.customer.getByText('确认订单 →', { exact: true }).click()
      const previous = new Set(records.filter(row => row.stage === 'submit_start').map(row => row.traceId))
      const responsePromise = pages.customer.waitForResponse(response => {
        const url = new URL(response.url())
        return url.origin === backend && /^\/app-api\/dine-order\/v2\/(submit|guest\/submit|submit-with-benefits)$/.test(url.pathname)
      })
      await pages.customer.locator('.dine-submit').click()
      const response = await responsePromise, body = await response.json()
      if (!response.ok() || body?.code !== 0) throw Error('点单未成功，保留原结果，不自动重试或补交')
      const traceId = response.request().headers()['x-order-timing-id']
      if (!traceId || previous.has(traceId) || !body.data?._orderTiming?.committedAt) throw Error('点单成功但缺少提交时间；停止，避免重复下单')
      traces.set(traceId, { batchId: body.data.batchId })
      // 即使丢推送，也独立校时并观察真实节点，让轮询恢复的显示耗时仍可统计。
      const observations = ['staff', 'tablet'].map(async client => {
        const page = pages[client]
        const calibration = (async () => { try {
          const sample = await page.evaluate(async url => {
            const startedAt = Date.now(), start = performance.now()
            const response = await fetch(url, { cache: 'no-store', signal: AbortSignal.timeout(5000) })
            const body = await response.json()
            return response.ok && body?.code === 0 ? { startedAt, rttMs: performance.now() - start, serverAt: body.data.serverAt } : null
          }, `${backend}/app-api/dine-order/timing/clock`)
          if (sample) add({ stage: 'clock_sample', traceId, client, at: Date.now(), ...sample, source: 'browser-observer' })
        } catch {} })()
        try {
          const id = String(body.data.batchId)
          await page.waitForFunction(batch => [...document.querySelectorAll('[data-order-timing-batch]')].some(node => {
            const rect = node.getBoundingClientRect()
            return node.getAttribute('data-order-timing-batch') === batch && rect.width > 0 && rect.height > 0
              && rect.bottom > 0 && rect.top < innerHeight && document.visibilityState !== 'hidden'
          }), id, { timeout: 45000 })
          const at = await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(() => resolve(Date.now())))))
          if (!records.some(row => row.traceId === traceId && row.client === client && row.stage === 'displayed'))
            add({ stage: 'displayed', traceId, client, at, scope: 'batch', renderBoundary: 'animation-frame', source: 'browser-dom', upperBound: true })
        } catch { /* 未出现在真实视口即保留显示缺失。 */ }
        await calibration
      })
      const deadline = Date.now() + 45000
      while (Date.now() < deadline) {
        const done = ['staff', 'tablet'].every(client => records.some(row => row.traceId === traceId && row.client === client && row.stage === 'displayed'))
        if (done) break
        if (records.some(row => row.traceId === traceId && row.stage === 'submit_failed')) break
        await delay(250)
      }
      await Promise.all(observations)
      // 超时如实保留缺失，不手动刷新掩盖推送/轮询延迟。
      if (i + 1 < config.count) await delay(1500)
    }
  } finally {
    const result = report(records)
    fs.writeFileSync(path.join(output, 'report.json'), JSON.stringify({ ...result, submittedRequests: submitted, lastStage: stage,
      authenticatedAccounts: Object.fromEntries(Object.entries(sessions).map(([client, session]) => [client, { userId: session.userId, username: session.username }])),
      existingSessionsReused: Object.keys(sessions), credentialLoginMeasured: false }, null, 2) + '\n')
    await Promise.all(contexts.map(context => context.close()))
    await browser.close()
    await new Promise(resolve => stream.end(resolve))
    console.log(`采样记录及报告：${output}；已发送 ${submitted} 个点单请求。保留订单供核对，未收款或清台。`)
  }
}

if (require.main === module) run().catch(error => {
  let message = String(error.message)
  for (const [key, value] of Object.entries(env)) if (/ORDER_TIMING_.*(?:PASSWORD|URL|STATE)/.test(key) && value) message = message.split(value).join('[已隐藏]')
  console.error('自动采样未完成：' + message.replace(/https?:\/\/\S+/g, '[请求地址已隐藏]'))
  process.exitCode = 1
})
module.exports = { settings, allowedSubmission, sessionAllowed, run }
