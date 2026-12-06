import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { chmodSync, cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'

for (const failure of ['', 'gradle', 'install', 'upgrade']) {
  test(`设备验证${failure ? `在 ${failure} 失败后返回非零并收集诊断` : '不依赖 ripgrep，保留安装包和数据后执行覆盖安装'}`, () => {
    const root = mkdtempSync(join(tmpdir(), 'oddly-device-'))
    const android = join(root, 'android')
    const bin = join(root, 'bin')
    try {
      mkdirSync(join(android, 'scripts'), { recursive: true })
      mkdirSync(bin)
      cpSync(new URL('../scripts/check-device.sh', import.meta.url), join(android, 'scripts/check-device.sh'))
      writeFileSync(join(android, 'gradlew'), `#!/usr/bin/env bash
printf 'gradle %s\\n' "$*" >> "$ODDLY_DEVICE_LOG"
if [[ "$ODDLY_DEVICE_FAILURE" == gradle ]]; then exit 7; fi
if [[ " $* " == *' -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true '* ]]; then
  touch app-installed test-installed generated-history
else
  rm -f app-installed test-installed generated-history
fi
`)
      writeFileSync(join(bin, 'adb'), `#!/usr/bin/env bash
printf 'adb %s\\n' "$*" >> "$ODDLY_DEVICE_LOG"
case "$1 $2" in
  'install -r')
    if [[ "$ODDLY_DEVICE_FAILURE" == install ]]; then exit 8; fi
    [[ -f app-installed && -f test-installed && -f generated-history ]] || exit 9
    ;;
  'shell am')
    [[ -f test-installed && -f generated-history ]] || exit 10
    if [[ "$ODDLY_DEVICE_FAILURE" == upgrade ]]; then printf 'FAILURES!!!\\n'; else printf 'OK (1 test)\\n'; fi
    ;;
  'logcat -d') printf '设备日志\\n' ;;
  'exec-out screencap') printf '设备截图\\n' ;;
esac
`)
      writeFileSync(join(bin, 'rg'), `#!/usr/bin/env bash
printf 'rg %s\\n' "$*" >> "$ODDLY_DEVICE_LOG"
exit 127
`)
      chmodSync(join(android, 'gradlew'), 0o755)
      chmodSync(join(bin, 'adb'), 0o755)
      chmodSync(join(bin, 'rg'), 0o755)
      const log = join(root, 'commands.log')
      const result = spawnSync('bash', [join(android, 'scripts/check-device.sh')], {
        cwd: root,
        encoding: 'utf8',
        env: { ...process.env, PATH: `${bin}:${process.env.PATH}`, ODDLY_DEVICE_LOG: log, ODDLY_DEVICE_FAILURE: failure },
      })
      assert.ifError(result.error)
      if (failure) assert.notEqual(result.status, 0, result.stdout + result.stderr)
      else assert.equal(result.status, 0, result.stdout + result.stderr)
      const commands = readFileSync(log, 'utf8')
      assert.doesNotMatch(commands, /^rg /m)
      assert.match(commands, /gradle :app:connectedDebugAndroidTest -Pandroid\.injected\.androidTest\.leaveApksInstalledAfterRun=true --console=plain/)
      assert.equal(commands.includes('adb install -r'), failure !== 'gradle')
      assert.equal(commands.includes('adb shell am instrument'), !['gradle', 'install'].includes(failure))
      assert.equal(readFileSync(join(android, 'app/build/reports/device/logcat.txt'), 'utf8'), '设备日志\n')
      assert.equal(readFileSync(join(android, 'app/build/reports/device/screen.png'), 'utf8'), '设备截图\n')
      for (const name of ['android-gallery.png', 'save-dialog.xml', 'save-dialog.png']) {
        assert.ok(commands.includes(`adb pull /sdcard/Android/data/com.oddlylabs.image/files/${name}`))
      }
    } finally { rmSync(root, { recursive: true, force: true }) }
  })
}
