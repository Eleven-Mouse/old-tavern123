// 只接收下单请求；资金或外部交易操作不进入本队列。
export function createOfflineQueue({ read, write, identity, send, query, cancel, now = Date.now, changed = () => {} }) {
  let inFlight = null
  const all = () => read() || []
  const owned = () => all().filter(e => String(e.payload.staffId) === String(identity().staffId))
  const save = entry => {
    const entries = all(), index = entries.findIndex(e => e.id === entry.id)
    if (index < 0) entries.push(entry)
    else entries[index] = entry
    // 写失败直接抛出，绝不能在持久化之前发送请求。
    write(entries); changed()
  }
  function enqueue(payload, display) {
    const owner = identity()
    if (!owner.token || !owner.staffId || String(owner.staffId) !== String(payload.staffId)) throw new Error('原员工身份不一致')
    const existing = all().find(e => e.id === payload.requestId)
    if (existing) {
      if (JSON.stringify(existing.payload) !== JSON.stringify(payload)) throw new Error('原请求已保存，不能修改后重交')
      return existing
    }
    const entry = { id: payload.requestId, payload: JSON.parse(JSON.stringify(payload)), display,
      savedAt: now(), state: 'SAVED', attempts: 0, nextAt: 0, reason: '' }
    save(entry); return entry
  }
  function flush(forceId) {
    if (inFlight) return inFlight
    inFlight = run(forceId).finally(() => { inFlight = null })
    return inFlight
  }
  async function run(forceId) {
    const owner = identity()
    if (!owner.token || !owner.staffId) return
    for (const entry of owned()) {
      if (['DELIVERED', 'CANCELLED', 'BLOCKED'].includes(entry.state)) continue
      if (forceId ? entry.id !== forceId : entry.nextAt > now()) continue
      if (identity().token !== owner.token || String(identity().staffId) !== String(owner.staffId)) return
      try {
        // 应用关闭时的SENDING也必须先查原结果。
        if (entry.state === 'UNKNOWN' || entry.state === 'SENDING') {
          const result = await query(entry.id)
          if (identity().token !== owner.token) return
          if (result.status === 'DELIVERED' && result.orderId) { save({ ...entry, state: 'DELIVERED', result, reason: '' }); continue }
          if (result.status === 'CANCELLED') { save({ ...entry, state: 'CANCELLED', reason: '服务端已确认取消' }); continue }
          if (result.status !== 'RESERVED') throw new Error('原请求仍未核实，请勿重复下单')
        }
        if (identity().token !== owner.token) return
        entry.state = 'SENDING'; save(entry)
        const result = await send(entry.payload)
        if (identity().token !== owner.token) return
        if (result?.status !== 'DELIVERED' || !result.orderId) throw new Error('返回结果不完整，正在核实原请求')
        save({ ...entry, result, state: 'DELIVERED', reason: '' })
      } catch (error) {
        entry.attempts += 1
        entry.nextAt = now() + Math.min(300000, 2000 * 2 ** Math.min(entry.attempts - 1, 8))
        entry.state = error.business ? 'BLOCKED' : 'UNKNOWN'
        entry.reason = error.message || '结果未知，请勿重复下单'
        save(entry)
        if (error.auth) return
      }
    }
  }
  function cancelDraft(id) {
    if (inFlight) return Promise.reject(new Error('正在提交，请等待原请求结果'))
    inFlight = cancelOne(id).finally(() => { inFlight = null })
    return inFlight
  }
  async function cancelOne(id) {
    const entry = owned().find(e => e.id === id)
    if (!entry || entry.state === 'DELIVERED') throw new Error('已送达请求不能作为草稿取消')
    const owner = identity()
    const result = await cancel(id)
    if (identity().token !== owner.token) return
    if (!['DELIVERED', 'CANCELLED'].includes(result?.status)) throw new Error('服务端未确认取消，请保留原草稿')
    if (result.status === 'DELIVERED' && !result.orderId) throw new Error('原订单结果不完整，请保留草稿并核实')
    save({ ...entry, result, state: result.status === 'DELIVERED' ? 'DELIVERED' : 'CANCELLED', reason: '' })
  }
  return { enqueue, flush, list: owned, cancelDraft }
}
