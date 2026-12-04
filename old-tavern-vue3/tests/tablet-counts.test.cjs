const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/store/tablet/production.vue'), 'utf8')
const countSource = fs.readFileSync(path.join(__dirname, '../src/views/mall/store/tablet/productionFormat.ts'), 'utf8')
const exportsObject = {}
vm.runInNewContext(ts.transpileModule(countSource, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText, { exports: exportsObject, require: () => ({}) })
const { pendingCups } = exportsObject

test('尚未出品包含待制作和制作中，开始制作不会导致桌台待出品数提前下降', () => {
  const item = { number: 3, ready: 1, making: 0 }, table = { orders: [{ items: [item] }] }
  assert.equal(pendingCups(table), 2)
  item.making = 1; assert.equal(pendingCups(table), 2)
  item.ready = 2; item.making = 0; assert.equal(pendingCups(table), 1)
})

test('多订单逐项累计；已全部出品、退菜零数量和空桌均为零', () => {
  assert.equal(pendingCups({ orders: [{ items: [{ number: 2, ready: 2, making: 0 }, { number: 0, ready: 1 }] }, { items: [{ number: 3, ready: 1, making: 2 }] }] }), 2)
  assert.equal(pendingCups({ orders: [] }), 0)
  assert.equal(pendingCups({ orders: [{ items: [{ number: 1, ready: 1 }] }] }), 0)
})

test('兼容缺少制作计数字段的存量明细，数量含非酒品时文案使用份', () => {
  assert.equal(pendingCups({ orders: [{ items: [{ number: 2 }] }] }), 2)
  assert.match(source, /待出品 \$\{pendingCups\(table\)\} 份/)
  assert.doesNotMatch(source, /待出杯 \$\{pendingCups\(table\)\}/)
})

test('尚未确认的批次不计入待出品任务', () => {
  const table = { orders: [{ items: [{ number: 2, ready: 0, batchState: 10 }, { number: 3, ready: 1, batchState: 20 }] }] }
  assert.equal(pendingCups(table), 2)
})
