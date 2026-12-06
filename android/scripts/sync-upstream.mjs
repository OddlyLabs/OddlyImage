import { execFileSync } from 'node:child_process'
import { readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

process.chdir(fileURLToPath(new URL('../..', import.meta.url)))
const mode = process.argv[2] ?? '--check'
if (!['--check', '--apply'].includes(mode)) throw new Error('用法：node android/scripts/sync-upstream.mjs [--check|--apply]')
const git = (...args) => execFileSync('git', args, { encoding: 'utf8' }).trim()
if (git('status', '--porcelain')) throw new Error('请先提交或暂存到 stash，工作区干净后再同步上游')
const upstream = JSON.parse(readFileSync('android/upstream.json', 'utf8'))
const remotes = git('remote').split('\n')
if (!remotes.includes('upstream')) git('remote', 'add', 'upstream', upstream.repository)
if (git('remote', 'get-url', 'upstream') !== upstream.repository) throw new Error('upstream 地址与 android/upstream.json 不一致')
git('fetch', '--no-tags', 'upstream', upstream.branch)
const target = git('rev-parse', `upstream/${upstream.branch}`)
let included = false
try { git('merge-base', '--is-ancestor', target, 'HEAD'); included = true } catch {}
if (included) { console.log(`已包含上游最新提交 ${target}`); process.exit(0) }
console.log(git('log', '--oneline', `HEAD..${target}`))
if (mode === '--check') {
  console.log('执行 --apply 将在独立同步分支上合并以上提交')
  process.exit(0)
}
const branch = `sync/upstream-${target.slice(0, 12)}`
try {
  git('ls-remote', '--exit-code', '--heads', 'origin', branch)
  console.log(`远端已有 ${branch}，请继续审查对应同步分支`)
  process.exit(0)
} catch {}
git('switch', '-c', branch)
try {
  git('merge', '--no-ff', '--no-edit', target)
} catch {
  throw new Error(`合并停留在 ${branch}；解决冲突后运行 git merge --continue，或用 git merge --abort 撤销`)
}
upstream.commit = target
writeFileSync('android/upstream.json', JSON.stringify(upstream, null, 2) + '\n')
git('add', 'android/upstream.json')
git('commit', '-m', `chore(android): track upstream ${target.slice(0, 12)}`)
console.log(`已生成 ${branch}。运行安卓构建、浏览器检查与原生检查后即可合并。`)
