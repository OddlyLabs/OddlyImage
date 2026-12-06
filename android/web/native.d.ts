interface Window {
  OddlyAndroid?: {
    call<T = unknown>(method: string, args?: Record<string, unknown>): Promise<T>
    saveFile(data: Blob | Uint8Array, name: string, opts?: import('../../src/lib/saveFile').SaveOptions): Promise<string | null>
    handleBack(): boolean
  }
}
