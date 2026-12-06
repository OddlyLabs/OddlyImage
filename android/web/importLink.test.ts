import { afterEach, describe, expect, it, vi } from 'vitest'
import { getProfileImportBaseUrl, parseImportLink } from './importLink'
import { createProfileImportUrl } from '../../src/lib/profileImportUrl'
import { createDefaultOpenAIProfile } from '../../src/providers/profileConfig'

afterEach(() => { vi.unstubAllGlobals() })

describe('安卓配置分享链接', () => {
  it('原生容器使用可重新导入的 deep link', () => {
    vi.stubGlobal('window', { OddlyAndroid: {} })
    const base = getProfileImportBaseUrl(false, 'https://appassets.androidplatform.net/web/index.html', '')
    expect(base).toBe('gpt-image-playground://')
    const link = createProfileImportUrl(base, { ...createDefaultOpenAIProfile(), apiKey: 'shared-key' }, undefined, {
      includeApiKey: true, useNewApiAddress: false, useNewApiKey: false, useNewApiModel: false,
    })
    expect(parseImportLink(link)?.get('apiKey')).toBe('shared-key')
  })

  it('原生容器保留已配置的网页分享地址', () => {
    vi.stubGlobal('window', { OddlyAndroid: {} })
    expect(getProfileImportBaseUrl(false, 'https://appassets.androidplatform.net/web/index.html', 'https://web.example.com')).toBe('https://web.example.com/')
  })

  it('无桥接时保留网页版和桌面客户端行为', () => {
    vi.stubGlobal('window', {})
    expect(getProfileImportBaseUrl(false, 'https://web.example.com/app/?x=1', '')).toBe('https://web.example.com/app/?x=1')
    expect(getProfileImportBaseUrl(true, 'http://tauri.localhost/', '')).toBe('gpt-image-playground://')
  })
})
