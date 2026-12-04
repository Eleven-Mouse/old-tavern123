// 重新生成 upload/release-files.json：覆盖 upload/ 下全部业务目录（admin/staff/backend/mp-weixin）及 README 交付说明。
const fs = require('fs')
const path = require('path')
const crypto = require('crypto')

const ROOT = 'D:/Project/yshop-drink/upload'
const DIRS = ['admin', 'staff', 'backend', 'mp-weixin']
const EXTRA_FILES = ['README-本次打包.md']

function walk(rel, out) {
  const full = path.join(ROOT, rel)
  for (const name of fs.readdirSync(full)) {
    const childRel = rel ? rel + '/' + name : name
    const childFull = path.join(full, name)
    const stat = fs.statSync(childFull)
    if (stat.isDirectory()) walk(childRel, out)
    else out.push(childRel)
  }
}

const files = []
for (const d of DIRS) {
  if (!fs.existsSync(path.join(ROOT, d))) throw new Error('missing dir: ' + d)
  walk(d, files)
}
for (const f of EXTRA_FILES) {
  if (!fs.existsSync(path.join(ROOT, f))) throw new Error('missing file: ' + f)
  files.push(f)
}
files.sort()

const entries = files.map(rel => {
  const data = fs.readFileSync(path.join(ROOT, rel))
  return {
    path: rel,
    size: data.length,
    sha256: crypto.createHash('sha256').update(data).digest('hex'),
  }
})
fs.writeFileSync(path.join(ROOT, 'release-files.json'), JSON.stringify(entries, null, 2) + '\n')
console.log('entries:', entries.length)
const byTop = {}
for (const e of entries) { const t = e.path.split('/')[0]; byTop[t] = (byTop[t] || 0) + 1 }
console.log(byTop)
