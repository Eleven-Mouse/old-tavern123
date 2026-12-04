import { computed, onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { TabletStaffError } from '@/api/mall/store/tablet/staff'
import { tableProductionBulk, tableProductionContext, tableProductionResult,
  type PendingTableProduction, type ProductionAction, type TableProductionContext } from '@/api/mall/store/tablet/tableProduction'

export function useTableProduction(options: {
  selectedId: Ref<number | undefined>
  staffToken: Ref<string>
  staffUserId: Ref<number | undefined>
  staffBusy: Ref<boolean>
  connected: Ref<boolean>
  error: Ref<string>
  lastUpdated: Ref<number>
  pending: Ref<PendingTableProduction | undefined>
  hasOtherPending: () => boolean
  matchesSnapshot: (context: TableProductionContext) => boolean
  storageKey: () => string
  refresh: () => Promise<void>
  expire: () => void
  message: { success: (text: string) => unknown; warning: (text: string) => unknown; error: (text: string) => unknown }
}) {
  const context = ref<TableProductionContext>()
  const loading = ref(false)
  const contextError = ref('')
  const syncing = ref(false)
  let controller: AbortController | undefined
  let generation = 0
  let disposed = false
  let loadedIdentity = ''
  let loadedTable: number | undefined
  const invalidate = (clear = true) => { generation++; controller?.abort(); if (clear) context.value = undefined }
  const read = async (snapshotReady?: Promise<void>) => {
    generation++
    controller?.abort()
    const current = generation
    const tableId = options.selectedId.value
    const identity = options.staffToken.value
    if (loadedIdentity !== identity || loadedTable !== tableId) context.value = undefined
    loadedIdentity = identity
    loadedTable = tableId
    contextError.value = ''
    loading.value = false
    if (disposed || tableId == null || !identity || (options.staffBusy.value && !snapshotReady) || !options.connected.value) return
    loading.value = !context.value
    controller = new AbortController()
    try {
      // 两份数据并行读取，但必须都完成后才能核对版本、恢复操作。
      const results = await Promise.allSettled([
        tableProductionContext(identity, tableId, controller.signal), snapshotReady ?? Promise.resolve()
      ])
      const [scope, snapshot] = results
      if (scope.status === 'rejected') throw scope.reason
      if (snapshot.status === 'rejected') throw snapshot.reason
      const next = scope.value
      if (!disposed && current === generation) {
        if (!options.matchesSnapshot(next)) {
          contextError.value = '桌台商品正在同步，请核对清单后重试'
          if (!snapshotReady) await options.refresh()
        } else context.value = next
      }
    } catch (failure) {
      if (disposed || current !== generation) return
      contextError.value = failure instanceof Error ? failure.message : '制作进度读取失败，请重试'
      if (snapshotReady) options.message.warning('数据同步失败，请核对后重试')
      if (failure instanceof TabletStaffError && [401, 403].includes(failure.code)) options.expire()
    } finally { if (current === generation) loading.value = false }
  }
  let background: { tableId: number | undefined; identity: string; dirty: boolean; promise: Promise<void> } | undefined
  const load = (): Promise<void> => {
    if (options.staffBusy.value || syncing.value) return Promise.resolve()
    const tableId = options.selectedId.value
    const identity = options.staffToken.value
    if (background?.tableId === tableId && background?.identity === identity) {
      background.dirty = true
      return background.promise
    }
    const task = { tableId, identity, dirty: false, promise: Promise.resolve() }
    background = task
    task.promise = (async () => {
      do {
        task.dirty = false
        await read()
      } while (task.dirty && !disposed && !options.staffBusy.value && !syncing.value
        && tableId === options.selectedId.value && identity === options.staffToken.value)
    })().finally(() => { if (background === task) background = undefined })
    return task.promise
  }
  watch([options.selectedId, options.staffToken, options.lastUpdated, options.connected, options.error], () => {
    if (options.staffBusy.value || syncing.value) {
      if (loadedIdentity !== options.staffToken.value || loadedTable !== options.selectedId.value || !options.connected.value) invalidate()
      return
    }
    void load()
  }, { flush: 'sync' })
  watch(options.staffBusy, busy => { if (busy) invalidate(false) }, { flush: 'sync' })

  const disabled = computed(() => syncing.value || loading.value || !context.value || !!contextError.value || !!context.value.disabledReason
    || !options.matchesSnapshot(context.value)
    || options.staffBusy.value || !!options.pending.value || options.hasOtherPending()
    || !options.connected.value || !!options.error.value)

  const synchronize = async () => {
    syncing.value = true
    try {
      const snapshotReady = options.refresh()
      const [, snapshot] = await Promise.allSettled([read(snapshotReady), snapshotReady])
      if (snapshot.status === 'rejected' && !contextError.value) {
        contextError.value = '数据同步失败，请核对后重试'
        options.message.warning(contextError.value)
      }
      // 并行查询可能跨过同一次业务更新，仅补拉一次范围，仍不一致则保持禁用。
      if (!disposed && contextError.value === '桌台商品正在同步，请核对清单后重试') await read(Promise.resolve())
    }
    finally { syncing.value = false }
  }
  const sendPending = async (lookupResult: boolean) => {
    const pending = options.pending.value
    const identity = options.staffToken.value
    const employee = options.staffUserId.value
    if (!pending || !identity || !employee || options.staffBusy.value || options.hasOtherPending()) return
    const key = options.storageKey()
    options.staffBusy.value = true
    try {
      // 没查到结果不等于原请求失败，仍只能重发原编号与原内容。
      const known = lookupResult ? await tableProductionResult(identity, pending.data.requestId) : null
      const result = known ?? await tableProductionBulk(identity, pending.tableId, pending.data)
      if (identity !== options.staffToken.value || employee !== options.staffUserId.value) return
      if (result.requestId !== pending.data.requestId || result.action !== pending.data.action
          || result.businessSessionId !== pending.data.businessSessionId || result.operatorId !== employee) {
        throw new Error('原操作结果与本机请求不一致，请联系管理员核对')
      }
      localStorage.removeItem(key)
      options.pending.value = undefined
      options.message.success(`${result.tableCode} 已${result.action === 'START' ? '开始制作' : '出品'} ${result.quantity} 份`)
    } catch (failure) {
      if (identity !== options.staffToken.value || employee !== options.staffUserId.value) return
      if (failure instanceof TabletStaffError && failure.code === 409) {
        localStorage.removeItem(key)
        options.pending.value = undefined
        options.message.warning(failure.message)
      } else {
        if (failure instanceof TabletStaffError && [401, 403].includes(failure.code)) options.expire()
        options.message.warning('整桌操作结果待核实，请使用原员工身份重试')
      }
    } finally {
      if (identity === options.staffToken.value && !disposed) void synchronize()
      options.staffBusy.value = false
    }
  }
  const retry = () => sendPending(true)
  const submit = async (action: ProductionAction) => {
    const current = context.value
    if (disabled.value || !current?.businessSessionId || current.requestedTableId !== options.selectedId.value
        || (action === 'START' ? current.pending : current.making) < 1) return
    const pending: PendingTableProduction = { tableId: current.requestedTableId, data: {
      action, businessSessionId: current.businessSessionId, contextRevision: current.contextRevision, requestId: crypto.randomUUID()
    } }
    try { localStorage.setItem(options.storageKey(), JSON.stringify(pending)) } catch {
      options.message.error('无法保存请求，请检查设备存储后重试'); return
    }
    options.pending.value = pending
    await sendPending(false)
  }
  onBeforeUnmount(() => { disposed = true; invalidate() })
  return { context, loading, contextError, disabled, syncing, load, synchronize, submit, retry }
}
