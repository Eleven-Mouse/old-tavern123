// 本地静态服务：仅为资源检查用，映射 /admin/ 与 /staff/ 到本次候选目录。不用于其他用途。
const http = require('http')
const fs = require('fs')
const path = require('path')

const ROUTES = {
  '/admin/': 'D:/Project/yshop-drink/yshop-drink-vue3/dist-cloudbase-admin-candidate',
  '/staff/': 'D:/Project/yshop-drink/tmp-cloudbase-staff-20261123-223326',
}

const MIME = {
  '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css',
  '.png': 'image/png', '.jpg': 'image/jpeg', '.gif': 'image/gif', '.ico': 'image/x-icon',
  '.svg': 'image/svg+xml', '.woff': 'font/woff', '.woff2': 'font/woff2',
  '.ttf': 'font/ttf', '.mp3': 'audio/mpeg', '.json': 'application/json', '.map': 'application/json',
}

http.createServer((req, res) => {
  const urlPath = decodeURIComponent(req.url.split('?')[0])
  const base = ROUTES[urlPath.startsWith('/staff/') ? '/staff/' : '/admin/']
  const rel = urlPath.replace(/^\/(admin|staff)\/?/, '')
  let filePath = path.join(base, rel || 'index.html')
  try {
    const stat = fs.statSync(filePath)
    if (stat.isDirectory()) filePath = path.join(filePath, 'index.html')
  } catch { /* missing -> 404 below */ }
  fs.readFile(filePath, (err, data) => {
    if (err) { res.writeHead(404); res.end('not found: ' + urlPath); return }
    res.writeHead(200, { 'Content-Type': MIME[path.extname(filePath).toLowerCase()] || 'application/octet-stream' })
    res.end(data)
  })
}).listen(18765, '127.0.0.1', () => console.log('static server on 127.0.0.1:18765'))
