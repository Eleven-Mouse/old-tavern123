import request from '@/config/axios'

export interface TableVO {
  id: number
  shopId: number
  tableCode: string
  areaName: string
  qrToken: string
  status: number
  currentOrderId: number
  openedTime: Date
  sort: number
  remark: string
  createTime: Date
}

export interface TableQrcodeVO {
  tableId: number
  tableCode: string
  areaName: string
  qrToken: string
  qrcodeBase64: string
}

// 查询桌台分页
export const getTablePage = async (params: PageParam) => {
  return await request.get({ url: `/store/table/page`, params })
}

// 查询桌台列表（网格视图）
export const getTableList = async (shopId?: number) => {
  return await request.get({ url: `/store/table/list`, params: { shopId } })
}

// 查询桌台详情
export const getTable = async (id: number) => {
  return await request.get({ url: `/store/table/get?id=` + id })
}

// 新增桌台
export const createTable = async (data: TableVO) => {
  return await request.post({ url: `/store/table/create`, data })
}

// 修改桌台
export const updateTable = async (data: TableVO) => {
  return await request.put({ url: `/store/table/update`, data })
}

// 删除桌台
export const deleteTable = async (id: number) => {
  return await request.delete({ url: `/store/table/delete?id=` + id })
}

// 桌台操作：action 2换桌/3并桌/4分桌/5清台
export const operateTable = async (data: {
  action: number
  tableId: number
  fromTableId?: number
  orderId?: number
  reason?: string
}) => {
  return await request.post({ url: `/store/table/operate`, data })
}

// 获得单个桌码（PNG base64）
export const getTableQrcode = async (tableId: number) => {
  return await request.get({ url: `/store/table/qrcode?tableId=` + tableId })
}

// 批量导出桌码 zip
export const batchExportQrcode = async (shopId?: number) => {
  return await request.download({ url: `/store/table/qrcode/batch-export`, params: { shopId } })
}

// 重置桌码
export const resetQrcode = async (tableId: number) => {
  return await request.put({ url: `/store/table/qrcode/reset?tableId=` + tableId })
}
