const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

const source = fs.readFileSync(path.join(__dirname, '../utils/image.js'), 'utf8')
  .replace(/import .* from .*\r?\n/, '').replace(/export function/g, 'function')
const config = fs.readFileSync(path.join(__dirname, '../config/index.js'), 'utf8').replace(/export /g, '')

const TEST_HOST = 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'
function fixture(env, server = TEST_HOST) {
  const context = vm.createContext({ process: { env: { NODE_ENV: env } } })
  vm.runInContext(config.replace(/const TEST_SERVER_URL = '[^']+'/, `const TEST_SERVER_URL = '${server}'`)
    + '\n' + source + '\nglobalThis.urls = { server: VUE_APP_SERVER_URL, api: VUE_APP_API_URL, upload: VUE_APP_UPLOAD_URL, resources: VUE_APP_RESOURCES_URL }', context)
  return context
}
const { isImageUrl, resolveImageUrl } = fixture()

test('顾客端开发、发布及未指定模式均固定测试后端，API与上传不选回localhost', () => {
  for (const env of ['development', 'production', 'test', undefined]) {
    const { urls } = fixture(env)
    assert.equal(urls.server, TEST_HOST)
    assert.equal(urls.api, TEST_HOST + '/app-api')
    assert.equal(urls.upload, TEST_HOST + '/app-api/infra/file/upload')
    assert.equal(urls.resources, TEST_HOST + '/static')
  }
})

test('图片渲染前拒绝测试文字、空值和非字符串，保留网络、静态及临时图片', () => {
  for (const value of ['测试', ' 测试 ', '', ' ', null, undefined, 123, {}, 'https://']) {
    assert.equal(isImageUrl(value), false)
  }
  for (const value of ['https://cdn.example.com/图片.jpg', 'http://tmp/avatar.jpg',
    '/static/images/mine/default.png', '../images/photo.png', './photo.png',
    'wxfile://tmp/avatar', 'file:///tmp/photo.jpg', 'blob:https://example.com/id',
    'data:image/png;base64,aGVsbG8=', ' https://cdn.example.com/photo.jpg ']) {
    assert.equal(isImageUrl(value), true)
  }
})

test('本地文件图片去除空格并通过当前 API 服务器加载', () => {
  for (const host of ['localhost', '127.0.0.1']) {
    assert.equal(resolveImageUrl(` http://${host}:48081/admin-api/infra/file/4/get/photo.jpg `),
      TEST_HOST + '/admin-api/infra/file/4/get/photo.jpg')
  }
})

test('静态资源、远程图片和其他端口的服务保留原地址', () => {
  for (const url of ['/static/tavern/interior.jpg', 'https://cdn.example.com/photo.jpg',
    'http://localhost:5188/test-products/1.jpg', 'http://localhost:48081/other/photo.jpg']) {
    assert.equal(resolveImageUrl(url), url)
  }
  assert.equal(resolveImageUrl(null), '')
})

test('修改统一服务器配置后，API、上传及旧图片地址同步切换', () => {
  const f = fixture('development', 'http://10.0.0.9:9090')
  assert.equal(f.urls.api, 'http://10.0.0.9:9090/app-api')
  assert.equal(f.urls.upload, 'http://10.0.0.9:9090/app-api/infra/file/upload')
  assert.equal(f.resolveImageUrl('https://apidc.yixiang.co/admin-api/infra/file/4/get/photo.jpg'),
    'http://10.0.0.9:9090/admin-api/infra/file/4/get/photo.jpg')
  const prod = fixture('production')
  assert.equal(prod.urls.api, prod.urls.server + '/app-api')
  assert.equal(prod.resolveImageUrl('http://localhost:48081/admin-api/infra/file/4/get/photo.jpg'),
    prod.urls.server + '/admin-api/infra/file/4/get/photo.jpg')
})

test('商品缩略图地址只改写支持的文件名，其他图片保留原图', () => {
  const f = fixture()
  const name = 'a'.repeat(64) + '.jpg'
  const original = 'http://localhost:48081/admin-api/infra/file/4/get/' + name
  assert.equal(f.productThumbnailUrl(12, original), TEST_HOST + '/app-api/product/thumbnail/12/' + name)
  assert.equal(f.productThumbnailUrl(12, 'https://example.com/photo.jpg'), 'https://example.com/photo.jpg')
  assert.equal(f.productThumbnailUrl('bad', original), TEST_HOST + '/admin-api/infra/file/4/get/' + name)
})


test('轮播缩略图仅改写受支持的本地图片地址', () => {
  const f = fixture()
  const name = 'b'.repeat(64) + '.jpg'
  assert.equal(f.galleryThumbnailUrl(8, 'http://localhost:48081/admin-api/infra/file/4/get/' + name),
    TEST_HOST + '/app-api/product/gallery-thumbnail/8/' + name)
  assert.equal(f.galleryThumbnailUrl(8, 'https://example.test/photo.jpg'), '')
})

test('兑礼图片仅使用受支持的缩略图地址', () => {
  const f = fixture()
  const name = 'c'.repeat(64) + '.png'
  assert.equal(f.giftThumbnailUrl(9, 'http://localhost:48081/admin-api/infra/file/4/get/' + name),
    TEST_HOST + '/app-api/score/offline/gift-thumbnail/9/' + name)
  assert.equal(f.giftThumbnailUrl(9, 'https://example.test/photo.png'), '')
})

test('分类图片仅使用受支持的缩略图地址', () => {
  const f = fixture()
  const name = 'd'.repeat(64) + '.jpg'
  assert.equal(f.categoryThumbnailUrl(3, 'http://localhost:48081/admin-api/infra/file/4/get/' + name),
    TEST_HOST + '/app-api/product/category-thumbnail/3/' + name)
  assert.equal(f.categoryThumbnailUrl(3, 'https://example.test/photo.jpg'), '')
})
