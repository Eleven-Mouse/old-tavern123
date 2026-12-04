import request from '@/config/axios'

// codeUrl 为收款码图片地址的 JSON 数组字符串（最多 5 张），兼容历史单张裸 URL
export const get = (shopId: number) =>
  request.get<string>({ url: '/store/offline-payment-code', params: { shopId } })

export const save = (shopId: number, codeUrl: string) =>
  request.put({ url: '/store/offline-payment-code', data: { shopId, codeUrl } })

/** 把接口返回的原始字符串解析为图片地址列表（先试 JSON 数组，失败按单张 URL） */
export const parseCodes = (raw?: string | null): string[] => {
  const value = (raw || '').trim()
  if (!value) return []
  if (value.startsWith('[')) {
    try {
      const parsed = JSON.parse(value)
      if (Array.isArray(parsed)) {
        const codes = parsed.filter((item): item is string => typeof item === 'string' && !!item.trim())
        if (codes.length) return codes
      }
    } catch {
      // 非法 JSON 按单张 URL 兜底
    }
  }
  return [value]
}
