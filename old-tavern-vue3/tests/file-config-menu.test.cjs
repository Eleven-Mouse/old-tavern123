const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

async function routesFor(roles, permissions, menus = []) {
  let options
  const mocks = {
    pinia: { defineStore: (_name, value) => { options = value; return () => ({}) } },
    '@/store': { store: {} },
    'lodash-es': { cloneDeep: (value) => value },
    '@/router/modules/remaining': { default: [] },
    '@/utils/routerHelper': { generateRoute: () => [], flatMultiLevelRoutes: (routes) => routes, Layout: () => {} },
    '@/hooks/web/useCache': { CACHE_KEY: { ROLE_ROUTERS: 'menus' }, useCache: () => ({ wsCache: { get: () => menus } }) },
    '@/store/modules/user': { useUserStoreWithOut: () => ({ getRoles: roles, getPermissions: permissions }) }
  }
  const source = fs.readFileSync(require('node:path').join(__dirname, '../src/store/modules/permission.ts'), 'utf8')
  const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const context = { exports: {}, require: (name) => {
    if (!(name in mocks)) throw new Error(`unexpected module: ${name}`)
    return mocks[name]
  } }
  vm.runInNewContext(compiled, context)
  const state = {}
  await options.actions.generateRoutes.call(state)
  return state.addRouters.filter((route) => route.name === 'InfrastructureFileConfig')
}

test('仅向有查询权限或超级管理员提供文件配置入口', async () => {
  assert.equal((await routesFor([], [])).length, 0)
  assert.equal((await routesFor(['super_admin'], [])).length, 1)
  assert.equal((await routesFor([], ['infra:file-config:query'])).length, 1)
})

test('已有可见菜单时不重复，父菜单隐藏时保留入口', async () => {
  const menu = { visible: true, component: 'infra/fileConfig/index' }
  assert.equal((await routesFor(['super_admin'], [], [{ visible: true, children: [menu] }])).length, 0)
  assert.equal((await routesFor(['super_admin'], [], [{ visible: false, children: [menu] }])).length, 1)
})
