# Oddly Image Android

基于 GPT Image Playground 的独立 Android 客户端，支持图像生成、参考图编辑、Agent、历史记录、备份和云同步。页面和字体随安装包提供，API 请求无需额外配置跨域代理。

## 安装与使用

需要 Android 8.0 或更新系统，以及 105 或更新版本的 Android System WebView。应用提示网页组件版本过旧时，请先更新系统 WebView。

1. 在本仓库的 **Actions → Android APK** 中选择 **Run workflow**，保留实际 Android WebView 验证选项。已配置签名 Secrets 时，勾选「构建签名安装包」后运行。
2. 等待工作流成功，在该次运行的 **Artifacts** 中下载 **OddlyImage-signed**，解压得到 `app-release.apk`。未配置签名时保持签名选项关闭，下载 **OddlyImage-debug** 中的 `app-debug.apk`。
3. 将 APK 传到手机并打开，按系统提示允许当前文件管理器或浏览器安装应用。
4. 打开应用，在「设置 → API 配置」中选择服务商，填写 API URL、API Key 和模型，再输入提示词生成图片。

已有 `gpt-image-playground://import?...` 配置链接时，可直接用 Oddly Image 打开，确认后导入配置。导入后可在「设置 → API 配置」中补充 API Key。

生成的图片和配置保存在应用本地。卸载或清除应用数据前，请在「设置 → 数据管理」中导出备份；重新安装后可在同一入口导入。

## 本地构建

需要 Node.js 24、npm、JDK 17，以及包含 Command-line Tools 的 Android SDK。设置 `ANDROID_HOME` 指向 SDK 目录，或在 `android/local.properties` 中设置 `sdk.dir`。

安装所需 SDK 组件并接受许可：

```bash
sdkmanager 'platform-tools' 'platforms;android-36' 'build-tools;35.0.0'
sdkmanager --licenses
```

在仓库根目录执行：

```bash
npm ci
node android/scripts/build-web.mjs
cd android
./gradlew :app:assembleDebug --console=plain
```

Windows 使用 `gradlew.bat`。安装包输出到 `android/app/build/outputs/apk/debug/app-debug.apk`，可通过文件管理器安装，也可在启用 USB 调试并连接设备后执行 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。

## 正式签名与发布

正式包使用固定的签名密钥。可用 JDK 的 `keytool` 生成密钥库，按提示设置密码并妥善保存：

```bash
keytool -genkeypair -keystore /secure/oddly-release.jks -alias oddly-image -keyalg RSA -keysize 3072 -validity 10000
```

本地构建前，在当前终端设置以下环境变量：

| 环境变量 | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_FILE` | 密钥库的绝对路径 |
| `ANDROID_KEYSTORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 签名密钥别名，例如 `oddly-image` |
| `ANDROID_KEY_PASSWORD` | 签名密钥密码 |

先按前文生成网页资源，再在 `android/` 目录执行 `./gradlew :app:assembleRelease --console=plain`。签名安装包输出到 `android/app/build/outputs/apk/release/app-release.apk`；未配置签名时生成的 unsigned APK 不能直接安装。

通过 GitHub Actions 发布时，在本仓库的 **Settings → Secrets and variables → Actions** 中设置以下 Secrets：

| Secret | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 密钥库文件的 Base64 编码 |
| `ANDROID_KEYSTORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 签名密钥别名 |
| `ANDROID_KEY_PASSWORD` | 签名密钥密码 |

配置完成后，可手动运行 **Android APK** 工作流并勾选「构建签名安装包」，在 **OddlyImage-signed** 中下载通过签名校验的 APK。手动运行只生成安装包，不创建 Release。

密钥库和密码不得提交到仓库。发布前递增 `android/version.properties` 中的 `versionCode`，按需调整 `revision`，并更新 `android/RELEASE.md`。推送与版本匹配的 `android-v<上游版本>.<revision>` 标签，例如 `android-v0.9.10.1`，会在构建和设备验证通过后发布签名 APK、`SHA256SUMS` 和 `android-build.json`。

同一签名且 `versionCode` 不降低的安装包可以覆盖安装并保留数据。不同 GitHub Actions 运行生成的 debug 包可能使用不同签名，debug 包与正式包也使用不同签名；遇到签名不兼容时，先导出备份，再卸载旧包、安装新包并导入备份。
