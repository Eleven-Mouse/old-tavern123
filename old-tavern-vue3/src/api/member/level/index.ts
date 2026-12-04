import request from '@/config/axios'
export const getLevelList = () => request.get({ url: '/member/gift/level/list' })
export const saveLevel = (data: any) => request.post({ url: '/member/gift/level/save', data })
