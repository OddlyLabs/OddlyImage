import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'

test('上游增加功能及升级版本后，独立分支合并并保留安卓适配', () => {
  const root = mkdtempSync(join(tmpdir(), 'oddly-sync-'))
  const upstream = join(root, 'upstream')
  const fork = join(root, 'fork')
  const git = (cwd, ...args) => execFileSync('git', args, { cwd, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim()
  const run = (mode) => execFileSync(process.execPath, ['android/scripts/sync-upstream.mjs', mode], { cwd: fork, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] })
  try {
    mkdirSync(upstream)
    git(upstream, 'init', '-b', 'main')
    git(upstream, 'config', 'user.name', 'Sync Check')
    git(upstream, 'config', 'user.email', 'sync-check@example.invalid')
    mkdirSync(join(upstream, 'src'))
    writeFileSync(join(upstream, 'src/app.ts'), 'export const app = 1\n')
    writeFileSync(join(upstream, 'package.json'), '{"version":"1.0.0"}\n')
    git(upstream, 'add', '.')
    git(upstream, 'commit', '-m', 'Initial upstream')
    git(root, 'clone', upstream, fork)
    git(fork, 'config', 'user.name', 'Sync Check')
    git(fork, 'config', 'user.email', 'sync-check@example.invalid')
    mkdirSync(join(fork, 'android/scripts'), { recursive: true })
    cpSync(new URL('../scripts/sync-upstream.mjs', import.meta.url), join(fork, 'android/scripts/sync-upstream.mjs'))
    writeFileSync(join(fork, 'android/upstream.json'), JSON.stringify({ repository: upstream, branch: 'main', commit: git(upstream, 'rev-parse', 'HEAD') }) + '\n')
    writeFileSync(join(fork, 'android/native.txt'), '安卓平台实现\n')
    git(fork, 'add', '.')
    git(fork, 'commit', '-m', 'Android adaptation')
    writeFileSync(join(upstream, 'src/feature.ts'), 'export const newFeature = true\n')
    writeFileSync(join(upstream, 'package.json'), '{"version":"1.1.0"}\n')
    git(upstream, 'add', '.')
    git(upstream, 'commit', '-m', 'New upstream feature')
    const target = git(upstream, 'rev-parse', 'HEAD')
    assert.match(run('--check'), /New upstream feature/)
    assert.equal(git(fork, 'branch', '--show-current'), 'main')
    run('--apply')
    assert.equal(git(fork, 'branch', '--show-current'), `sync/upstream-${target.slice(0, 12)}`)
    assert.equal(readFileSync(join(fork, 'src/feature.ts'), 'utf8'), 'export const newFeature = true\n')
    assert.equal(JSON.parse(readFileSync(join(fork, 'package.json'), 'utf8')).version, '1.1.0')
    assert.equal(readFileSync(join(fork, 'android/native.txt'), 'utf8'), '安卓平台实现\n')
    assert.equal(JSON.parse(readFileSync(join(fork, 'android/upstream.json'), 'utf8')).commit, target)
    git(fork, 'merge-base', '--is-ancestor', target, 'HEAD')
    assert.match(run('--check'), /已包含上游最新提交/)
    writeFileSync(join(fork, 'src/app.ts'), '工作区未提交修改\n')
    assert.throws(() => run('--apply'), /工作区干净/)
    assert.equal(readFileSync(join(fork, 'src/app.ts'), 'utf8'), '工作区未提交修改\n')
  } finally { rmSync(root, { recursive: true, force: true }) }
})
