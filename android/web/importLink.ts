import { getProfileImportBaseUrl as getWebProfileImportBaseUrl } from '../../src/lib/importLink'
export * from '../../src/lib/importLink'

export function getProfileImportBaseUrl(client: boolean, href: string, webAppUrl?: string) {
  return getWebProfileImportBaseUrl(client || (typeof window !== 'undefined' && Boolean(window.OddlyAndroid)), href, webAppUrl)
}
