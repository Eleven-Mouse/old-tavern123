const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(
  path.join(__dirname, '../src/views/mall/store/tablet/pairingValidation.ts'),
  'utf8'
)
const sandbox = { exports: {} }
vm.runInNewContext(
  ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS }
  }).outputText,
  sandbox
)
const validate = sandbox.exports.pairingValidationError

test('完整小写配对码通过，保留前导零', () => {
  assert.equal(validate('0123456789abcdef'), '')
  assert.equal(validate('0000000000000000'), '')
})

test('漏位和超长均给出实际长度，不自动补齐或截断', () => {
  assert.match(validate('123456789abcdef'), /16 位，当前输入 15 位/)
  assert.match(validate('0123456789abcdef0'), /当前输入 17 位/)
})

test('阻止空值、自动大写、非法字符与分组空格', () => {
  assert.equal(validate(''), '请填写配对码')
  assert.match(validate('0123456789abcDEF'), /小写/)
  assert.match(validate('0123456789abcdeg'), /只能包含/)
  assert.match(validate('0123 56789abcdef'), /只能包含/)
})
