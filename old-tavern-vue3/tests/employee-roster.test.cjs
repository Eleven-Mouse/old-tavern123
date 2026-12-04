const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm'), ts = require('typescript')
const scope = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/views/mall/salary/employeeRoster.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, scope)
const { payrollRoster, performanceRoster, serviceRoster } = scope.exports

test('工资按员工合并补差，保留最新操作对象、历史异议及未生成员工', () => {
  const base = { employeeId: 3, employeeName: '王宁', month: '2026-10', status: 'FROZEN', checked: true, openIssues: 0, baseAmount: 100, tierAmount: 200, rewardAmount: 10, totalAmount: 310, paidAmount: 300 }
  const records = [{ ...base, id: 1, revision: 1, openIssues: 1 }, { ...base, id: 2, revision: 2, baseAmount: -10, tierAmount: 0, rewardAmount: 5, totalAmount: -5, paidAmount: 0 }]
  const rows = scope.exports.payrollEmployees([{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }], records, '2026-10')
  assert.equal(rows.length, 2); assert.equal(rows[0].id, 2); assert.equal(rows[0].baseAmount, 90)
  assert.equal(rows[0].totalAmount, 305); assert.equal(rows[0].paidAmount, 300); assert.equal(rows[0].openIssues, 1)
  assert.equal(rows[1].totalAmount, null); assert.equal(records[0].totalAmount, 310)
})

test('同员工多版工资不重复补空行，停用员工历史工资仍保留且行键唯一', () => {
  const actual = [{ id: 11, employeeId: 3, employeeName: '原姓名', month: '2026-10', totalAmount: 200 }, { id: 12, employeeId: 3, employeeName: '原姓名', month: '2026-10', totalAmount: 50 }, { id: 13, employeeId: 9, employeeName: '离职员工', month: '2026-10', totalAmount: 300 }]
  const rows = payrollRoster([{ id: 3, nickname: '新姓名' }, { id: 4, nickname: '新员工' }], actual, '2026-10')
  assert.equal(rows.length, 4); assert.equal(rows.filter(row => row.employeeId === 3).length, 2)
  assert.equal(rows.find(row => row.employeeId === 9).totalAmount, 300)
  assert.equal(rows[0].employeeName, '原姓名'); assert.equal(new Set(rows.map(row => row.rowKey)).size, 4)
  assert.equal(rows.find(row => row.employeeId === 4).totalAmount, null)
})
test('业绩缺金额保持未知，历史员工不丢失，新员工补零但不伪造有业绩', () => {
  const records = [{ employeeId: 9, amount: null, knownAmount: 25, unknownAmountOrders: 1 }]
  const rows = performanceRoster([{ id: 3, nickname: '王宁' }], records)
  assert.equal(rows[0].amount, null); assert.equal(rows[0].knownAmount, 25); assert.equal(rows[0].hasPerformance, true)
  assert.equal(rows[1].employeeName, '王宁'); assert.equal(rows[1].hasPerformance, false); assert.equal(rows[1].amount, 0)
  assert.equal(records.length, 1)
})
test('本单服务统计补全员工姓名与零业绩，原未知实收不被零覆盖', () => {
  const result = serviceRoster([{ id: 3, nickname: '王宁' }, { id: 4, nickname: '李悦' }], [{ id: 3, name: '3', summary: { salesAmount: null } }])
  assert.equal(result.length, 2); assert.equal(result[0].name, '王宁'); assert.equal(result[0].summary.salesAmount, null)
  assert.equal(result[1].name, '李悦'); assert.equal(result[1].summary.orderCount, 0); assert.equal(result[1].summary.salesAmount, 0)
})
