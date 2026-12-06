import { test, expect } from '@playwright/test'
import { installNative } from './native.mjs'

test('真实前端：导入配置、生成、参考图编辑、历史持久化与手机布局', async ({ page }, testInfo) => {
  const native = await installNative(page)
  const errors = []
  page.on('pageerror', (error) => errors.push(error.message))
  const params = new URLSearchParams({ provider: 'openai', apiUrl: 'http://127.0.0.1:9328/api-no-cors', apiKey: 'mock', apiMode: 'images', model: 'gpt-image-1', profileName: '安卓验证' })
  await page.goto(`/web/index.html?${params}`)
  await page.getByRole('button', { name: '导入', exact: true }).click()
  await expect(page.getByRole('button', { name: '生成图像', exact: true })).toBeVisible()
  const prompt = page.locator('[contenteditable="true"]').first()
  await prompt.fill('画一只蓝色的小猫')
  await page.getByRole('button', { name: '生成图像', exact: true }).click()
  await expect.poll(() => page.locator('img[src^="blob:"]').count()).toBeGreaterThan(0)
  await expect.poll(() => native.busy).toBe(0)
  await page.locator('.gallery-card').first().click()
  await page.getByRole('button', { name: '下载图片', exact: true }).click()
  await expect.poll(() => native.completedSaves.length).toBe(1)
  expect(native.completedSaves[0].bytes.subarray(0, 8)).toEqual(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]))
  await page.evaluate(() => window.OddlyAndroid.handleBack())
  const firstImages = await page.locator('img[src^="blob:"]').count()
  await page.reload()
  await expect.poll(() => page.locator('img[src^="blob:"]').count()).toBeGreaterThanOrEqual(firstImages)
  await expect(page.getByRole('button', { name: '生成图像', exact: true })).toBeVisible()
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==', 'base64')
  await page.locator('input[type="file"][accept*="image"]').first().setInputFiles({ name: 'reference.png', mimeType: 'image/png', buffer: png })
  await prompt.fill('把参考图改成绿色')
  await expect(page.getByRole('button', { name: '生成图像', exact: true })).toBeEnabled()
  await page.getByRole('button', { name: '生成图像', exact: true }).click()
  await expect.poll(() => page.locator('img[src^="blob:"]').count()).toBeGreaterThan(firstImages)
  await expect.poll(() => native.busy).toBe(0)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  expect(errors).toEqual([])
  await page.screenshot({ path: testInfo.outputPath('android-gallery.png'), fullPage: true })
})

test('桥接：二进制保存、进度、返回键及禁用网页缓存', async ({ page }) => {
  const native = await installNative(page)
  await page.goto('/web/index.html')
  await page.waitForFunction(() => Boolean(window.OddlyAndroid))
  const result = await page.evaluate(async () => {
    const bytes = Uint8Array.from({ length: 500000 }, (_, i) => i % 256)
    const progress = []
    const path = await window.OddlyAndroid.saveFile(new Blob([bytes], { type: 'image/png' }), '图片.png', { onProgress: (written) => progress.push(written) })
    const prevent = (event) => { if (event.key === 'Escape') event.preventDefault() }
    window.addEventListener('keydown', prevent)
    const back = window.OddlyAndroid.handleBack()
    window.removeEventListener('keydown', prevent)
    return { path, progress, back, registrations: (await navigator.serviceWorker.getRegistrations()).length }
  })
  expect(result.path).toMatch(/^content:/)
  expect(result.progress).toEqual([196608, 393216, 500000])
  expect(result.back).toBe(true)
  expect(result.registrations).toBe(0)
  expect(native.completedSaves).toHaveLength(1)
  expect(native.completedSaves[0].name).toBe('图片.png')
  expect(native.completedSaves[0].bytes.equals(Buffer.from(Uint8Array.from({ length: 500000 }, (_, i) => i % 256)))).toBe(true)
})

test('桥接：同源 Request 保留请求体、请求头与方法', async ({ page }) => {
  await installNative(page)
  await page.route('**/web/native-request-test', (route) => route.fulfill({
    json: { method: route.request().method(), body: route.request().postData(), header: route.request().headers()['x-test'] },
  }))
  await page.goto('/web/index.html')
  const result = await page.evaluate(async () => {
    const request = new Request(new URL('/web/native-request-test', location.href), {
      method: 'POST',
      body: '同源请求内容',
      headers: { 'X-Test': 'preserved' },
    })
    return await (await fetch(request)).json()
  })
  expect(result).toEqual({ method: 'POST', body: '同源请求内容', header: 'preserved' })
})

test('桥接：SSE 流、远程图片、取消与 HTTP 错误', async ({ page }) => {
  await installNative(page)
  await page.goto('/web/index.html')
  const result = await page.evaluate(async () => {
    const response = await fetch('http://127.0.0.1:9328/url-ok/v1/images/generations', { method: 'POST', body: JSON.stringify({ prompt: 'test', n: 1, stream: true }), headers: { 'Content-Type': 'application/json' } })
    const reader = response.body.getReader()
    const first = await reader.read()
    await reader.cancel()
    const image = await fetch('http://127.0.0.1:9328/images/mock.png')
    const imageBytes = new Uint8Array(await image.arrayBuffer())
    const failed = await fetch('http://127.0.0.1:9328/http-error/v1/images/generations', { method: 'POST', body: '{}' })
    await failed.text()
    const controller = new AbortController()
    const request = fetch('http://127.0.0.1:9328/slow/v1/images/generations', { method: 'POST', body: '{}', signal: controller.signal }).then(() => 'unexpected', (error) => error.name)
    controller.abort()
    return { first: new TextDecoder().decode(first.value), png: [...imageBytes.slice(0, 8)], status: failed.status, aborted: await request }
  })
  expect(result.first).toContain('data:')
  expect(result.png).toEqual([137, 80, 78, 71, 13, 10, 26, 10])
  expect(result.status).toBe(500)
  expect(result.aborted).toBe('AbortError')
})
