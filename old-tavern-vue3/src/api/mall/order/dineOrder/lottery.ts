import request from '@/config/axios'

export const lotteryPage = (params: Record<string, unknown>) =>
  request.get({ url: '/consumption-lottery/page', params })
