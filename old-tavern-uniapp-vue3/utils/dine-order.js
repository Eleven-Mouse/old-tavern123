import { dineOrderV2GuestSubmit as dineOrderGuestSubmit, dineOrderV2Submit as dineOrderSubmit, dineOrderBenefitSubmit } from '@/api/order'
import { useMainStore } from '@/store/store'
import { ensureCartItemIds, consumeSubmittedCart, dineCartKey } from '@/utils/cart'

const PENDING_KEY = 'dine-order-pending-requests'
const inFlight = new Map()
let retrying

export function createRequestId() {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 12)}`
}

export function isNetworkError(error) {
  return !error || (!error.data && !error.res && !error.toLogin)
}

export function savePendingDineOrder(entry) {
  const pending = uni.getStorageSync(PENDING_KEY) || []
  const memberId = entry.channel === 'member' ? useMainStore().member?.id : null
  const current = { ...entry, memberId: entry.memberId ?? memberId }
  const main = useMainStore()
  const payload = entry.payload || entry
  const storageKey = dineCartKey(main)
  if (!storageKey || String(main.tableInfo?.tableId) !== String(payload.tableId)
    || main.tableInfo?.sessionToken !== payload.tableSessionToken) {
    throw { data: { code: 409, msg: '桌台或账号已变化，请返回酒单重新确认' } }
  }
  const cart = ensureCartItemIds(uni.getStorageSync(storageKey) || [])
  uni.setStorageSync(storageKey, cart)
  current.cartStorageKey = storageKey
  if (pending.some(item => sameTableSession(item, current) && item.cartStorageKey !== storageKey)) {
    uni.showToast({ title: '本桌有待确认订单，请先等待原订单结果', icon: 'none' })
    throw { data: { code: 409, msg: '本桌有其他上下文的待确认订单' } }
  }
  const existing = pending.find(item => requestKey(item) === requestKey(current)
    || (sameTableSession(item, current) && item.cart?.some(row => cart.some(value => value.cartItemId === row.cartItemId))))
  if (existing?.channel === 'member' && (!useMainStore().isLogin
    || String(existing.memberId) !== String(useMainStore().member?.id))) {
    uni.showToast({ title: '请恢复原会员身份后重试待提交订单', icon: 'none' })
    throw { data: { code: 409, msg: '待提交订单所属会员已变化' } }
  }
  const data = entry.payload || entry
  const quantities = new Map((data.productId || []).map((id, index) => [
    JSON.stringify([String(id), data.spec[index], data.itemRemark?.[index] || '']), Number(data.number[index])
  ]))
  current.cart = entry.cart || cart.map(item => ({ ...item, number: Math.min(Number(item.number),
    quantities.get(JSON.stringify([String(item.id), (item.valueStr || '').replace(/,/g, '|'), item.itemRemark || ''])) || 0)
  })).filter(item => item.number > 0)
  if (existing) {
    if (!existing.cart) {
      existing.cart = current.cart
      uni.setStorageSync(PENDING_KEY, pending)
    }
    return existing
  }
  pending.push(current)
  uni.setStorageSync(PENDING_KEY, pending)
  return current
}

function sameTableSession(a, b) {
  const first = a.payload || a; const second = b.payload || b
  return String(first.tableId) === String(second.tableId) && first.tableSessionToken === second.tableSessionToken
}

function requestKey(entry) {
  const data = entry.payload || entry
  return JSON.stringify([entry.channel || 'guest', entry.memberId ?? null, String(data.tableId),
    data.tableSessionToken, String(data.shopId), String(data.couponId || ''), data.remark || '', data.useGift ?? null,
    (data.productId || []).map(String), (data.spec || []).map(String),
    (data.number || []).map(String), data.itemRemark || []])
}

function removePending(requestId) {
  const pending = uni.getStorageSync(PENDING_KEY) || []
  uni.setStorageSync(PENDING_KEY, pending.filter(item => (item.payload || item).requestId !== requestId))
}

function sendPending(entry) {
  if (entry.requiresReview) return Promise.reject({ data: { code: 409, msg: '原桌已失效，请联系员工核对待提交商品' } })
  const payload = entry.payload || entry
  const requestId = payload.requestId
  if (inFlight.has(requestId)) return inFlight.get(requestId)
  const submitMember = typeof payload.useGift === 'boolean' ? dineOrderBenefitSubmit : dineOrderSubmit
  const sending = (entry.channel === 'member' ? submitMember(payload) : dineOrderGuestSubmit(payload))
    .then(result => {
      consumeSubmittedCart(entry.cart || [], entry.cartStorageKey)
      removePending(requestId)
      uni.$emit('dineOrderSubmitted', { requestId })
      return result
    }).catch(error => {
      const code = Number(error?.data?.code ?? error?.res?.data?.code)
      if (code === 1008016102 || code === 1008016108) {
        // 原请求内容留存供人工核对，不能换成新桌凭证自动补交。
        const pending = uni.getStorageSync(PENDING_KEY) || []
        uni.setStorageSync(PENDING_KEY, pending.map(item => (item.payload || item).requestId === requestId
          ? { ...item, requiresReview: true } : item))
      } else if (!isNetworkError(error)) removePending(requestId)
      throw error
    }).finally(() => inFlight.delete(requestId))
  inFlight.set(requestId, sending)
  return sending
}

export function submitDineOrder(entry) {
  // 发送前持久化原请求，响应丢失或页面重开时仍复用同一幂等编号。
  return sendPending(savePendingDineOrder(entry))
}

export function hasPendingDineOrder(tableId, sessionToken) {
  return (uni.getStorageSync(PENDING_KEY) || []).some(entry => {
    const payload = entry.payload || entry
    return String(payload.tableId) === String(tableId) && payload.tableSessionToken === sessionToken
  })
}

export async function retryTablePendingDineOrders(tableId, sessionToken) {
  const entries = (uni.getStorageSync(PENDING_KEY) || []).filter(entry => {
    const data = entry.payload || entry
    return String(data.tableId) === String(tableId) && data.tableSessionToken === sessionToken
  })
  for (const entry of entries) {
    if (!(uni.getStorageSync(PENDING_KEY) || []).some(item =>
      (item.payload || item).requestId === (entry.payload || entry).requestId)) continue
    const main = useMainStore()
    if (String(main.tableInfo?.tableId) !== String(tableId) || main.tableInfo?.sessionToken !== sessionToken) {
      uni.showToast({ title: '桌台已变化，请重新确认待提交订单', icon: 'none' })
      return false
    }
    if (entry.channel === 'member' && (!main.isLogin || entry.memberId == null
      || String(entry.memberId) !== String(main.member?.id))) {
      uni.showToast({ title: '请使用原会员身份重试待提交订单', icon: 'none' })
      return false
    }
    try {
      await sendPending(entry)
    } catch (error) {
      uni.showToast({ title: isNetworkError(error) ? '订单尚未确认，请稍后重试' : '订单校验失败，请重新确认', icon: 'none' })
      return false
    }
  }
  return true
}

export function retryPendingDineOrders() {
  if (retrying) return retrying
  retrying = (async () => {
    for (const entry of uni.getStorageSync(PENDING_KEY) || []) {
      if (entry.requiresReview) continue
      if (!entry.cart) continue
      if (!(uni.getStorageSync(PENDING_KEY) || []).some(item =>
        (item.payload || item).requestId === (entry.payload || entry).requestId)) continue
      const main = useMainStore()
      if (entry.channel === 'member' && (!main.isLogin || entry.memberId == null
        || String(entry.memberId) !== String(main.member?.id))) continue
      try {
        await sendPending(entry)
        uni.showToast({ title: '待提交订单已送达门店', icon: 'none' })
      } catch (error) {
        if (!isNetworkError(error)) uni.showToast({ title: '待提交订单校验失败，请重新确认后下单', icon: 'none' })
      }
    }
  })().finally(() => { retrying = null })
  return retrying
}
