// 只检查候选资源与实际请求地址；所有外部请求在浏览器内拦截，不采集性能样本。
const fs = require('node:fs'), path = require('node:path'), http = require('node:http'), vm = require('node:vm')
const assert = require('node:assert/strict')
const root = path.resolve(__dirname, '../..')
const candidate = JSON.parse(fs.readFileSync(path.join(root, 'tmp-order-timing-release-state.json'), 'utf8').replace(/^\uFEFF/, '')).root
const host = 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'
const mounts = { admin: 'admin', staff: 'staff', h5: 'customer-h5' }
for (const [base, folder] of Object.entries(mounts)) {
  const html = fs.readFileSync(path.join(candidate, folder, 'index.html'), 'utf8')
  for (const match of html.matchAll(/(?:src|href)=["']([^"']+)["']/g)) {
    const url = match[1]
    if (/^(https?:|data:|#|\/\/)/.test(url)) continue
    assert.ok(url.startsWith(`/${base}/`), `基础路径不符：${base}`)
    assert.ok(fs.existsSync(path.join(candidate, folder, url.slice(base.length + 2).split('?')[0])), '入口引用资源缺失')
  }
}
const miniRead = file => fs.readFileSync(path.join(candidate, 'mp-weixin', file), 'utf8')
const config = {}
vm.runInNewContext(miniRead('config/index.js'), { exports: config })
assert.equal(config.VUE_APP_SERVER_URL, host)
assert.equal(config.VUE_APP_API_URL, host + '/app-api')
assert.equal(config.VUE_APP_UPLOAD_URL, host + '/app-api/infra/file/upload')
assert.equal(config.DEV_CONFIG.skipLogin, false)
assert.equal(config.DINE_ONLINE_PAYMENT_ENABLED, false)
const miniCalls = [], miniApi = {}, miniTiming = {}
class Fly {
  constructor() { this.config = {}; this.interceptors = { response: { use() {} } } }
  request(url, data, options) {
    miniCalls.push({ url: this.config.baseURL + url, header: options.headers?.['X-Order-Timing-Id'], requestId: data.requestId })
    return Promise.resolve({ status: 200, data: { code: 0, data: { batchId: 1 } } })
  }
}
const vendor = { Fly, index: { getStorageSync: () => false } }
const requireApi = name => {
  if (name === '../common/vendor.js') return vendor
  if (name === '../config/index.js') return config
  if (name === '../utils/order-timing.js') return miniTiming
  if (name === '../utils/cookie.js') return { cookie: { get: () => '' } }
  if (name === '../utils/logger.js') return { logger: { debug() {} } }
  if (name === '../store/store.js') return { useMainStore: () => ({ tableInfo: {} }) }
  return {}
}
const timingContext = { exports: miniTiming, require: requireApi, console: { info() {} } }
vm.runInNewContext(miniRead('utils/order-timing.js'), timingContext)
vm.runInNewContext(miniRead('api/api.js'), { exports: miniApi, require: requireApi })

async function main() {
  const api = miniApi.request || miniApi.default || miniApi.api || miniApi.index
  assert.ok(api?.post, '编译 API 导出未找到')
  await api.post('/dine-order/v2/guest/submit', { requestId: 'unchanged-id' }, { login: false })
  assert.equal(miniCalls[0].url, host + '/app-api/dine-order/v2/guest/submit')
  assert.equal(miniCalls[0].requestId, 'unchanged-id')
  assert.equal(miniCalls[0].header, undefined)
  timingContext.__orderTimingEnabled = true
  await api.post('/dine-order/v2/guest/submit', { requestId: 'unchanged-id' }, { login: false })
  assert.match(miniCalls[1].header, /^[A-Za-z0-9-]{8,80}$/)
  assert.equal(miniCalls[1].requestId, 'unchanged-id')
  const { chromium } = require(process.env.ORDER_TIMING_PLAYWRIGHT_MODULE || 'C:/Users/33313/AppData/Local/npm-cache/_npx/420ff84f11983ee5/node_modules/playwright-core')
  const mime = { '.js': 'application/javascript', '.css': 'text/css', '.html': 'text/html', '.svg': 'image/svg+xml', '.png': 'image/png', '.woff2': 'font/woff2' }
  const server = http.createServer((request, response) => {
    const url = new URL(request.url, 'http://local'), parts = decodeURIComponent(url.pathname).split('/').filter(Boolean)
    const folder = mounts[parts.shift()]
    const base = path.resolve(candidate, folder || '__invalid__')
    const file = path.resolve(base, ...parts, ...(parts.length ? [] : ['index.html']))
    if (!folder || !file.startsWith(base + path.sep) || !fs.existsSync(file) || !fs.statSync(file).isFile()) { response.writeHead(404); return response.end() }
    response.writeHead(200, { 'Content-Type': mime[path.extname(file)] || 'application/octet-stream' })
    fs.createReadStream(file).pipe(response)
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  const origin = `http://127.0.0.1:${server.address().port}`
  const browser = await chromium.launch({ channel: 'chrome', headless: true })
  const results = [], missing = []
  try {
    for (const [client, suffix] of [['admin', '/admin/#/login'], ['staff', '/staff/#/pages/login/index'], ['tablet', '/admin/#/tablet/production']]) {
      const page = await browser.newPage()
      const calls = []
      await page.route('**/*', route => {
        const url = new URL(route.request().url())
        if (url.origin === origin) return route.continue()
        calls.push({ origin: url.origin, path: url.pathname })
        return route.fulfill({ json: { code: 403, msg: '本地候选资源检查，无真实登录', data: null } })
      })
      page.on('response', response => { if (response.url().startsWith(origin) && response.status() >= 400) missing.push(new URL(response.url()).pathname) })
      await page.goto(origin + suffix, { waitUntil: 'domcontentloaded' })
      if (client === 'staff') {
        await page.getByText('进入服务工作台', { exact: true }).waitFor()
        await page.locator('.card input').nth(0).fill('local-probe')
        await page.locator('.card input').nth(1).fill('local-probe')
        await page.getByText('进入服务工作台', { exact: true }).click()
      } else if (client === 'tablet') {
        await page.getByPlaceholder('请输入员工账号').fill('local-probe')
        await page.getByPlaceholder('请输入密码', { exact: true }).fill('local-probe')
        await page.getByRole('button', { name: '进入出品屏' }).click()
      } else await page.getByPlaceholder('请输入用户名').waitFor()
      if (client !== 'admin') {
        for (let i = 0; i < 40 && !calls.some(call => call.path === '/app-api/staff/auth/login'); i++) await new Promise(resolve => setTimeout(resolve, 50))
        assert.ok(calls.some(call => call.origin === host && call.path === '/app-api/staff/auth/login'), client + '实际登录请求地址不符')
      }
      assert.ok(calls.filter(call => /\/(app-api|admin-api)\//.test(call.path)).every(call => call.origin === host),
        client + '存在非测试环境业务请求：' + JSON.stringify(calls.map(call => ({ origin: call.origin, path: call.path }))))
      results.push({ client, resourceCheck: 'passed', actualRequestOrigins: [...new Set(calls.map(call => call.origin))] })
      await page.close()
    }
    assert.deepEqual(missing, [])
    fs.writeFileSync(path.join(candidate, 'browser-resource-check.json'), JSON.stringify({ results, externalRequestsMocked: true, performanceMeasured: false }, null, 2) + '\n')
    console.log('PASS: 三个登录入口资源与实际请求地址通过；小程序实际提交地址为测试后端。所有外部请求均已 mock，未登录、未写入；这不是线上性能采样。')
  } finally { await browser.close(); await new Promise(resolve => server.close(resolve)) }
}
main().catch(error => { console.error(error.message); process.exitCode = 1 })
