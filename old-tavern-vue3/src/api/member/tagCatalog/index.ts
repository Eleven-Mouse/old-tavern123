import request from '@/config/axios'

export interface TagDefinition {
  id: number
  name: string
  customerVisible: boolean
  enabled: boolean
  version: number
}
export interface TagSelection {
  version: number
  tagIds: number[]
}
export interface TagBinding extends TagSelection {
  memberId: number
  requestId: string
  tagVersions: Record<number, number>
}
export const getTagCatalog = () => request.get<TagDefinition[]>({ url: '/member/tag-catalog/list' })
export const saveTagDefinition = (data: Omit<TagDefinition, 'id'> & { id?: number }) =>
  request.post<number>({ url: '/member/tag-catalog/save', data })
export const getTagSelection = (memberId: number) =>
  request.get<TagSelection>({ url: '/member/tag-catalog/member', params: { memberId } })
export const bindMemberTags = (data: TagBinding) =>
  request.post({ url: '/member/tag-catalog/bind', data })
