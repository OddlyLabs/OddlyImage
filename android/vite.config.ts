import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { defineConfig, mergeConfig } from 'vite'
import upstreamConfig from '../vite.config'

const pkg = JSON.parse(readFileSync('package.json', 'utf8'))
const revision = readFileSync('android/version.properties', 'utf8').match(/^revision=(\d+)$/m)![1]
const replacements = new Map([
  [resolve('src/lib/saveFile'), resolve('android/web/saveFile.ts')],
  [resolve('src/lib/importLink'), resolve('android/web/importLink.ts')],
  [resolve('src/lib/releaseUpdates'), resolve('android/web/releaseUpdates.ts')],
  [resolve('src/hooks/useImportLinks'), resolve('android/web/useImportLinks.ts')],
])

export default defineConfig(async (env) => mergeConfig(await upstreamConfig(env), {
  envDir: resolve('android'),
  define: {
    __APP_VERSION__: JSON.stringify(`${pkg.version}.${revision}`),
    'import.meta.env.VITE_BUILTIN_FONT_SOURCE': JSON.stringify('local'),
  },
  build: { outDir: 'android/app/src/main/assets/web', emptyOutDir: true },
  plugins: [{
    name: 'oddly-android',
    enforce: 'pre' as const,
    resolveId(source: string, importer: string | undefined) {
      if (!importer || [...replacements.values()].includes(importer.split('?')[0])) return null
      if (!source.startsWith('.')) return null
      const target = resolve(dirname(importer.split('?')[0]), source).replace(/\.ts$/, '')
      return replacements.get(target) ?? null
      return null
    },
    load(id: string) {
      if (id === `${resolve('src/assets/third-party-notices.txt')}?raw`) {
        return `export default ${JSON.stringify(readFileSync('src/assets/third-party-notices.txt', 'utf8') + '\n\n' + readFileSync('android/THIRD_PARTY_NOTICES.txt', 'utf8'))}`
      }
    },
    transform(code: string, id: string) {
      if (id === resolve('src/main.tsx')) return `${code}\nimport '/android/web/runtime.ts'\n`
    },
    transformIndexHtml: {
      order: 'post' as const,
      handler() {
        return [{ tag: 'script', attrs: { src: './android-bridge.js' }, injectTo: 'head-prepend' as const }]
      },
    },
  }],
}))
