const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const root = path.join(__dirname, '..')
const pagesConfig = JSON.parse(fs.readFileSync(path.join(root, 'pages.json'), 'utf8'))
const routes = new Set([...pagesConfig.pages.map(p => p.path),
  ...pagesConfig.subPackages.flatMap(p => p.pages.map(page => `${p.root}/${page.path}`))])
const script = file => fs.readFileSync(path.join(root, file), 'utf8').match(/<script setup>([\s\S]*?)<\/script>/)[1]
  .replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')

test('选券、我的优惠券、个人资料和协议页面已注册且文件存在', () => {
  for (const route of ['pages-checkout/packages/index', 'pages-user/coupons/coupons',
    'pages-user/mine/userinfo', 'pages-user/mine/content']) {
    assert.ok(routes.has(route), `页面未注册：${route}`)
    assert.ok(fs.existsSync(path.join(root, `${route}.vue`)))
  }
})

test('个人中心不再展示通往旧余额积分账本的入口', () => {
  assert.doesNotMatch(fs.readFileSync(path.join(root, 'pages/mine/mine.vue'), 'utf8'), /pages-user\/balance\/bill/)
})

test('后台配置的服务页面拒绝未注册路径，Tab 使用 switchTab', () => {
  const navigation = [], notices = []
  const context = vm.createContext({ ref, computed, watch() {}, onLoad() {}, onShow() {}, pagesConfig,
    useMainStore: () => ({ member: ref({ id: 7 }), isLogin: ref(true) }), storeToRefs: s => s,
    uni: { navigateTo: v => navigation.push(['page', v.url]), switchTab: v => navigation.push(['tab', v.url]), showToast: v => notices.push(v) }
  })
  vm.runInContext(script('pages/mine/mine.vue') + '\nglobalThis.open = serv', context)
  context.open({ type: 'pages', pages: '/pages-user/balance/bill?cate=1' })
  context.open({ type: 'menu', id: 1, name: '旧菜单' })
  assert.equal(navigation.length, 0)
  assert.equal(notices.length, 2)
  context.open({ type: 'pages', pages: '/pages-user/mine/userinfo' })
  context.open({ type: 'pages', pages: '/pages/order/order' })
  assert.deepEqual(navigation, [['page', '/pages-user/mine/userinfo'], ['tab', '/pages/order/order']])
})

test('选券与取消使用都更新结算页共享的优惠券状态', () => {
  const main = { mycoupon: {}, SET_COUPON: value => { main.mycoupon = value }, DEL_COUPON: () => { main.mycoupon = {} } }
  const context = vm.createContext({ ref, watch() {}, toRaw: v => v, useMainStore: () => main, storeToRefs: () => ({}),
    onLoad() {}, onShow() {}, onPullDownRefresh() {}, onHide() {}, uni: { navigateBack() {} } })
  vm.runInContext(script('pages-checkout/packages/index.vue') + '\nglobalThis.page = { amount, useCouponWith, cancelCoupon }', context)
  context.page.amount.value = 100
  context.page.useCouponWith({ id: 3, least: 50, value: 10 })
  assert.equal(main.mycoupon.id, 3)
  context.page.cancelCoupon()
  assert.equal(main.mycoupon.id, undefined)
})
