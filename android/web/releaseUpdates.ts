import { parseReleasePage as parseUpstreamPage } from '../../src/lib/releaseUpdates'
export * from '../../src/lib/releaseUpdates'

export const RELEASE_REPO = 'OddlyLabs/OddlyImage'
export const RELEASES_PAGE_URL = `https://github.com/${RELEASE_REPO}/releases`

export function getReleasesApiUrl(page: number) {
  return `https://api.github.com/repos/${RELEASE_REPO}/releases?per_page=10&page=${page}`
}

export function parseReleasePage(data: unknown) {
  if (!Array.isArray(data)) return parseUpstreamPage(data)
  const result = parseUpstreamPage(data.filter((item) => typeof item?.tag_name === 'string' && item.tag_name.startsWith('android-v')).map((item) => ({
    ...item,
    tag_name: item.tag_name.slice('android-'.length),
  })))
  // 分页依据 GitHub 原始页长，桌面版 Release 被过滤时仍能继续加载。
  return { ...result, rawCount: data.length }
}
