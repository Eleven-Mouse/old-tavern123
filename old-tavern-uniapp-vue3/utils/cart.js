export function cartItemKey(item) {
  return JSON.stringify([String(item.id), item.valueStr || '', item.itemRemark || ''])
}

export function ensureCartItemIds(items) {
  return items.map(item => ({ ...item, cartItemId: item.cartItemId || `${Date.now()}-${Math.random().toString(36).slice(2)}` }))
}

export function dineCartKey(main) {
  const table = main.tableInfo || {}
  if (!table.tableId || !table.sessionToken) return ''
  const memberId = main.isLogin ? main.member?.id : 'guest'
  if (memberId == null) return ''
  return 'dine-cart:' + JSON.stringify([String(table.tableId), table.sessionToken, String(memberId)])
}

export function consumeSubmittedCart(snapshot, storageKey) {
  if (!storageKey) return
  const submitted = new Map(snapshot.map(item => [item.cartItemId, Number(item.number)]))
  const remaining = (uni.getStorageSync(storageKey) || []).map(item => ({
    ...item, number: Number(item.number) - (submitted.get(item.cartItemId) || 0)
  })).filter(item => item.number > 0)
  uni.setStorageSync(storageKey, remaining)
}
