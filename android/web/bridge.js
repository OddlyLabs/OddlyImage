/* 安卓容器协议：在上游入口执行前安装，HTTP 响应按需读取，上传和保存分块传输。 */
(() => {
  const native = globalThis.OddlyNative
  if (!native) return
  Object.defineProperty(navigator, 'standalone', { value: true })
  const pending = new Map()
  let sequence = 0
  native.onmessage = (event) => {
    const message = JSON.parse(event.data)
    const entry = pending.get(message.id)
    if (!entry) return
    pending.delete(message.id)
    if (message.error) entry.reject(new Error(message.error))
    else entry.resolve(message.value)
  }

  function call(method, args = {}) {
    return new Promise((resolve, reject) => {
      const id = String(++sequence)
      pending.set(id, { resolve, reject })
      try { native.postMessage(JSON.stringify({ id, method, args })) }
      catch (error) { pending.delete(id); reject(error) }
    })
  }

  const encode = (bytes) => {
    let text = ''
    for (let offset = 0; offset < bytes.length; offset += 8192) text += String.fromCharCode(...bytes.subarray(offset, offset + 8192))
    return btoa(text)
  }
  const decode = (text) => Uint8Array.from(atob(text), (char) => char.charCodeAt(0))
  const abortReason = (signal) => signal?.reason ?? new DOMException('请求已停止', 'AbortError')
  const rawFetch = globalThis.fetch.bind(globalThis)
  const chunkSize = 192 * 1024
  const abandonedBodies = typeof FinalizationRegistry === 'function'
    ? new FinalizationRegistry((id) => void call('httpCancel', { id }).catch(() => {}))
    : null

  globalThis.fetch = async (input, init) => {
    const request = new Request(input, init)
    const url = new URL(request.url)
    if (!/^https?:$/.test(url.protocol) || url.origin === location.origin) return rawFetch(input, init)
    const signal = request.signal
    if (signal.aborted) throw abortReason(signal)
    let id
    let controller
    let settled = false
    const token = {}
    const cancel = () => {
      if (id) void call('httpCancel', { id }).catch(() => {})
    }
    const settle = () => {
      if (settled) return
      settled = true
      signal.removeEventListener('abort', onAbort)
      abandonedBodies?.unregister(token)
    }
    const onAbort = () => {
      cancel()
      controller?.error(abortReason(signal))
      settle()
    }
    signal.addEventListener('abort', onAbort, { once: true })
    try {
      id = (await call('httpOpen', { url: request.url, method: request.method, headers: [...request.headers] })).id
      if (signal.aborted) { cancel(); throw abortReason(signal) }
      if (request.body) {
        const reader = request.body.getReader()
        try {
          for (;;) {
            const { value, done } = await reader.read()
            if (done) break
            for (let offset = 0; offset < value.length; offset += chunkSize) {
              if (signal.aborted) throw abortReason(signal)
              await call('httpWrite', { id, data: encode(value.subarray(offset, offset + chunkSize)) })
            }
          }
        } finally { reader.releaseLock() }
      }
      if (signal.aborted) throw abortReason(signal)
      const head = await call('httpSend', { id, redirect: request.redirect })
      if (signal.aborted) throw abortReason(signal)
      const nullBody = request.method === 'HEAD' || [204, 205, 304].includes(head.status)
      if (nullBody) { cancel(); settle() }
      const pull = async (ctrl) => {
        try {
          const chunk = await call('httpRead', { id })
          if (settled) return
          if (chunk.done) { settle(); ctrl.close() }
          else ctrl.enqueue(decode(chunk.data))
        } catch (error) {
          if (settled) return
          settle()
          cancel()
          ctrl.error(signal.aborted ? abortReason(signal) : new TypeError(error.message))
        }
      }
      const stream = nullBody ? null : new ReadableStream({
        start(ctrl) { controller = ctrl },
        pull,
        cancel() { settle(); cancel() },
      }, { highWaterMark: 0 })
      // 登记 JS 算法函数，避免 WebView 回收 Response 的原生包装对象时误取消活跃读取。
      if (stream) abandonedBodies?.register(pull, id, token)
      const response = new Response(stream, { status: head.status, statusText: head.statusText, headers: head.headers })
      Object.defineProperties(response, {
        url: { value: head.url },
        redirected: { value: head.redirected },
        type: { value: 'basic' },
      })
      return response
    } catch (error) {
      settle()
      cancel()
      throw signal.aborted ? abortReason(signal) : new TypeError(error.message)
    }
  }

  async function saveFile(data, name, opts = {}) {
    const blob = data instanceof Blob ? data : new Blob([data])
    if (opts.signal?.aborted) throw abortReason(opts.signal)
    const destination = await call('saveOpen', { name, mime: blob.type || 'application/octet-stream' })
    if (!destination) return null
    try {
      for (let offset = 0; offset < blob.size; offset += chunkSize) {
        if (opts.signal?.aborted) throw abortReason(opts.signal)
        await call('saveWrite', { id: destination.id, data: encode(new Uint8Array(await blob.slice(offset, offset + chunkSize).arrayBuffer())) })
        opts.onProgress?.(Math.min(offset + chunkSize, blob.size), blob.size)
      }
      if (opts.signal?.aborted) throw abortReason(opts.signal)
      return await call('saveCommit', { id: destination.id })
    } catch (error) {
      await call('saveAbort', { id: destination.id }).catch(() => {})
      throw error
    }
  }

  function openExternal(url) {
    try {
      const resolved = new URL(url, location.href)
      if (['https:', 'http:', 'mailto:'].includes(resolved.protocol) && resolved.origin !== location.origin) {
        void call('openExternal', { url: resolved.href }).catch(console.warn)
        return true
      }
    } catch {}
    return false
  }

  const rawOpen = window.open.bind(window)
  window.open = (url, target, features) => openExternal(url) ? null : rawOpen(url, target, features)
  const rawClick = HTMLAnchorElement.prototype.click
  const download = (anchor) => {
    void fetch(anchor.href).then((response) => {
      if (!response.ok) throw new Error(`下载失败（HTTP ${response.status}）`)
      return response.blob()
    }).then((blob) => saveFile(blob, anchor.download || 'image.png')).catch((error) => {
      window.dispatchEvent(new CustomEvent('oddly-error', { detail: error.message }))
    })
  }
  HTMLAnchorElement.prototype.click = function () {
    if (this.hasAttribute('download')) return download(this)
    if (!openExternal(this.href)) rawClick.call(this)
  }
  document.addEventListener('click', (event) => {
    const anchor = event.target.closest?.('a')
    if (!anchor) return
    if (anchor.hasAttribute('download')) { event.preventDefault(); download(anchor) }
    else if (openExternal(anchor.href)) event.preventDefault()
  }, true)

  // APK 的资源由版本管理，避免旧网页 Service Worker 覆盖新安装包中的资源。
  if ('serviceWorker' in navigator) {
    void navigator.serviceWorker.getRegistrations().then((items) => items.forEach((item) => item.unregister()))
    Object.defineProperty(navigator.serviceWorker, 'register', { value: async () => ({}) })
  }

  class AndroidNotification extends EventTarget {
    static permission = 'default'
    static async requestPermission() {
      this.permission = await call('requestNotifications')
      return this.permission
    }
    constructor(title, options = {}) {
      super()
      void call('notify', { title, body: options.body || '' }).catch(console.warn)
    }
    close() {}
  }
  globalThis.Notification = AndroidNotification
  void call('notificationPermission').then((permission) => { AndroidNotification.permission = permission })

  function handleBack() {
    const event = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })
    window.dispatchEvent(event)
    if (event.defaultPrevented) return true
    const focused = document.activeElement
    if (focused instanceof HTMLElement && (focused.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(focused.tagName))) {
      focused.blur()
      return true
    }
    return false
  }

  globalThis.OddlyAndroid = Object.freeze({ call, saveFile, handleBack })
  const theme = () => void call('theme', { dark: document.documentElement.classList.contains('dark') }).catch(console.warn)
  new MutationObserver(theme).observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })
  theme()
})()
