import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../utils/menu-category.js', import.meta.url), 'utf8')
const { arrangeMenuCategories } = await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`)

test('按父子层级排列并保持后台分类编号和商品归属', () => {
  const products = [{ id: 100, storeName: '清爽特调' }]
  const input = [
    { id: 20, parentId: 10, name: '清爽特调', goodsList: products },
    { id: 10, parentId: 0, name: '入门之约', goodsList: [] },
    { id: 30, parentId: 0, name: '暗红之约', goodsList: [] },
    { id: 40, parentId: 30, name: '玫瑰特调', goodsList: [] }
  ]
  const result = arrangeMenuCategories(input)
  assert.deepEqual(result.map(item => item.id), [10, 20, 30, 40])
  assert.equal(result[1].rootId, 10)
  assert.equal(result[1].isChild, true)
  assert.equal(result[1].goodsList, products)
  assert.equal(input[0].rootId, undefined)
})

test('隐藏父分类未启用的二级分类，保留空分类供后台继续配置', () => {
  const result = arrangeMenuCategories([
    { id: 1, parentId: 0, goodsList: [] },
    { id: 2, parentId: 99, goodsList: [{ id: 100 }] }
  ])
  assert.deepEqual(result.map(item => item.id), [1])
})

test('兼容旧数据的空父编号及字符串父编号', () => {
  assert.deepEqual(arrangeMenuCategories([
    { id: 1, parentId: null }, { id: 2, parentId: '1' }
  ]).map(item => item.rootId), [1, 1])
  assert.deepEqual(arrangeMenuCategories([]), [])
})
