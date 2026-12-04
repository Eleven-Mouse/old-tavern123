export const pairingValidationError = (value: string): string => {
  if (!value) return '请填写配对码'
  if (value.length !== 16) return `配对码应为 16 位，当前输入 ${value.length} 位`
  if (/[A-F]/.test(value)) return '配对码应使用小写字母，请核对管理端原始配对码'
  if (!/^[0-9a-f]{16}$/.test(value)) return '配对码只能包含数字 0–9 和小写字母 a–f'
  return ''
}
