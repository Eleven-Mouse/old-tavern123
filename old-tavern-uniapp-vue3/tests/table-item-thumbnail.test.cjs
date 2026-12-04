const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, watch, reactive, nextTick, effectScope } = require('../../yshop-drink-vue3/node_modules/vue')
const script = fs.readFileSync(path.join(__dirname, '../components/table-item-thumbnail/table-item-thumbnail.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import[^\n]*\n/g, '')

test('本桌图片携带会话请求头，换桌后忽略旧响应且不加载原图', async () => {
  const requests = [], props = reactive({ itemId: 9, image: 'https://example.test/original.jpg' })
  const main = reactive({ tableInfo: { tableId: 5, sessionToken: 'one' } })
  const context = vm.createContext({ ref, watch, defineProps: () => props, useMainStore: () => main,
    VUE_APP_API_URL: 'https://example.test/app-api', cookie: { get: () => 'access-token' }, onUnmounted() {},
    uni: { downloadFile: request => requests.push(request) } })
  const scope = effectScope()
  scope.run(() => vm.runInContext(script + '\nglobalThis.page = { src, failed, load }', context))
  assert.equal(requests[0].header['X-Table-Session'], 'one')
  assert.equal(requests[0].url, 'https://example.test/app-api/dine-order/table-item-thumbnail/5/9')
  main.tableInfo = { tableId: 6, sessionToken: 'two' }; await nextTick()
  requests[0].success({ statusCode: 200, tempFilePath: 'old' })
  assert.equal(context.page.src.value, '')
  requests[1].success({ statusCode: 200, tempFilePath: 'new' })
  assert.equal(context.page.src.value, 'new')
  scope.stop()
})

test('历史订单图片使用会员登录态，账号变化后不显示旧响应', async () => {
  const requests = [], props = reactive({ itemId: 9, image: 'https://example.test/old.jpg', member: true })
  const main = reactive({ member: { id: 7 }, token: 'one', tableInfo: {} })
  const context = vm.createContext({ ref, watch, defineProps: () => props, useMainStore: () => main,
    VUE_APP_API_URL: 'https://example.test/app-api', cookie: { get: () => main.token }, onUnmounted() {},
    uni: { downloadFile: request => requests.push(request) } })
  const scope = effectScope()
  scope.run(() => vm.runInContext(script + '\nglobalThis.page = { src }', context))
  assert.equal(requests[0].header.Authorization, 'Bearer one')
  assert.equal(requests[0].url, 'https://example.test/app-api/dine-order/member-item-thumbnail/9')
  main.member = { id: 8 }; main.token = 'two'; await nextTick()
  requests[0].success({ statusCode: 200, tempFilePath: 'old' })
  assert.equal(context.page.src.value, '')
  requests[1].success({ statusCode: 200, tempFilePath: 'new' })
  assert.equal(context.page.src.value, 'new')
  scope.stop()
})
