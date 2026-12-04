// 资源检查：无网络环境模拟（阻断全部远程请求），仅验证两个登录页在本地静态服务下渲染、无资源加载错误。
// 不进行真实登录或业务写入。
const { chromium } = require('C:/Users/33313/AppData/Local/npm-cache/_npx/420ff84f11983ee5/node_modules/playwright-core')
;(async () => {
  const browser = await chromium.launch({ channel: 'chrome', headless: true })
  try {
    const page = await browser.newPage()
    const missing = []
    const remote = []
    await page.route('**/*', route => {
      const url = new URL(route.request().url())
      if (url.hostname === '127.0.0.1') return route.continue()
      remote.push(route.request().url())
      return route.abort()
    })
    page.on('response', r => {
      if (r.url().startsWith('http://127.0.0.1:18765/') && r.status() >= 400) missing.push(r.url())
    })
    const cases = [
      ['admin', 'admin/#/login', '登录'],
      ['staff', 'staff/#/pages/login/index', '登录'],
    ]
    for (const [name, hashPath, keyword] of cases) {
      await page.goto('http://127.0.0.1:18765/' + hashPath, { waitUntil: 'load' })
      await page.waitForTimeout(2500)
      const body = await page.locator('body').innerText()
      if (!body.includes(keyword)) throw new Error(name + ': login UI missing, body head: ' + body.slice(0, 200))
      await page.screenshot({ path: 'D:/Project/yshop-drink/scripts/repack-20261123-' + name + '-login.png' })
      console.log(name + ': login rendered at ' + hashPath + ', title=' + await page.title())
    }
    if (missing.length) throw new Error('Local resources failed to load:\n' + missing.join('\n'))
    console.log('PASS: 两个登录页渲染成功；本地资源无 4xx/5xx；远程请求已全部阻断（共 ' + remote.length + ' 次，未放行）。')
  } finally {
    await browser.close()
  }
})().catch(e => { console.error('FAIL:', e.message); process.exitCode = 1 })
