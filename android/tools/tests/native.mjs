export async function installNative(page) {
  const requests = new Map()
  const saves = new Map()
  const completedSaves = []
  let sequence = 0
  let busy = 0
  await page.exposeBinding('__androidDispatch', async (_, method, args) => {
    switch (method) {
      case 'httpOpen': {
        const id = String(++sequence)
        requests.set(id, { args, chunks: [], controller: new AbortController() })
        return { id }
      }
      case 'httpWrite': requests.get(args.id).chunks.push(Buffer.from(args.data, 'base64')); return null
      case 'httpSend': {
        const state = requests.get(args.id)
        const url = new URL(state.args.url)
        // 外部更新检查不依赖测试机器的互联网连接。
        if (url.hostname !== '127.0.0.1') {
          state.response = new Response('[]', { headers: { 'Content-Type': 'application/json' } })
        } else {
          state.response = await fetch(url, {
            method: state.args.method, headers: state.args.headers,
            body: ['GET', 'HEAD'].includes(state.args.method) ? undefined : Buffer.concat(state.chunks),
            signal: state.controller.signal, redirect: args.redirect,
          })
        }
        state.reader = state.response.body?.getReader()
        return { status: state.response.status, statusText: state.response.statusText, headers: [...state.response.headers], url: state.response.url || url.href, redirected: state.response.redirected }
      }
      case 'httpRead': {
        const state = requests.get(args.id)
        if (!state) throw new Error('请求已停止')
        const chunk = state.reader ? await state.reader.read() : { done: true }
        if (chunk.done) { requests.delete(args.id); return { done: true } }
        return { done: false, data: Buffer.from(chunk.value).toString('base64') }
      }
      case 'httpCancel': {
        const state = requests.get(args.id)
        state?.controller.abort()
        await state?.reader?.cancel().catch(() => {})
        requests.delete(args.id)
        return null
      }
      case 'saveOpen': {
        const id = String(++sequence)
        saves.set(id, { name: args.name, chunks: [] })
        return { id, uri: `content://test/${id}` }
      }
      case 'saveWrite': saves.get(args.id).chunks.push(Buffer.from(args.data, 'base64')); return null
      case 'saveCommit': {
        const save = saves.get(args.id)
        completedSaves.push({ name: save.name, bytes: Buffer.concat(save.chunks) })
        saves.delete(args.id)
        return `content://test/${args.id}`
      }
      case 'saveAbort': saves.delete(args.id); return null
      case 'setBusy': busy = args.count; return null
      case 'notificationPermission': return 'granted'
      case 'requestNotifications': return 'granted'
      case 'consumeImportLink': return null
      default: return null
    }
  })
  await page.addInitScript(() => {
    const bridge = {
      onmessage: null,
      postMessage(raw) {
        const message = JSON.parse(raw)
        window.__androidDispatch(message.method, message.args).then(
          (value) => bridge.onmessage?.({ data: JSON.stringify({ id: message.id, value }) }),
          (error) => bridge.onmessage?.({ data: JSON.stringify({ id: message.id, error: error.message }) }),
        )
      },
    }
    window.OddlyNative = bridge
  })
  return { completedSaves, requests, saves, get busy() { return busy } }
}
