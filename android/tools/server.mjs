import http from 'node:http'
import { readFile } from 'node:fs/promises'
import { resolve, extname } from 'node:path'

const root = resolve('android/app/src/main/assets')
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.svg': 'image/svg+xml', '.woff2': 'font/woff2', '.ttf': 'font/ttf' }
http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost')
  if (url.pathname === '/web/announcements.json') {
    res.writeHead(200, { 'Content-Type': 'application/json' }).end('[]')
    return
  }
  const path = resolve(root, '.' + decodeURIComponent(url.pathname))
  if (!path.startsWith(root + '/')) { res.writeHead(403).end(); return }
  try {
    const bytes = await readFile(path)
    res.writeHead(200, { 'Content-Type': types[extname(path)] || 'application/octet-stream' }).end(bytes)
  } catch { res.writeHead(404).end() }
}).listen(9327, '127.0.0.1')
