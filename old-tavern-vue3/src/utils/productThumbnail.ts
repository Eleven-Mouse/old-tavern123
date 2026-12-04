export function productThumbnailUrl(id: string | number, image: string, isShow: string | number): string {
  if (String(isShow) !== '1' || !/^\d+$/.test(String(id)) || typeof image !== 'string') return image
  const match = image.match(/^https?:\/\/[^?#]+\/admin-api\/infra\/file\/\d+\/get\/([0-9a-f]{64}\.(?:jpg|jpeg|png))$/)
  return match ? `${import.meta.env.VITE_BASE_URL}/app-api/product/thumbnail/${id}/${match[1]}` : image
}
