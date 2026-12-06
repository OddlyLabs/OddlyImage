import { unzipSync } from 'fflate'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({ apiFetch: vi.fn(), saveFile: vi.fn() }))

vi.mock('./platform', () => ({ isTauri: false, apiFetch: mocks.apiFetch }))
vi.mock('./imageCache', () => ({ ensureImageCached: vi.fn() }))
vi.mock('./dataOperations', () => ({ trackDataTransfer: (fn: () => Promise<unknown>) => fn() }))
vi.mock('./saveFile', () => ({ saveFile: mocks.saveFile, pickSaveDir: vi.fn(), saveFileToDir: vi.fn() }))

import { downloadImageEntriesAsZip, notifyDownloadResult } from './downloadImages'

describe('downloadImageEntriesAsZip', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.apiFetch.mockImplementation(async () => new Response(new Blob(['image'], { type: 'image/png' })))
  })

  it('安卓保存对话框取消时不提示下载成功', async () => {
    mocks.saveFile.mockResolvedValue(null)

    const result = await downloadImageEntriesAsZip([{ imageId: 'data:image/png;base64,aW1hZ2U=' }], '图片')
    expect(result).toEqual({ successCount: 0, failCount: 0, canceled: true })
    const showToast = vi.fn()
    notifyDownloadResult(result, showToast)
    expect(showToast).not.toHaveBeenCalled()
  })

  it('保存完成后保留 ZIP 内容并提示成功', async () => {
    mocks.saveFile.mockResolvedValue('content://test/images.zip')

    const result = await downloadImageEntriesAsZip([{ imageId: 'data:image/png;base64,aW1hZ2U=', fileNameBase: '参考图' }], '图片')
    expect(result).toEqual({ successCount: 1, failCount: 0, location: undefined })
    const [blob, name] = mocks.saveFile.mock.calls[0] as [Blob, string]
    expect(name).toBe('图片.zip')
    expect(blob.type).toBe('application/zip')
    const files = unzipSync(new Uint8Array(await blob.arrayBuffer()))
    expect(Object.keys(files)).toEqual(['参考图.png'])
    expect(new TextDecoder().decode(files['参考图.png'])).toBe('image')
    const showToast = vi.fn()
    notifyDownloadResult(result, showToast)
    expect(showToast).toHaveBeenCalledWith('下载成功', 'success')
  })
})
