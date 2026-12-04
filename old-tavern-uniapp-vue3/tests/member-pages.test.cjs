const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, watch, computed, nextTick } = require('../../yshop-drink-vue3/node_modules/vue')
const root = path.resolve(__dirname, '..')
const pagesConfig = JSON.parse(fs.readFileSync(path.join(root, 'pages.json'), 'utf8'))

function page(file, overrides = {}, loggedIn = true) {
  const member = ref({ id: 7 }), isLogin = ref(loggedIn)
  const navigation = [], saves = []
  const source = fs.readFileSync(path.join(root, file), 'utf8')
    .match(/<script setup>([\s\S]*?)<\/script>/)[1]
    .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
  let show
  const scope = vm.createContext({ ref, watch, computed, nextTick, pagesConfig, giftThumbnailUrl: () => 'https://example.test/thumbnail', cookie: { get: () => 'token' },
    useMainStore: () => ({ member, isLogin }), storeToRefs: value => value,
    onShow: callback => { show = callback },
    memberOperation: async () => ({ points: 100, drinks: [] }),
    memberBenefitSummary: async () => ({ levelName: '普通会员', giftRemain: 20 }),
    memberCouponExpiryReminders: async () => [],
    memberExpirySubscription: async () => ({ smsEnabled: false, mobileBound: true }),
    saveMemberExpirySubscription: async data => saves.push(data),
    memberPointLogs: async () => ({ list: [{ id: 1, delta: 100 }], total: 1 }),
    offlineGiftCatalog: async () => ({ list: [{ id: 2, title: '礼品' }], total: 1 }),
    offlineGiftHistory: async () => ({ list: [], total: 0 }),
    uni: { navigateTo: data => navigation.push(data.url), showToast() {}, downloadFile() {},
      showModal: data => data.success({ confirm: false }) }, ...overrides })
  const exports = file.includes('pages/mine/') ? 'openBenefits, openPoints, openPromotionBenefits, promotionPopup, promotionInfo, promotionLoading, openExpiryBenefits, expiryPopup, expiryOverview, expiryError, expiryLoading'
    : file.endsWith('benefits.vue') ? 'loadDetails, benefitSummary, error, expiryPreferences, toggleExpirySms'
      : 'loadDetails, loadGifts, loadMoreGifts, loadMoreGiftRecords, operationInfo, pointGifts, giftPage, giftRecords, pointsError, error, imageErrors, giftImages, giftImageKey, retryGiftImage'
  vm.runInContext(source + `\nglobalThis.page = { ${exports} }`, scope)
  return { ...scope.page, member, isLogin, show: () => show(), navigation, saves }
}

test('我的页的权益与积分分别跳转已注册的独立页面，未登录先登录', () => {
  const p = page('pages/mine/mine.vue')
  p.openBenefits(); p.openPoints()
  assert.deepEqual(p.navigation, ['/pages-user/mine/benefits', '/pages-user/mine/points'])
  const registered = pagesConfig.subPackages.flatMap(group => group.pages.map(item => `/${group.root}/${item.path}`))
  for (const route of p.navigation) assert.ok(registered.includes(route))
  p.isLogin.value = false
  p.openBenefits(); p.openPoints()
  assert.deepEqual(p.navigation.slice(2), ['/pages-user/login/login', '/pages-user/login/login'])
})

test('独立页直接访问时拦截未登录用户，不发起会员请求', async () => {
  for (const file of ['benefits.vue', 'points.vue']) {
    let calls = 0
    const p = page(`pages-user/mine/${file}`, { memberOperation: async () => { calls++; return {} } }, false)
    await p.show()
    assert.deepEqual(p.navigation, ['/pages-user/login/login'])
    assert.equal(calls, 0)
  }
})

test('促销权益打开弹窗并读取真实折扣与期限，未登录先登录', async () => {
  let calls = 0, opened = 0
  const p = page('pages/mine/mine.vue', { memberOperation: async () => {
    calls++
    return { discount: 0.85, expireTime: '2026-12-31 23:59:59' }
  } })
  p.promotionPopup.value = { open: () => opened++, close() {} }
  await p.openPromotionBenefits()
  assert.equal(opened, 1)
  assert.equal(p.promotionInfo.value.discount, 0.85)
  assert.equal(p.promotionInfo.value.expireTime, '2026-12-31 23:59:59')
  assert.deepEqual(p.navigation, [])
  p.isLogin.value = false
  await p.openPromotionBenefits()
  assert.equal(calls, 1)
  assert.deepEqual(p.navigation, ['/pages-user/login/login'])
})

test('促销权益失败可重试，切换账号关闭弹窗且忽略迟到响应', async () => {
  let request = async () => { throw new Error('offline') }, closed = 0
  const p = page('pages/mine/mine.vue', { memberOperation: () => request() })
  p.promotionPopup.value = { open() {}, close: () => closed++ }
  await p.openPromotionBenefits()
  assert.equal(p.promotionInfo.value, null)
  assert.equal(p.promotionLoading.value, false)
  request = async () => ({ discount: 1, expireTime: null })
  await p.openPromotionBenefits()
  assert.equal(p.promotionInfo.value.discount, 1)
  assert.equal(p.promotionInfo.value.expireTime, null)
  let resolve
  request = () => new Promise(done => { resolve = done })
  const pending = p.openPromotionBenefits()
  p.member.value = { id: 8 }
  await nextTick()
  assert.equal(closed, 1)
  resolve({ discount: 0.5 })
  await pending
  assert.equal(p.promotionInfo.value, null)
})

test('积分页加载余额、礼品和兑换记录，不再请求积分流水', async () => {
  let logCalls = 0
  const p = page('pages-user/mine/points.vue', {
    memberOperation: async () => ({ points: 0 }),
    memberPointLogs: async () => { logCalls++; throw new Error('不应请求流水') }
  })
  await p.show()
  assert.equal(p.operationInfo.value.points, 0)
  assert.equal(logCalls, 0)
  assert.equal(p.pointGifts.value[0].title, '礼品')
  assert.equal(p.giftRecords.value.length, 0)
})

test('礼品分页失败保留已有数据与页码，重试不漏页', async () => {
  const requested = []
  let fail = true
  const p = page('pages-user/mine/points.vue', { offlineGiftCatalog: async query => {
    requested.push(query.pageNo)
    if (query.pageNo === 2 && fail) throw new Error('offline')
    return { list: [{ id: query.pageNo }], total: 3 }
  } })
  await p.show()
  await p.loadMoreGifts()
  assert.equal(p.pointGifts.value.length, 1)
  assert.equal(p.giftPage.value, 2)
  assert.ok(p.pointsError.value)
  fail = false
  await p.loadMoreGifts()
  assert.deepEqual(requested, [1, 2, 2])
  assert.equal(p.pointGifts.value.length, 2)
  assert.equal(p.pointsError.value, '')
})

test('两个详情页请求失败可重试，旧账号迟到响应不写入新账号', async () => {
  for (const file of ['benefits.vue', 'points.vue']) {
    let fail = true, resolve
    const p = page(`pages-user/mine/${file}`, { memberOperation: () => {
      if (fail) return Promise.reject(new Error('offline'))
      return new Promise(done => { resolve = done })
    } })
    await p.show()
    assert.ok(p.error.value)
    fail = false
    const pending = p.loadDetails()
    p.member.value = { id: 8 }
    resolve({ points: 999 })
    await pending
    assert.equal(p.error.value, '')
    assert.equal(file === 'points.vue' ? p.operationInfo.value : p.benefitSummary.value, null)
  }
})

test('权益页展示会员权益，取消短信确认不保存通知设置', async () => {
  const p = page('pages-user/mine/benefits.vue')
  await p.show()
  assert.equal(p.benefitSummary.value.giftRemain, 20)
  assert.equal(p.saves.length, 0)
  await p.toggleExpirySms()
  assert.equal(p.saves.length, 0)
})

test('到期权益入口打开弹窗并读取完整列表和积分，未登录不请求', async () => {
  let calls = 0, opened = 0
  const data = { points: 120, items: [{ key: 'gift-1', value: 20, unit: '元', expireTime: '2027-01-01 00:00:00' }] }
  const p = page('pages/mine/mine.vue', { memberExpiryOverview: async () => { calls++; return data } })
  p.expiryPopup.value = { open: () => opened++, close() {} }
  await p.openExpiryBenefits()
  assert.equal(opened, 1)
  assert.equal(p.expiryOverview.value.points, 120)
  assert.equal(p.expiryOverview.value.items[0].value, 20)
  assert.deepEqual(p.navigation, [])
  p.isLogin.value = false
  await p.openExpiryBenefits()
  assert.equal(calls, 1)
  assert.deepEqual(p.navigation, ['/pages-user/login/login'])
})

test('到期权益失败可重试，切换账号或退出后忽略迟到响应', async () => {
  let request = async () => { throw new Error('offline') }
  const p = page('pages/mine/mine.vue', { memberExpiryOverview: () => request() })
  p.expiryPopup.value = { open() {}, close() {} }
  await p.openExpiryBenefits()
  assert.ok(p.expiryError.value)
  request = async () => ({ points: 0, items: [] })
  await p.openExpiryBenefits()
  assert.equal(p.expiryError.value, '')
  assert.equal(p.expiryOverview.value.items.length, 0)
  let resolve
  request = () => new Promise(done => { resolve = done })
  const pending = p.openExpiryBenefits()
  p.member.value = { id: 8 }
  await nextTick()
  resolve({ points: 999, items: [] })
  await pending
  assert.equal(p.expiryOverview.value, null)
  assert.equal(p.expiryLoading.value, false)
  const logoutPending = p.openExpiryBenefits()
  p.isLogin.value = false
  await nextTick()
  resolve({ points: 999, items: [] })
  await logoutPending
  assert.equal(p.expiryOverview.value, null)
})


test('礼品图片更换后不沿用旧地址的失败状态，失败可重试', () => {
  const p = page('pages-user/mine/points.vue')
  const oldGift = { id: 2, image: 'old.jpg' }
  const newGift = { id: 2, image: 'new.jpg' }
  p.imageErrors.value[p.giftImageKey(oldGift)] = true
  assert.equal(p.imageErrors.value[p.giftImageKey(newGift)], undefined)
  p.retryGiftImage(oldGift)
  assert.equal(p.imageErrors.value[p.giftImageKey(oldGift)], undefined)
})

test('礼品缩略图附带登录态，切换会员后忽略旧下载结果', async () => {
  const downloads = []
  const gift = { id: 2, image: 'old.jpg' }
  const p = page('pages-user/mine/points.vue', {
    offlineGiftCatalog: async () => ({ list: [gift], total: 1 }),
    uni: { downloadFile: request => downloads.push(request), navigateTo() {}, showToast() {} }
  })
  await p.show()
  assert.equal(downloads.length, 1)
  assert.equal(downloads[0].header.Authorization, 'Bearer token')
  p.member.value = { id: 8 }
  await nextTick()
  downloads[0].success({ statusCode: 200, tempFilePath: 'old-member-image' })
  assert.equal(p.giftImages.value[p.giftImageKey(gift)], undefined)
})
