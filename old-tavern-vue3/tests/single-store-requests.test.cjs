const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const code = ts.transpileModule(
  fs.readFileSync(path.join(__dirname, '../src/api/mall/store/tablet/device.ts'), 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true } }
).outputText

function deviceApi(response = { status: 200, data: { code: 0, data: { shopId: 1 } } }) {
  const calls = []
  const context = {
    exports: {},
    require(name) {
      if (name === 'axios') return { create: () => ({ request: async (config) => { calls.push(config); return response } }) }
      if (name === '@/config/axios/config') return { config: { base_url: '/admin-api' } }
      throw new Error(`不应依赖额外的登录或租户状态：${name}`)
    }
  }
  vm.runInNewContext(code, context)
  return { api: context.exports, calls }
}

test('单店平板配对不依赖租户或管理员登录态', async () => {
  const { api, calls } = deviceApi()
  await api.deviceLogin({ deviceCode: 'screen', pairingCode: '123456' })
  assert.equal(calls[0].method, 'POST')
  assert.deepEqual(Object.keys(calls[0].headers), [])
})

test('平板账单继续携带设备凭证、桌台编号与取消信号', async () => {
  const { api, calls } = deviceApi()
  const controller = new AbortController()
  await api.deviceTableBill('device-token', 9, controller.signal)
  assert.equal(calls[0].url, '/tablet/table-bill?tableId=9')
  assert.deepEqual(JSON.parse(JSON.stringify(calls[0].headers)), { 'X-Tablet-Token': 'device-token' })
  assert.equal(calls[0].signal, controller.signal)
})

test('删除租户依赖后设备凭证失效仍要求重新配对', async () => {
  const { api } = deviceApi({ status: 401, data: { code: 401 } })
  await assert.rejects(api.deviceOverview('expired'), (error) => error.code === 401)
})
