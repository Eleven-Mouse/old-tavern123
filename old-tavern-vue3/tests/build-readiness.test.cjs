const test = require('node:test'), assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const { ref, reactive, computed, watch, nextTick } = require('vue')
const compiler = require('vue/compiler-sfc'), ts = require('typescript')
const root = path.resolve(__dirname, '..'), read = file => fs.readFileSync(path.join(root, file), 'utf8')
function run(file, extra, expose) {
  const { descriptor } = compiler.parse(read(file))
  const source = descriptor.scriptSetup.content.replace(/^import .*$/gm, '').replace(/import\.meta\.env\.VITE_BAIDU_MAP_AK/g, "'mock-sdk-key'")
  const context = { ref, reactive, computed, watch, nextTick, defineOptions() {}, defineExpose() {}, useI18n: () => ({ t: s => s }), useMessage: () => ({ success() {}, warning() {}, error() {} }), ...extra }
  vm.runInNewContext(ts.transpileModule(source + `\nglobalThis.s={${expose}}`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return context.s
}

test('分类新增自动绑定本店，历史空归属分类编辑后补齐归属', async () => {
  const saved = []
  const s = run('src/views/mall/product/category/CategoryForm.vue', {
    CommonStatusEnum: { ENABLE: 0 }, defineEmits: () => () => {},
    ShopApi: { getShopList: async () => [{ id: 2 }] },
    ProductCategoryApi: {
      createCategory: async data => saved.push({ ...data }),
      updateCategory: async data => saved.push({ ...data })
    }
  }, 'submitForm,formData,formRef,formType')
  s.formRef.value = { validate: async () => true }
  s.formType.value = 'create'; s.formData.value.name = '新分类'
  await s.submitForm(); assert.equal(saved[0].shopId, 2)
  s.formType.value = 'update'; s.formData.value.id = 30; s.formData.value.shopId = null
  await s.submitForm(); assert.equal(saved[1].shopId, 2)
})

test('子分类继承上级归属，无法唯一确定店铺时不提交空归属分类', async () => {
  const saved = [], errors = []
  let shopCalls = 0
  const s = run('src/views/mall/product/category/CategoryForm.vue', {
    CommonStatusEnum: { ENABLE: 0 }, defineEmits: () => () => {},
    useMessage: () => ({ success() {}, error: text => errors.push(text) }),
    ShopApi: { getShopList: async () => { shopCalls++; return [] } },
    ProductCategoryApi: { createCategory: async data => saved.push({ ...data }) }
  }, 'submitForm,formData,formRef,formType,categories,formLoading')
  s.formRef.value = { validate: async () => true }; s.formType.value = 'create'
  s.categories.value = [{ id: 10, shopId: 2 }]; s.formData.value.parentId = 10
  await s.submitForm(); assert.equal(saved[0].shopId, 2); assert.equal(shopCalls, 0)
  s.formData.value.shopId = null; s.formData.value.parentId = 0
  await s.submitForm(); assert.equal(saved.length, 1); assert.equal(errors.length, 1)
  assert.equal(s.formLoading.value, false)
})

test('商品分类包含授权返回的空归属历史分类、兼容数字字符串，重新打开可加载新增分类', async () => {
  let rows = [{ id: 1, shopId: 2 }, { id: 2, shopId: null }, { id: 3, shopId: '2' }, { id: 4, shopId: 9 }]
  const s = run('src/views/mall/product/storeProduct/StoreProductForm.vue', {
    defineEmits: () => () => {}, productTags: [], handleTree: rows => rows,
    ProductCategoryApi: { getCategoryList: async () => rows }
  }, 'getTree,categoryTree')
  await s.getTree(2)
  assert.deepEqual(Array.from(s.categoryTree.value, item => item.id), [1, 2, 3])
  rows = [...rows, { id: 5, shopId: 2 }]
  await s.getTree(2)
  assert.deepEqual(Array.from(s.categoryTree.value, item => item.id), [1, 2, 3, 5])
})
test('角色菜单弹窗正确加载、重置和提交角色ID及所选菜单', async () => {
  const calls = { checked: [], saved: [], emitted: [] }
  const s = run('src/views/system/role/RoleAssignMenuForm.vue', {
    defineEmits: () => (...args) => calls.emitted.push(args), handleTree: rows => rows,
    MenuApi: { getSimpleMenusList: async () => [] }, PermissionApi: { getRoleMenuList: async id => [id * 10], assignRoleMenu: async data => calls.saved.push(data) }
  }, 'open,submitForm,formData,formRef,treeRef')
  s.formRef.value = { validate: async () => true, resetFields() {} }
  s.treeRef.value = { setCheckedNodes() {}, setChecked: id => calls.checked.push(id), getCheckedKeys: () => [20], getHalfCheckedKeys: () => [9] }
  await s.open({ id: 1, name: '角色一', code: 'one' }); await s.open({ id: 2, name: '角色二', code: 'two' }); await s.submitForm()
  assert.equal(s.formData.value.id, 2); assert.equal(calls.saved[0].roleId, 2)
  assert.deepEqual([...calls.saved[0].menuIds], [20, 9]); assert.deepEqual(calls.checked, [10, 20])
})
test('单店账号新增与编辑均不发送部门，角色页不再提供部门范围入口', async () => {
  const saved = []
  const s = run('src/views/system/user/UserForm.vue', {
    defineEmits: () => () => {}, CommonStatusEnum: { ENABLE: 0 },
    RoleApi: { getSimpleRoleList: async () => [] },
    PermissionApi: { getUserRoleList: async () => [], assignUserRole: async () => {} },
    checkPermi: () => true,
    UserApi: {
      getUser: async () => ({ id: 1, username: 'staff', nickname: '员工', deptId: 99, postIds: [], status: 0 }),
      createUser: async data => saved.push(data), updateUser: async data => saved.push(data)
    }
  }, 'open,submitForm,formData,formRef,formRules')
  s.formRef.value = { validate: async () => true, resetFields() {} }
  await s.open('create'); s.formData.value.username = 'staff'; s.formData.value.nickname = '员工'; s.formData.value.password = 'test-only'; await s.submitForm()
  await s.open('update',1); await s.submitForm()
  assert.equal(saved.length,2)
  assert.ok(saved.every(data => !Object.hasOwn(data,'deptId')))
  assert.equal(Object.hasOwn(s.formRules,'deptId'),false)
  assert.doesNotMatch(read('src/views/system/user/UserForm.vue'), /DeptApi|归属部门/)
  assert.doesNotMatch(read('src/views/system/role/index.vue'), /RoleDataPermissionForm|assign-role-data-scope/)
})

test('拖拽列表添加和删除通过v-model发出新数组，保留父组件原值', () => {
  const original = [{ id: 1 }], emitted = []
  const s = run('src/components/Draggable/index.vue', {
    defineProps: () => ({ modelValue: original, emptyItem: { id: 2 }, limit: 0 }), defineEmits: () => (name, value) => emitted.push(value), cloneDeep: value => structuredClone(value),
    array: () => ({ isRequired: true }), any: () => ({ def: () => ({}) }), propTypes: { number: { def: () => 0 } }
  }, 'handleAdd,handleDelete')
  s.handleAdd(); assert.equal(original.length, 1); assert.deepEqual(Array.from(emitted[0], row => row.id), [1, 2])
  s.handleDelete(0); assert.equal(original.length, 1); assert.equal(emitted[1].length, 0)
})
test('商品规格重建保留原SKU价格库存，规格名输入事件不被当作行数组', () => {
  const s = run('src/views/mall/product/storeProduct/StoreProductForm.vue', {
    defineEmits: () => () => {}, productTags: [], ElMessageBox: {}, handleTree: rows => rows
  }, 'attrs,manyFormValidate,rebuildSkuRows,formValidate')
  s.attrs.value = [{ value: '口味', detail: ['原味', '柠檬'] }]
  s.manyFormValidate.value = [{ sku: '原味', pic: '', price: 38, cost: 10, stock: 8, ot_price: 0, bar_code: '', integral: 0, detail: { 口味: '原味' } }]
  s.rebuildSkuRows(); assert.equal(s.manyFormValidate.value.length, 2); assert.equal(s.manyFormValidate.value[0].price, 38); assert.equal(s.manyFormValidate.value[0].stock, 8)
  const { descriptor } = compiler.parse(read('src/views/mall/product/storeProduct/StoreProductForm.vue'))
  assert.match(descriptor.template.content, /@change="rebuildSkuRows\(\)"/)
})
test('商品风味编辑沿用简介字段保存，配料保持独立且可清空风味', async () => {
  const saved = []
  const product = { id: 8, cate_id: 1, spec_type: 0, store_info: '清爽柑橘香', ingredients: '金酒、青柠', attr: { price: 38 }, items: [], attrs: [] }
  const s = run('src/views/mall/product/storeProduct/StoreProductForm.vue', {
    defineEmits: () => () => {}, productTags: [], ElMessageBox: {}, handleTree: rows => rows,
    StoreProductApi: { getStoreProductInfo: async () => ({ productInfo: structuredClone(product) }), createStoreProduct: async data => saved.push(JSON.parse(JSON.stringify(data))) }
  }, 'getInfo,submitForm,formValidate,formRef')
  s.formRef.value = { validate: async () => true }
  await s.getInfo(8)
  assert.equal(s.formValidate.value.store_info, '清爽柑橘香')
  s.formValidate.value.store_info = '果香浓郁\n回味微苦'
  await s.submitForm()
  assert.equal(saved[0].store_info, '果香浓郁\n回味微苦')
  assert.equal(saved[0].ingredients, '金酒、青柠')
  s.formValidate.value.store_info = ''; await s.submitForm()
  assert.equal(saved[1].store_info, '')
  const { descriptor } = compiler.parse(read('src/views/mall/product/storeProduct/StoreProductForm.vue'))
  assert.match(descriptor.template.content, /label="风味介绍" prop="store_info"[\s\S]*?v-model="formValidate.store_info"/)
})

test('管理员地图初次定位提供与点击选址相同的point和address，不调用真实地图', () => {
  const emitted = []
  const s = run('src/views/mall/store/shop/map.vue', {
    defineEmits: () => (...args) => emitted.push(args), useMessage: () => ({ error: e => { throw Error(e) } })
  }, 'onBaiduMapReady,choosedLocation')
  class Geolocation { getCurrentPosition(callback) { callback({ point: { lng: 116.4, lat: 39.9 }, address: { province: '北京', city: '北京', district: '东城', street: '示例路', street_number: '1号' } }) } }
  s.onBaiduMapReady({ BMap: { Geolocation } })
  assert.equal(s.choosedLocation.value.point.lng, 116.4); assert.equal(s.choosedLocation.value.point.lat, 39.9); assert.equal(s.choosedLocation.value.address, '北京北京东城示例路1号')
})
