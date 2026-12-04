export const productOptions = product => Object.entries(product?.productValue || {}).map(([spec, sku]) => {
  const price = sku?.price == null || sku.price === '' ? NaN : Number(sku.price)
  const stock = sku?.stock == null ? null : Number(sku.stock)
  const validPrice = Number.isFinite(price) && price >= 0
  const available = !!spec.trim() && validPrice && (stock === null || (Number.isFinite(stock) && stock > 0))
  const name = spec.replace(/[,|]/g, ' / ') || '规格缺失'
  return { spec, price, stock, available, label: `${name} · ${validPrice ? '¥' + price.toFixed(2) : '价格待确认'}${available ? '' : '（不可选）'}` }
})
