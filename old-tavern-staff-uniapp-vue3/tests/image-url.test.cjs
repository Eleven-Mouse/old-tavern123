const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

const source = fs.readFileSync(path.join(__dirname, '../utils/image.js'), 'utf8')
  .replace(/export function/g, 'function')

function fixture(env = 'production') {
  const context = vm.createContext({ process: { env: { NODE_ENV: env } } })
  vm.runInContext(source + '\nglobalThis.resolveImageUrl = resolveImageUrl', context)
  return context
}

test('测试构建下，历史 localhost/旧域名文件地址改写到当前测试后端并去除空格', () => {
  const { resolveImageUrl } = fixture()
  for (const origin of ['http://localhost:48081', 'http://127.0.0.1:48081', 'https://apidc.yixiang.co']) {
    assert.equal(
      resolveImageUrl(`${origin}/admin-api/infra/file/4/get/code.png`),
      'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/admin-api/infra/file/4/get/code.png'
    )
  }
  // 数据库文件配置 domain 曾带前导空格，地址两端空格必须剔除
  assert.equal(
    resolveImageUrl(' http://localhost:48081/admin-api/infra/file/4/get/code.png '),
    'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/admin-api/infra/file/4/get/code.png'
  )
})

test('开发构建下文件地址指向本地后端', () => {
  const { resolveImageUrl } = fixture('development')
  assert.equal(
    resolveImageUrl('https://apidc.yixiang.co/admin-api/infra/file/4/get/photo.jpg'),
    'http://localhost:48081/admin-api/infra/file/4/get/photo.jpg'
  )
})

test('静态资源、外链图片和其他路径保持原地址', () => {
  const { resolveImageUrl } = fixture()
  for (const url of [
    '/static/tavern/crest.png',
    'https://cdn.example.com/photo.jpg',
    'http://localhost:48081/app-api/other/photo.jpg',
    'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com/admin-api/infra/file/4/get/a.png'
  ]) {
    assert.equal(resolveImageUrl(url), url)
  }
  assert.equal(resolveImageUrl(''), '')
  assert.equal(resolveImageUrl(null), '')
})
