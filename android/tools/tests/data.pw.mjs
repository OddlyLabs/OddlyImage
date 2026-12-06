import { test, expect } from '@playwright/test'
import { unzipSync } from 'fflate'
import { installNative } from './native.mjs'

test('数据备份：导出 ZIP、取消保存并在全新页面恢复配置和生成历史', async ({ page, browser }) => {
  const native = await installNative(page)
  const errors = []
  page.on('pageerror', (error) => errors.push(error.message))
  const params = new URLSearchParams({ provider: 'openai', apiUrl: 'http://127.0.0.1:9328/api-no-cors', apiKey: 'backup-key', apiMode: 'images', model: 'gpt-image-1', profileName: '备份验证' })
  await page.goto(`/web/index.html?${params}`)
  await page.getByRole('button', { name: '导入', exact: true }).click()
  await page.locator('[contenteditable="true"]').first().fill('画一只用于备份验证的蓝色小猫')
  await page.getByRole('button', { name: '生成图像', exact: true }).click()
  await expect(page.locator('.gallery-card')).toHaveCount(1)
  await expect.poll(() => native.busy).toBe(0)
  await expect.poll(() => page.locator('.gallery-card img').evaluateAll((images) => images.filter((image) => image.naturalWidth > 0).length)).toBeGreaterThan(0)

  await page.getByRole('button', { name: '设置', exact: true }).click()
  await page.getByRole('button', { name: '数据管理', exact: true }).click()
  await page.getByRole('button', { name: '导出所选数据', exact: true }).click()
  await expect.poll(() => native.completedSaves.length).toBe(1)
  await expect(page.getByText('数据已导出', { exact: true })).toBeVisible()
  const backup = native.completedSaves[0]
  expect(backup.name).toMatch(/^gpt-image-playground-backup_.+\.zip$/)
  const files = unzipSync(backup.bytes)
  const manifest = JSON.parse(new TextDecoder().decode(files['manifest.json']))
  expect(manifest.version).toBe(3)
  expect(manifest.settings.profiles).toEqual(expect.arrayContaining([
    expect.objectContaining({ name: '备份验证', baseUrl: 'http://127.0.0.1:9328/api-no-cors/v1', apiKey: 'backup-key' }),
  ]))
  expect(manifest.tasks).toHaveLength(1)
  expect(manifest.tasks[0]).toMatchObject({ prompt: '画一只用于备份验证的蓝色小猫', status: 'done' })
  expect(manifest.tasks[0].outputImages).toHaveLength(1)
  const image = manifest.imageFiles[manifest.tasks[0].outputImages[0]]
  expect(image.path).toMatch(/^images\/.+\.png$/)
  expect([...files[image.path].subarray(0, 8)]).toEqual([137, 80, 78, 71, 13, 10, 26, 10])

  await expect(page.getByText('数据已导出', { exact: true })).toBeHidden()
  await page.evaluate(() => {
    const native = window.OddlyNative
    const postMessage = native.postMessage
    native.postMessage = (raw) => {
      const message = JSON.parse(raw)
      if (message.method !== 'saveOpen') return postMessage(raw)
      window.__oddlyCanceledSave = true
      native.onmessage({ data: JSON.stringify({ id: message.id, value: null }) })
    }
  })
  await page.getByRole('button', { name: '导出所选数据', exact: true }).click()
  await page.waitForFunction(() => window.__oddlyCanceledSave === true)
  await expect(page.getByRole('button', { name: '导出所选数据', exact: true })).toBeEnabled()
  await expect(page.getByText('数据已导出', { exact: true })).toBeHidden()
  expect(native.completedSaves).toHaveLength(1)
  expect(errors).toEqual([])

  const context = await browser.newContext({ viewport: { width: 393, height: 851 }, isMobile: true, hasTouch: true })
  try {
    const receiving = await context.newPage()
    await installNative(receiving)
    receiving.on('pageerror', (error) => errors.push(error.message))
    await receiving.goto(new URL('/web/index.html', page.url()).href)
    await expect(receiving.locator('.gallery-card')).toHaveCount(0)
    await receiving.getByRole('button', { name: '设置', exact: true }).click()
    await receiving.getByRole('button', { name: '数据管理', exact: true }).click()
    await receiving.locator('input[type="file"][accept=".zip"]').setInputFiles({ name: backup.name, mimeType: 'application/zip', buffer: backup.bytes })
    await expect(receiving.getByText('已导入 1 个任务', { exact: true })).toBeVisible()
    await receiving.getByRole('button', { name: 'API 配置', exact: true }).click()
    await expect(receiving.getByRole('button', { name: '复制导入配置「备份验证」的 URL', exact: true })).toBeVisible()
    await expect(receiving.getByRole('textbox', { name: 'API URL', exact: true })).toHaveValue('http://127.0.0.1:9328/api-no-cors/v1')
    await expect(receiving.locator('input[type="password"]').first()).toHaveValue('backup-key')
    await receiving.getByRole('button', { name: '关闭', exact: true }).click()
    await expect(receiving.locator('.gallery-card')).toHaveCount(1)
    await expect(receiving.locator('.gallery-card').first()).toContainText('画一只用于备份验证的蓝色小猫')
    await expect.poll(() => receiving.locator('.gallery-card img').evaluateAll((images) => images.filter((image) => image.naturalWidth > 0).length)).toBeGreaterThan(0)
    await receiving.reload()
    await expect(receiving.locator('.gallery-card')).toHaveCount(1)
    await expect.poll(() => receiving.locator('.gallery-card img').evaluateAll((images) => images.filter((image) => image.naturalWidth > 0).length)).toBeGreaterThan(0)
    expect(errors).toEqual([])
  } finally { await context.close() }
})
