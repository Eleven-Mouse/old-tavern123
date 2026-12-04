import request from '@/config/axios'

export interface Member { id: number; nickname: string; avatar: string; memberCode: string; mobile: string }
export interface Bottle { id: number; name: string; specification: string; photo: string; initialQuantity: number; remainingQuantity: number; expireTime: number; expired: boolean; remark: string; operatorId: number; createTime: number }
export interface Withdrawal { id: number; quantity: number; operatorId: number; createTime: number }
export interface Create { memberId: number; name: string; specification: string; photo: string; quantity: number; expireTime: string; remark: string; requestId: string }
export interface CreateWithPhotos { memberId: number; name: string; specification: string; photos: string[]; quantity: number; expireTime: string; remark: string; requestId: string }
export interface Photo { id: number; url: string }
export interface Withdraw { memberId: number; storageId: number; quantity: number; requestId: string }
export const searchMembers = (keyword: string) => request.get<Member[]>({ url: '/member/bottle-storage/members', params: { keyword } })
export const list = (memberId: number, pageNo: number) => request.get<{ list: Bottle[]; total: number }>({ url: '/member/bottle-storage/page', params: { memberId, pageNo, pageSize: 10 } })
export const history = (memberId: number, storageId: number, pageNo: number) => request.get<{ list: Withdrawal[]; total: number }>({ url: '/member/bottle-storage/history', params: { memberId, storageId, pageNo, pageSize: 10 } })
export const create = (data: Create) => request.post<number>({ url: '/member/bottle-storage/create', data })
export const createWithPhotos = (data: CreateWithPhotos) => request.post<number>({ url: '/member/bottle-photos/create', data })
export const listPhotos = (memberId: number, storageId: number) => request.get<Photo[]>({ url: '/member/bottle-photos/list', params: { memberId, storageId } })
export const withdraw = (data: Withdraw) => request.post<number>({ url: '/member/bottle-storage/withdraw', data })
