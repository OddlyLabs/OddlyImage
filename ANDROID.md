# Oddly Image 安卓版

基于 [CookSleep/gpt_image_playground](https://github.com/CookSleep/gpt_image_playground) 的 Android Fork，保留原作者署名及 MIT 许可。

- 下载：[Android Releases](https://github.com/OddlyLabs/OddlyImage/releases)。安装 `OddlyImage-版本.apk`。
- 系统：Android 8.0 及以上，需要更新过的 Android System WebView（Chromium 105 及以上）。
- 首次使用：进入「设置 → API 配置」，填写自己的 API 地址、Key 和模型，然后输入提示词生成图片。
- 图片及备份保存时由系统选择位置；支持文件选择器导入及调用系统相机拍摄参考图。
- 历史、图片及设置保存在应用私有数据中；覆盖安装保留数据。卸载、清除应用数据会删除它们，换机前请在「设置 → 数据管理」导出备份。
- 运行任务时提供前台服务保活。允许通知可显示生成及完成通知；系统强行停止或长时间限制后台后，普通同步请求可能中断，异步任务恢复沿用上游行为。
- 支持 HTTP/HTTPS 自定义 API，推荐 HTTPS。无需为移动端额外部署 CORS 代理。
- 更新检查指向本 Fork 的 Android Release；下载新版 APK 覆盖安装即可，无需先卸载。

## 本地构建

需要 Node.js 24、JDK 17、Android SDK Platform 36、Build Tools 35.0.0。将 `ANDROID_HOME` 指向 SDK，或在 `android/local.properties` 中设置 `sdk.dir`。

```bash
npm ci
node android/scripts/build-web.mjs
cd android
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。APK 位于 `android/app/build/outputs/apk/debug/app-debug.apk`。调试包与正式包使用相同包名、不同签名，请勿混装；日常使用选择 Release 中的固定签名安装包。

页面、脚本和内置字体均随 APK 提供，打开应用不依赖在线托管页面。生成图片和云同步仍需要网络及用户自己的服务配置。安卓构建使用 `android/` 下的环境配置，与根目录 Web 部署配置隔离，默认不内置任何 API Key。

## 同步上游

上游 React、状态管理、供应商和数据格式直接沿用，`src/`、`package.json`、`package-lock.json`、`src-tauri/` 保持上游原样。安卓代码集中在 `android/`，通过独立 Vite 配置装配文件、更新和导入链接适配，不生成需要手动维护的上游代码副本。

```bash
# 干净工作区中检查最新提交
node android/scripts/sync-upstream.mjs --check
# 在独立 sync/upstream-* 分支合并并记录来源
node android/scripts/sync-upstream.mjs --apply
```

`.github/workflows/android-sync.yml` 每日检查上游，合并及安卓构建通过后建立同步 PR。第一次使用需在仓库「Settings → Actions → General」允许 GitHub Actions 创建 PR。工作流本身不自动合并或发布。

上游普通功能更新通常可直接合并。若上游更改平台 API、入口、存储或替换 `saveFile`、`releaseUpdates`、`useImportLinks`，需按构建结果更新 `android/vite.config.ts` 与 `android/web/`。验证流程会对实际生成、上传、流式响应和持久化执行检查；无法预先保证任意未来重构都无需适配。

同步完成后运行以下检查，或手动触发 [Android APK](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml) 工作流并保持模拟器检查开启：

```bash
npm run build
npm test
node android/scripts/build-web.mjs
npm ci --prefix android/tools
npx --prefix android/tools playwright install chromium
npm test --prefix android/tools
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
# 已启动模拟器或通过 adb 连接设备时
./gradlew :app:connectedDebugAndroidTest
```

浏览器检查运行真实打包前端；模拟原生桥后验证生成、参考图编辑、重启恢复、二进制保存、SSE、取消及 HTTP 错误。Robolectric 检查真实 OkHttp 传输和资源释放。设备检查安装 APK 后，在实际 Android WebView 中验证生成、流式响应、系统文档保存和历史恢复，再通过 `adb install -r` 覆盖安装验证数据保留。上游同步检查在临时 Git 仓库中模拟功能更新和版本升级。检查使用本地模拟 API，不消耗真实 API 额度。

## 签名与发布

安卓版本独立于上游，显示为 `上游版本.revision`，例如 `0.9.10.1`。更新前必须递增 `android/version.properties` 的 `versionCode`；仅修改安卓适配时同时递增 `revision`。更新 `android/RELEASE.md` 后推送 `android-v版本` tag。

正式版必须持续使用同一个 keystore。GitHub Secrets：

| 名称 | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 发布 keystore 的 Base64 内容 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | 发布密钥 alias |
| `ANDROID_KEY_PASSWORD` | 密钥密码 |

本地正式构建使用 `ANDROID_KEYSTORE_FILE`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`，执行 `./gradlew :app:assembleRelease`。私钥不要放在仓库中；备份 keystore 和密码，否则无法为已安装的正式版发布覆盖升级。

Android tag 独立于上游 `v*` tag，安卓工作流不会误触发上游桌面发行。发布包附带 SHA-256 校验值。每次升级沿用包名 `com.oddlylabs.image`、应用资源域名和 IndexedDB，保留用户数据及上游迁移逻辑。
