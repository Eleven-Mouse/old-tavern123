const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/reportShop.ts'), 'utf8')
const executable = ts.transpileModule(source.replace(/^import .*$/gm, ''), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText

function harness(shopId, permissions, list = async () => [{ id: 42 }]) {
  let calls = 0
  const context = {
    exports: {},
    useUserStore: () => ({ getUser: { shopId }, getPermissions: permissions }),
    getShopList: async () => { calls++; return list() }
  }
  vm.runInNewContext(executable, context)
  return { resolve: context.exports.resolveReportShop, calls: () => calls }
}

test('已有所属店铺的薪酬账号不额外要求门店管理权限', async () => {
  const fixture = harness(17, ['salary:report:query'])
  assert.equal((await fixture.resolve()).shopId, 17)
  assert.equal(fixture.calls(), 0)
})

test('全局管理账号使用唯一店铺的真实ID，不硬编码', async () => {
  for (const permissions of [['*:*:*'], ['salary:report:query', 'store:shop:query']]) {
    const fixture = harness(0, permissions)
    assert.equal((await fixture.resolve()).shopId, 42)
    assert.equal(fixture.calls(), 1)
  }
})

test('空列表、多条记录和无效ID均阻止查询，不取第一条', async () => {
  for (const shops of [[], [{ id: 42 }, { id: 43 }], [{ id: 0 }], [{ id: 1.5 }]]) {
    const result = await harness(0, ['*:*:*'], async () => shops).resolve()
    assert.equal(result.shopId, undefined)
    assert.match(result.error, /单店配置/)
  }
})

test('未关联店铺且无查询权限时不尝试调用门店接口', async () => {
  const fixture = harness(undefined, ['salary:report:query'])
  assert.match((await fixture.resolve()).error, /所属店铺/)
  assert.equal(fixture.calls(), 0)
})

test('本店读取失败后可重新查询恢复', async () => {
  let failed = true
  const fixture = harness(0, ['*:*:*'], async () => {
    if (failed) throw new Error('offline')
    return [{ id: 29 }]
  })
  assert.match((await fixture.resolve()).error, /重新查询/)
  failed = false
  assert.equal((await fixture.resolve()).shopId, 29)
})
