const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

test('默认启动进入员工登录，待提交请求保留为工作台子页面', () => {
  const { pages } = JSON.parse(fs.readFileSync(path.join(__dirname, '../pages.json'), 'utf8'))
  assert.equal(pages[0].path, 'pages/login/index')
  assert.equal(pages.filter(page => page.path === 'pages/order/pending').length, 1)
  assert.ok(pages.some(page => page.path === 'pages/workbench/index'))
})
