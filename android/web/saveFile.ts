import { saveFile as saveWebFile, type SaveOptions } from '../../src/lib/saveFile'
export * from '../../src/lib/saveFile'

export async function saveFile(data: Blob | Uint8Array, name: string, opts?: SaveOptions): Promise<string | null> {
  if (!window.OddlyAndroid) return saveWebFile(data, name, opts)
  return window.OddlyAndroid.saveFile(data, name, opts)
}
