const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const source = fs.readFileSync(path.join(__dirname, '../pages/order/detail.vue'), 'utf8')

test('服务员订单详情只展示制作进度，不提供制作或出品操作', () => {
  assert.match(source, /待制作 \{\{ it\.production\.pending \}\}/)
  assert.match(source, /制作中 \{\{ it\.production\.making \}\}/)
  assert.match(source, /已出品 \{\{ it\.production\.ready \}\}/)
  assert.doesNotMatch(source, /staffProduceItem|@tap="produce\(/)
})
