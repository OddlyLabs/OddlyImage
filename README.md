<div align="center">

<img src="docs/images/oddly-image.svg" alt="Oddly Image" width="96" height="96">

# Oddly Image

**把多模型图像创作，装进口袋。**

面向 Android 的开源 AI 图像创作客户端。生成、编辑、对话与收藏，在一个工作台完成。

An open-source Android workspace for AI image generation and editing.

[![Android APK](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml/badge.svg)](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml) [![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#安装) [![MIT License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[下载安装](#安装) · [快速上手](#快速上手) · [功能预览](#功能预览) · [开发指南](#本地开发) · [English](README.en.md)

</div>

---

Oddly Image 基于 [GPT Image Playground](https://github.com/CookSleep/gpt_image_playground)，将多模型图像工作台带到 Android：保留上游的生成、精修、Agent 和作品管理，为手机加入原生网络、系统文件交互、拍照参考图与后台任务通知。

**使用自己的 API，保管自己的作品。** 支持 GPT Image、Gemini、Grok、Seedream，以及 OpenAI 兼容接口、fal.ai 和自定义供应商。模型能力与可用性取决于你配置的服务商。

## 功能预览

<p align="center">
  <img src="docs/images/example_mb_1.jpg" alt="移动端画廊、提示词输入与图像生成参数" width="300">
  &nbsp;
  <img src="docs/images/example_mb_2.jpg" alt="移动端侧滑选择与作品管理" width="300">
</p>

<p align="center"><sub>上游共享前端的移动端界面，Android 版沿用同一创作工作台。</sub></p>

<details>
<summary>查看 Android WebView 中的应用截图</summary>

<p align="center">
  <img src="docs/images/android-gallery.png" alt="Oddly Image 在 Android 模拟器中的生成记录、参考图和参数面板" width="300">
</p>

截图来自 [Android 设备验证](https://github.com/OddlyLabs/OddlyImage/actions/runs/47650307785)，使用本地模拟 API 和示例色块验证生成与图片恢复。

</details>

## 你可以做什么

| 场景 | 能力 |
| --- | --- |
| 从想法到图片 | 文本生图、多模型切换、多套 API 配置、自定义尺寸与输出参数 |
| 继续打磨作品 | 多张参考图、拍照输入、局部遮罩、画板与评论标注、结果复用 |
| 连续对话创作 | Agent 多轮生成与修改、引用历史结果、切换对话分支 |
| 批量完成任务 | 多条提示词、排队与并发、流式预览、进度查看、失败重试 |
| 整理创作记录 | 本地画廊、搜索筛选、多收藏夹、批量选择与下载 |
| 备份与换机 | ZIP 导出与恢复、可选 S3 兼容存储或 WebDAV 增量同步 |
| 分享配置 | 导入配置链接，在确认后添加服务商与模型配置 |

### 为 Android 做的适配

- **原生 HTTP 与流式响应**：由设备直接请求 API，支持分块上传、SSE 和取消请求，无需为客户端额外部署浏览器跨域代理。
- **系统文件交互**：通过系统选择器导入参考图、保存图片和导入导出备份，也可调用相机拍摄参考图。
- **手机操作习惯**：支持系统返回键、移动端侧滑多选、深浅主题及外部链接打开。
- **后台任务通知**：任务运行时提供前台服务和通知，完成后可发送通知；实际后台运行仍受系统电量与进程管理影响。
- **页面和字体随包提供**：打开工作台无需加载在线托管页面，图像生成与云同步使用你配置的网络服务。

## 安装

### 系统要求

| 项目 | 要求 |
| --- | --- |
| Android | 8.0 或更新版本（API 26+） |
| Android System WebView | Chromium 105 或更新版本 |
| 图像服务 | 可用的 API 地址、API Key 与模型 |

Oddly Image 是 API 客户端，不附带模型服务或生成额度。

### 获取 APK

正式安装包见 [Releases](https://github.com/OddlyLabs/OddlyImage/releases)。尚无发布版本时，可从 GitHub Actions 获取构建产物：

1. 打开 [Android APK](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml)，选择一次成功的运行。
2. 登录 GitHub，在运行页面的 **Artifacts** 中下载安装包：优先选择 **OddlyImage-signed** 中的 `app-release.apk`；调试构建位于 **OddlyImage-debug**，文件名为 `app-debug.apk`。
3. 解压后将 APK 传到手机，按系统提示允许安装并打开。

`OddlyImage-signed` 仅在该次运行执行了签名构建时提供。维护者可在 Actions 中手动触发工作流，或按 [Android 构建与签名指南](ANDROID.md) 自行构建。

### 更新与数据保留

同一签名、`versionCode` 不降低的 APK 可直接覆盖安装。debug 包与正式包签名不同，不同构建的 debug 签名也可能不同。

遇到签名不兼容时，先到「设置 → 数据管理」导出备份，再卸载旧包、安装新包并导入。**卸载或清除应用数据会删除本地作品与配置。**

## 快速上手

1. **连接服务**：打开「设置 → API 配置」，选择服务商，填写 API URL、API Key 和模型并保存。
2. **生成第一张图片**：输入提示词，按需调整尺寸、质量与数量，点击「生成图像」。
3. **继续编辑**：添加参考图、拍照或选用历史结果；需要连续对话时切换到 Agent。
4. **保存作品**：在图片详情中下载，或在「设置 → 数据管理」导出完整备份。

已有 `gpt-image-playground://` 配置链接时，可以用 Oddly Image 打开并确认导入。分享链接时，按需选择是否包含 API Key。

### 接入更多 API

内置配置覆盖 OpenAI 兼容、Google、xAI、字节跳动及 fal.ai 等接口。非标准 API 可通过自定义供应商描述请求参数、任务查询与结果读取方式。

- [自定义供应商配置与示例](docs/custom-provider-llm-prompt.md)
- [预置配置、URL 传参与完整使用指南](docs/advanced-guide.md)
- [S3 / WebDAV 云同步](docs/advanced-guide.md#cloud-sync)

## 数据与隐私

- **本地保存**：配置、生成记录和图片保存在应用本地，卸载前可导出备份。
- **直接访问服务**：提示词、参考图和生成请求发送到你配置的 API 服务；页面与内置字体随 APK 提供。
- **按需同步**：启用云同步后，所选数据上传到你指定的 S3 或 WebDAV；是否包含配置由你选择。
- **妥善保管密钥**：包含配置的备份，以及勾选了 API Key 的分享链接，可能携带服务凭据。

## 常见问题

<details>
<summary>可以离线生成图片吗？</summary>

不能。页面和字体随安装包提供，但模型推理由你配置的 API 服务完成，需要网络连接。

</details>

<details>
<summary>为什么提示更新 Android System WebView？</summary>

应用需要 Chromium 105 或更新版本的系统网页组件。更新 Android System WebView 后重新打开；应用也会在组件过旧时提供更新入口。

</details>

<details>
<summary>请求失败时需要配置 CORS 吗？</summary>

Android 客户端的 API 请求走原生网络，无需配置浏览器 CORS。请先核对 API 地址、密钥、模型和服务商返回的错误。自行运行网页版时，仍需满足浏览器的网络与跨域要求。

</details>

<details>
<summary>安装提示与已有应用冲突，怎么办？</summary>

通常是签名不一致。先在旧版中导出备份，再卸载并安装目标版本。后续更新尽量使用同一来源、同一签名的安装包。

</details>

<details>
<summary>可以使用网页版或 Windows 客户端吗？</summary>

本仓库保留上游的共享前端与桌面端源码。Android 是本 Fork 的主要维护方向；Web 部署与桌面构建见 [高级指南](docs/advanced-guide.md)，上游发行版见 [GPT Image Playground](https://github.com/CookSleep/gpt_image_playground)。

</details>

## 本地开发

### 环境

- Node.js 24 与 npm
- JDK 17
- Android SDK Command-line Tools、Platform 36、Build Tools 35.0.0、Platform Tools
- 设置 `ANDROID_HOME`，或在 `android/local.properties` 中填写 `sdk.dir`

安装 SDK 组件并接受许可：

```bash
sdkmanager 'platform-tools' 'platforms;android-36' 'build-tools;35.0.0'
sdkmanager --licenses
```

### 构建 Android 调试包

```bash
git clone https://github.com/OddlyLabs/OddlyImage.git
cd OddlyImage
npm ci
node android/scripts/build-web.mjs
cd android
./gradlew :app:assembleDebug --console=plain
```

输出：`android/app/build/outputs/apk/debug/app-debug.apk`。Windows 使用 `gradlew.bat`。

签名、正式包发布和上游同步详见 [Android 开发指南](ANDROID.md)。仅调试共享前端时，在仓库根目录运行 `npm run dev`；浏览器预览使用 Web 网络能力。

### 验证改动

在仓库根目录执行：

```bash
npm run build
npm test
node android/scripts/build-web.mjs
npm ci --prefix android/tools
npx --prefix android/tools playwright install chromium
npm test --prefix android/tools
```

原生单元测试、静态检查与 APK 构建：

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain
```

设备验证、覆盖安装验证及本地模拟 API 的使用见 [Android 开发指南](ANDROID.md) 和 [模拟 API 文档](docs/mock-image-api.md)。

### 代码结构

```text
android/
  app/           Android 容器、原生网络与系统交互
  web/           WebView 桥接与平台适配
  scripts/       网页资源构建、设备验证与上游同步
  tools/         浏览器集成测试与验证工具
src/             共享 React 界面、供应商配置与数据运行时
docs/           使用指南与界面截图
src-tauri/       上游桌面客户端
```

## 参与贡献

欢迎通过 [Pull Request](https://github.com/OddlyLabs/OddlyImage/pulls) 改进 Android 体验、API 兼容性、测试与文档。

1. Fork 仓库并创建分支，优先提交聚焦、可独立验证的改动。
2. 遵循 [AGENTS.md](AGENTS.md)，保持现有代码风格与数据兼容性。
3. 根据改动范围完成构建和测试，在 PR 中说明使用场景与验证结果。

Android 兼容性反馈请附设备型号、Android 与 WebView 版本、应用版本及复现步骤。日志和截图中的 API Key、配置链接与私有服务地址请先脱敏。共享上游代码的漏洞报告请参阅 [上游安全策略](SECURITY.md)。

## 许可证与致谢

基于 [MIT License](LICENSE) 开源，保留原作者与上游版权声明。

- [CookSleep / GPT Image Playground](https://github.com/CookSleep/gpt_image_playground)：图像创作工作台、供应商适配与数据能力的来源。
- [Android 第三方许可](android/THIRD_PARTY_NOTICES.txt) 与 [共享依赖许可](src/assets/third-party-notices.txt)：也可在「设置 → 关于 → 第三方许可」中查看。
- [字体与其他许可文件](third-party-licenses)：随应用提供的字体及相关许可原文。
