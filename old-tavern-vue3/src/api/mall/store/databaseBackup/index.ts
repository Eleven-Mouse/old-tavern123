import request from '@/config/axios'

export interface BackupFile {
  name: string
  size: number
  createTime: number
  source: string
  verified: boolean
  sha256: string
}

export const getList = () => request.get<BackupFile[]>({ url: '/store/database-backup/list' })
export const create = () => request.post<BackupFile>({ url: '/store/database-backup/create' })
export const restore = (fileName: string, confirmation: string) =>
  request.post({ url: '/store/database-backup/restore', data: { fileName, confirmation } })

export interface BackupRun {
  name: string; source: string; status: string; startedAt: number; finishedAt: number
  size: number; sha256: string; error: string; deleted: boolean; verified: boolean
}
export interface BackupStatus {
  enabled: boolean; cron: string; timezone: string; retentionDays: number
  nextRun: string | null; running: boolean; offsiteCopyConfigured: boolean; history: BackupRun[]
}
export const getStatus = () => request.get<BackupStatus>({ url: '/store/database-backup/status' })
