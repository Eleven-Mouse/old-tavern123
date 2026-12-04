import { VUE_APP_SERVER_URL, FILE_URL_ORIGINS } from '@/config'

export function isImageUrl(value) {
  if (typeof value !== 'string') return false
  const url = value.trim()
  return /^(?:https?:\/\/[^/\s]+(?:[/?#]|$)|\/(?!\/)|\.\.?\/|wxfile:\/\/|file:\/\/|blob:|data:image\/)/i.test(url)
}

export function resolveImageUrl(value) {
  const url = (value || '').trim()
  const origin = FILE_URL_ORIGINS.find(origin => url.startsWith(origin + '/admin-api/infra/file/'))
  return origin ? VUE_APP_SERVER_URL + url.slice(origin.length) : url
}

export function productThumbnailUrl(id, value) {
  const original = resolveImageUrl(value)
  if (!/^\d+$/.test(String(id))) return original
  const match = original.match(/^https?:\/\/[^?#]+\/admin-api\/infra\/file\/\d+\/get\/([0-9a-f]{64}\.(?:jpg|jpeg|png))$/)
  return match ? VUE_APP_SERVER_URL + '/app-api/product/thumbnail/' + id + '/' + match[1] : original
}

export function galleryThumbnailUrl(id, value) {
  const thumbnail = productThumbnailUrl(id, value)
  return thumbnail === resolveImageUrl(value) ? '' : thumbnail.replace('/product/thumbnail/', '/product/gallery-thumbnail/')
}

export function giftThumbnailUrl(id, value) {
  const thumbnail = productThumbnailUrl(id, value)
  return thumbnail === resolveImageUrl(value) ? '' : thumbnail.replace('/product/thumbnail/', '/score/offline/gift-thumbnail/')
}

export function categoryThumbnailUrl(id, value) {
  const thumbnail = productThumbnailUrl(id, value)
  return thumbnail === resolveImageUrl(value) ? '' : thumbnail.replace('/product/thumbnail/', '/product/category-thumbnail/')
}
