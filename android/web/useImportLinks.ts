import { useEffect } from 'react'
import { promptImportLink, useImportLinks as useWebImportLinks } from '../../src/hooks/useImportLinks'
export * from '../../src/hooks/useImportLinks'

export function useImportLinks(ready: boolean) {
  useWebImportLinks(ready)
  useEffect(() => {
    if (!ready || !window.OddlyAndroid) return
    const native = window.OddlyAndroid
    const receive = () => {
      void native.call<string | null>('consumeImportLink').then((link) => {
        if (link) promptImportLink(link, true)
      }).catch(console.warn)
    }
    window.addEventListener('oddly-import-link', receive)
    receive()
    return () => window.removeEventListener('oddly-import-link', receive)
  }, [ready])
}
