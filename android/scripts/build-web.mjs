import { execFileSync } from 'node:child_process'
import { copyFileSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { build } from 'vite'

process.chdir(fileURLToPath(new URL('../..', import.meta.url)))
// 安卓构建不读取开发者为 Web 部署准备的预置密钥或外部配置。
process.env.VITE_DEFAULT_API_URL = ''
execFileSync(process.execPath, ['node_modules/typescript/bin/tsc', '-b', 'android/tsconfig.json'], { stdio: 'inherit' })
await build({ configFile: resolve('android/vite.config.ts') })
const output = 'android/app/src/main/assets/web'
copyFileSync('android/web/bridge.js', `${output}/android-bridge.js`)
rmSync(`${output}/sw.js`, { force: true })
const pkg = JSON.parse(readFileSync('package.json', 'utf8'))
const properties = readFileSync('android/version.properties', 'utf8')
let commit = 'unknown'
try { commit = execFileSync('git', ['rev-parse', 'HEAD'], { encoding: 'utf8' }).trim() } catch {}
writeFileSync(`${output}/android-build.json`, JSON.stringify({
  version: `${pkg.version}.${properties.match(/^revision=(\d+)$/m)[1]}`,
  versionCode: Number(properties.match(/^versionCode=(\d+)$/m)[1]),
  upstream: JSON.parse(readFileSync('android/upstream.json', 'utf8')),
  commit,
}, null, 2) + '\n')
console.log(`Android web bundle: ${output}`)
