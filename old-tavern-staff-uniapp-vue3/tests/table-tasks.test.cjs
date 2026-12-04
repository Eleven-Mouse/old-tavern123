const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { ref, computed } = require('../../yshop-drink-vue3/node_modules/vue')
const rules = require('./table-work-helper.cjs')
const source = fs.readFileSync(path.join(__dirname, '../pages/order/list.vue'), 'utf8')
  .match(/<script setup>([\s\S]*?)<\/script>/)[1].replace(/import\s+[\s\S]*?from\s+['"][^'"]+['"]\s*/g, '')
const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no }); return { promise, resolve, reject } }

function harness() {
  const events = {}, reads = [], routes = [], notices = []
  let credential = 'staff-a', permissionFailure = false, syncOptions, active = false, generation = 0
  const context = vm.createContext({ ref, computed, ...rules,
    onLoad: fn => { events.load = fn }, onShow: fn => { events.show = fn }, onHide: fn => { events.hide = fn },
    onUnload: fn => { events.unload = fn }, onPullDownRefresh: fn => { events.pull = fn },
    staffSecureWebSocketUrl: () => 'ws://mock',
    staffTableList: () => { const read = deferred(); reads.push(read); return read.promise },
    staffOrderPermissions: async () => { if (permissionFailure) throw Error('permissions offline'); return { tableOp: true } },
    createStaffSync: options => {
      syncOptions = options
      return {
        start() { active = true; generation++ },
        stop() { active = false; generation++; options.onState({ stale: true }) },
        refresh() {
          const epoch = generation, token = credential
          return options.load({ isCurrent: () => active && generation === epoch && credential === token })
        }
      }
    },
    uni: { getStorageSync: () => credential, stopPullDownRefresh() {}, navigateTo: value => routes.push(value.url), showToast: value => notices.push(value.title) }
  })
  vm.runInContext(source + '\nglobalThis.page={view,tables,tabs,visibleTables,hasSnapshot,permissions,permissionError,syncState,loadTables,openTask,manualRefresh}', context)
  return { page: context.page, events, reads, routes, notices, options: () => syncOptions,
    failPermissions: () => { permissionFailure = true },
    changeIdentity: () => { credential = 'staff-b' } }
}
const counts = page => Array.from(page.tabs.value, tab => tab.count)
const load = async (h, tables) => {
  const pending = h.page.loadTables({ isCurrent: () => true })
  h.reads.at(-1).resolve(tables); await pending
  h.options().onState({ stale: false, connected: true, error: '' })
}

test('三类桌台任务和工作台使用同一规则，不展示个人历史订单', async () => {
  const h = harness(); h.events.load({ view: 'CLEAR' })
  assert.equal(h.page.hasSnapshot.value, false)
  await load(h, [0, 1, 2, 3, 4, 5, 6, 99].map(status => ({ tableId: status, status }))
    .concat([{ tableId: 10, status: 3, mergedIntoTableId: 2 }]))
  assert.deepEqual(counts(h.page), [3, 1, 1])
  assert.equal(h.page.visibleTables.value[0].tableId, 6)
  for (const tab of rules.tableWorkTabs) {
    h.page.view.value = tab.key
    assert.equal(h.page.visibleTables.value.length, h.page.tabs.value.find(item => item.key === tab.key).count)
  }
  assert.doesNotMatch(source, /staffPersonal|staffConfirm|staffTableClear/)
})

test('新快照更新任务并保留筛选，已结账和清台不会残留到原分类', async () => {
  const h = harness()
  await load(h, [{ tableId: 1, status: 4 }])
  assert.equal(h.page.visibleTables.value.length, 1)
  await load(h, [{ tableId: 1, status: 5 }])
  assert.equal(h.page.view.value, 'SERVICE'); assert.equal(h.page.visibleTables.value.length, 0)
  assert.deepEqual(counts(h.page), [0, 1, 0])
  h.page.view.value = 'CLEAR'
  await load(h, [{ tableId: 1, status: 6 }]); assert.equal(h.page.visibleTables.value.length, 1)
  await load(h, [{ tableId: 1, status: 0 }]); assert.deepEqual(counts(h.page), [0, 0, 0])
})

test('桌台失败保留旧任务，权限失败仍更新桌台但不能进入清台', async () => {
  const h = harness()
  await load(h, [{ tableId: 1, status: 5 }])
  const failed = h.page.loadTables({ isCurrent: () => true }); h.reads.at(-1).reject(Error('offline'))
  await assert.rejects(failed, /offline/)
  assert.deepEqual(counts(h.page), [0, 1, 0])
  h.failPermissions(); await load(h, [{ tableId: 1, status: 6 }])
  h.page.view.value = 'CLEAR'; h.page.openTask(h.page.visibleTables.value[0])
  assert.equal(h.routes.length, 0); assert.ok(h.page.permissionError.value)
  assert.deepEqual(counts(h.page), [0, 0, 1])
})

test('待服务和待结账进入桌台详情；清台只跳转现有确认页，不直接提交', async () => {
  const h = harness()
  await load(h, [{ tableId: 1, tableCode: 'A 01', status: 3, currentOrderId: 7 }])
  h.page.openTask(h.page.visibleTables.value[0]); assert.match(h.routes[0], /detail\?tableId=1&tableCode=A%2001$/)
  h.page.syncState.value.stale = true
  h.page.openTask(h.page.visibleTables.value[0]); assert.equal(h.routes.length, 1)
  await load(h, [{ tableId: 2, tableCode: 'B02', status: 6 }])
  h.page.view.value = 'CLEAR'; h.page.openTask(h.page.visibleTables.value[0])
  assert.match(h.routes[1], /table-op\?tableId=2&tableCode=B02&action=clear$/)
  await load(h, [{ tableId: 3, status: 5 }]); h.page.view.value = 'SETTLE'
  h.page.openTask(h.page.visibleTables.value[0]); assert.equal(h.routes.length, 2)
})

test('离开、切换员工时迟到响应不回填；返回重启同步，失效清空任务', async () => {
  const h = harness(); h.events.show()
  const old = h.page.manualRefresh(); h.events.hide(); h.events.show()
  h.reads[0].resolve([{ tableId: 1, status: 3 }]); await old
  assert.equal(h.page.hasSnapshot.value, false)
  const switched = h.page.manualRefresh(); h.changeIdentity()
  h.reads[1].resolve([{ tableId: 2, status: 5 }]); await switched
  assert.equal(h.page.hasSnapshot.value, false)
  await load(h, [{ tableId: 3, status: 6 }]); h.options().onIdentityChange()
  assert.equal(h.page.tables.value.length, 0); assert.equal(h.page.hasSnapshot.value, false)
  assert.equal(h.page.permissions.value.tableOp, false)
})

test('导航、页面标题和现有路由一致，旧个人 API 保留兼容', () => {
  const nav = fs.readFileSync(path.join(__dirname, '../components/StaffNav.vue'), 'utf8')
  assert.match(nav, /label: '桌台任务'.*url: '\/pages\/order\/list'/)
  const pages = JSON.parse(fs.readFileSync(path.join(__dirname, '../pages.json'), 'utf8'))
  assert.equal(pages.pages.find(page => page.path === 'pages/order/list').style.navigationBarTitleText, '桌台任务')
  const api = fs.readFileSync(path.join(__dirname, '../api/staff.js'), 'utf8')
  assert.match(api, /staffPersonalOrders = .*\/staff\/workbench\/orders/)
})
