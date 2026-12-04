// 后端文件图片地址改写：数据库文件配置历史上以 localhost 等域名生成图片地址，
// 真机无法访问；统一改写到当前后端域名后再加载，对齐顾客端 utils/image.js 行为。
const SERVER_ROOT = process.env.NODE_ENV === 'development'
  ? 'http://localhost:48081'
  : 'https://old-tavern-local-test-336585-6-1518512117.sh.run.tcloudbase.com'
const FILE_URL_ORIGINS = [
  'http://localhost:48081',
  'http://127.0.0.1:48081',
  'https://apidc.yixiang.co',
  SERVER_ROOT,
]

export function resolveImageUrl(value) {
  const url = String(value || '').trim()
  const origin = FILE_URL_ORIGINS.find((item) => url.startsWith(item + '/admin-api/infra/file/'))
  return origin ? SERVER_ROOT + url.slice(origin.length) : url
}
