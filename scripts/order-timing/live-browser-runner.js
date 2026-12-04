async (page) => {
  const privateData = page.__orderTimingPrivate
  if (!privateData?.access || !privateData.table?.qrToken) throw new Error('缺少已核验的内存登录态或桌码')
  if (page.__orderTimingJob?.status === 'running') return { started: false, reason: '已有任务运行中' }
  const backend = 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'
  const origin = 'https://old-tavern-prod-d6fyugvo6b853893-1518512117.tcloudbaseapp.com'
  const customerUrl = origin + '/h5/#/pages/menu/menu?qrToken=' + encodeURIComponent(privateData.table.qrToken)
  const job = { status: 'running', stage: '准备真实浏览器会话', forwardedRequests: 0, samples: [], records: [], error: null }
  page.__orderTimingJob = job
  const contexts = []
  const views = {}
  page.__orderTimingJobViews = views
  const options = page.__orderTimingOptions || {}
  const sampleLimit = options.samples === 1 ? 1 : 3
  const recorded = new Set()
  const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
  const record = value => {
    const key = [value.traceId, value.client, value.stage, value.at, value.startedAt || ''].join('|')
    if (!recorded.has(key) && job.records.length < 1000) { job.records.push(value); recorded.add(key) }
  }
  const harvest = async () => {
    for (const [client, view] of Object.entries(views)) {
      const values = await view.evaluate(() => globalThis.__orderTimingRecords || [])
      for (const value of values) record({ ...value, page: client })
    }
  }
  const scrub = message => {
    let text = String(message).replace(/https?:\/\/\S+/g, '[address-hidden]')
    for (const secret of [...Object.values(privateData.access), privateData.table.qrToken]) text = text.split(secret).join('[hidden]')
    return text
  }
  const open = async (view, url) => {
    await view.goto(url, { waitUntil: 'domcontentloaded' })
    await view.waitForFunction(() => document.body?.innerText.includes('确定访问')
      || document.body?.innerText.includes('进入服务工作台') || document.querySelector('.production')
      || document.querySelector('uni-page-body'))
    if (await view.evaluate(() => document.body.innerText.includes('页面访问提示'))) {
      await view.getByText('确定访问', { exact: true }).waitFor({ state: 'visible' })
      await view.getByText('确定访问', { exact: true }).click()
      await view.waitForFunction(() => document.body && !document.body.innerText.includes('页面访问提示'))
      await view.goto(url, { waitUntil: 'domcontentloaded' })
    }
  }
  const run = async () => {
    try {
      if (page.__orderTimingCustomerProbe) {
        await page.__orderTimingCustomerProbe.context.close()
        page.__orderTimingCustomerProbe = null
      }
      for (const client of ['staff', 'tablet', 'customer']) {
        job.stage = `准备 ${client} 真实浏览器会话`
        const context = await page.context().browser().newContext({ viewport: { width: 1440, height: 1600 } })
        contexts.push(context)
        await context.addInitScript(() => { globalThis.__orderTimingEnabled = true })
        await context.route('**/*', async route => {
          const request = route.request(), url = new URL(request.url())
          if (['GET', 'HEAD', 'OPTIONS'].includes(request.method())) return route.continue()
          if (url.origin !== backend) return route.abort('blockedbyclient')
          if (client !== 'customer' && url.pathname === '/app-api/staff/auth/login') {
            return route.fulfill({ json: { code: 0, data: { userId: 128, accessToken: privateData.access[client] } } })
          }
          if (client === 'customer' && request.method() === 'POST' && url.pathname === '/app-api/dine-order/v2/guest/submit') {
            const data = request.postDataJSON(), traceId = request.headers()['x-order-timing-id']
            if (job.forwardedRequests >= sampleLimit || String(data.tableId) !== '7' || data.productId?.length !== 1
                || String(data.productId[0]) !== '40' || data.number?.length !== 1 || Number(data.number[0]) !== 1
                || data.couponId || data.useGift === true || !/^[A-Za-z0-9-]{8,80}$/.test(traceId || '')) return route.abort('blockedbyclient')
            job.forwardedRequests++
            return route.continue()
          }
          return route.abort('blockedbyclient')
        })
        const view = await context.newPage()
        view.setDefaultTimeout(20000)
        views[client] = view
        view.on('console', message => {
          if (!message.text().startsWith('ORDER_TIMING ')) return
          try {
            const value = JSON.parse(message.text().slice('ORDER_TIMING '.length))
            if (/^[A-Za-z0-9-]{8,80}$/.test(value.traceId || '')) record({ ...value, page: client })
          } catch {}
        })
        if (client === 'staff') {
          await open(view, origin + '/staff/#/pages/login/index')
          await view.getByText('进入服务工作台', { exact: true }).waitFor()
          await view.locator('.card input').nth(0).fill('cszd')
          await view.locator('.card input').nth(1).fill('reuse-existing-session')
          await view.getByText('进入服务工作台', { exact: true }).click()
          await view.waitForURL(/pages\/workbench\/index/)
          await open(view, origin + '/staff/#/pages/order/detail?tableId=7')
          await view.getByText('订单信息自动更新', { exact: true }).waitFor()
        } else if (client === 'tablet') {
          await open(view, origin + '/admin/#/tablet/production')
          await view.getByPlaceholder('请输入员工账号').fill('cszd')
          await view.getByPlaceholder('请输入密码', { exact: true }).fill('reuse-existing-session')
          await view.getByRole('button', { name: '进入出品屏' }).click()
          await view.getByText('实时同步中', { exact: false }).first().waitFor()
          await view.getByRole('tab', { name: '按桌台' }).click()
          await view.locator('.table-card').filter({ has: view.getByText('A04', { exact: true }) }).click()
          await view.locator('.detail').scrollIntoViewIfNeeded()
        } else {
          await open(view, customerUrl)
          await view.getByText('奇芭了又', { exact: true }).first().waitFor()
          if (await view.getByText('隐私提示', { exact: true }).isVisible()) await view.getByText('确定', { exact: true }).click()
        }
        if (await view.evaluate(() => globalThis.__orderTimingVersion) !== 1) throw new Error(client + ' 未加载本次采样版本')
        if (client !== 'customer') await view.evaluate(client => {
          const completed = new Set(), scheduled = new Set()
          const check = () => {
            for (const trace of (globalThis.__orderTimingRecords || []).filter(row => row.stage === 'push_received')) {
              if (completed.has(trace.traceId) || scheduled.has(trace.traceId)) continue
              const visible = () => [...document.querySelectorAll('[data-order-timing-batch]')].some(node => {
                const rect = node.getBoundingClientRect()
                return node.getAttribute('data-order-timing-batch') === String(trace.batchId)
                  && rect.width > 0 && rect.height > 0 && rect.top >= 0 && rect.bottom <= innerHeight
                  && document.visibilityState === 'visible'
              })
              if (!visible()) continue
              scheduled.add(trace.traceId)
              requestAnimationFrame(() => requestAnimationFrame(() => {
                if (visible() && !completed.has(trace.traceId)) {
                  completed.add(trace.traceId)
                  globalThis.__orderTimingRecords.push({ stage: 'displayed', traceId: trace.traceId, client,
                    at: Date.now(), scope: 'batch', renderBoundary: 'animation-frame', source: 'browser-dom-observer' })
                }
                scheduled.delete(trace.traceId)
              }))
            }
          }
          new MutationObserver(check).observe(document.body, { childList: true, subtree: true, attributes: true })
          check()
        }, client)
      }
      let expectedOrderId = options.expectedOrderId || null
      for (let index = 0; index < sampleLimit; index++) {
        job.stage = `第 ${index + 1} 次真实点单`
        const tableBody = await (await page.request.get(backend + '/app-api/store/table/list')).json()
        const table = tableBody.data?.find(value => value.tableId === 7)
        if (tableBody.code !== 0 || table?.tableCode?.toLowerCase() !== 'a04'
            || (table.currentOrderId != null && String(table.currentOrderId) !== String(expectedOrderId))) throw new Error('A04 当前订单发生变化，停止避免影响其他点单')
        const customer = views.customer
        if (index) await open(customer, customerUrl)
        const product = customer.locator('.good').filter({ has: customer.getByText('奇芭了又', { exact: true }) })
        await product.first().waitFor()
        if (await product.count() !== 1 || await customer.locator('.cart-caption').count()) throw new Error('商品或购物车状态不符合单份采样条件')
        await product.locator('.property_btn').click()
        await customer.getByText('加入购物车', { exact: true }).click()
        await customer.getByText('确认订单 →', { exact: true }).click()
        const responsePromise = customer.waitForResponse(response => new URL(response.url()).pathname === '/app-api/dine-order/v2/guest/submit')
        await customer.locator('.dine-submit').click()
        const response = await responsePromise, body = await response.json()
        if (!response.ok() || body?.code !== 0) throw new Error('点单响应失败，不自动重试，code=' + body?.code)
        const timing = body.data?._orderTiming, traceId = response.request().headers()['x-order-timing-id']
        job.samples.push({ traceId, batchId: body.data.batchId, orderId: timing?.orderId, committedAt: timing?.committedAt })
        if (!timing?.committedAt) throw new Error('请求成功但缺少提交时间，不重复下单')
        expectedOrderId = timing.orderId
        job.stage = `等待第 ${index + 1} 次跨端显示`
        const deadline = Date.now() + 45000
        while (Date.now() < deadline) {
          await harvest()
          if (['staff', 'tablet'].every(client => job.records.some(row => row.traceId === traceId && row.client === client && row.stage === 'displayed'))) break
          await pause(250)
        }
        if (index + 1 < sampleLimit) await pause(1500)
      }
      job.status = 'finished'
      job.stage = '采样结束'
    } catch (error) {
      job.status = 'failed'
      job.error = scrub(error.message)
    } finally {
      await Promise.all(contexts.map(context => context.close().catch(() => {})))
    }
  }
  job.promise = run()
  return { started: true, samplesPlanned: sampleLimit, table: 'A04', product: '奇芭了又', credentialsPersisted: false }
}
