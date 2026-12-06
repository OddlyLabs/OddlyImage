<div align="center">

<img src="docs/images/oddly-image.svg" alt="Oddly Image" width="96" height="96">

# Oddly Image

**Your AI image workspace. In your pocket.**

An open-source Android client for image generation, editing, conversations, and collections.

[![Android APK](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml/badge.svg)](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml) [![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#installation) [![MIT License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[Install](#installation) · [Quick start](#quick-start) · [Preview](#preview) · [Development](#development) · [简体中文](README.md)

</div>

---

Built on [GPT Image Playground](https://github.com/CookSleep/gpt_image_playground), Oddly Image brings its image generation, editing, Agent conversations, and library to Android, with native networking, system file access, camera input, and background task notifications.

**Bring your own API. Keep your own library.** Use GPT Image, Gemini, Grok, Seedream, OpenAI-compatible endpoints, fal.ai, or custom providers. Available models and features depend on your API service.

## Preview

<p align="center">
  <img src="docs/images/example_mb_1.jpg" alt="Mobile gallery, prompt input, and image generation settings" width="300">
  &nbsp;
  <img src="docs/images/example_mb_2.jpg" alt="Swipe selection and image library management on mobile" width="300">
</p>

<p align="center"><sub>Mobile previews of the shared upstream frontend used by the Android app.</sub></p>

<details>
<summary>See the app running in Android WebView</summary>

<p align="center">
  <img src="docs/images/android-gallery.png" alt="Oddly Image running in an Android emulator with image history, a reference image, and generation settings" width="300">
</p>

Captured during [Android device validation](https://github.com/OddlyLabs/OddlyImage/actions/runs/47650307785). The test uses a local mock API and a sample color tile to verify generation and image restoration.

</details>

## Features

| Workflow | What you can do |
| --- | --- |
| Generate | Turn prompts into images, switch models and API profiles, and configure dimensions and output options |
| Refine | Add multiple references, take a photo, edit masks, annotate on a canvas, and reuse previous results |
| Create through conversation | Generate and edit with Agent, reference earlier images, and switch conversation branches |
| Work in batches | Submit multiple prompts, queue or run tasks concurrently, preview streams, and retry failures |
| Organize | Search local history, manage collections, select multiple images, and download results |
| Back up and sync | Export and restore ZIP backups, or optionally sync through S3-compatible storage or WebDAV |
| Share configurations | Open configuration links and review them before importing |

### Built for Android

- **Native HTTP and streaming.** Connect directly to your API with chunked uploads, SSE, and request cancellation. No additional browser CORS proxy is required for the Android client.
- **System file access.** Import reference images, save results, and export or restore backups through the system picker. Capture references with the camera.
- **Mobile controls.** Use the system back action, swipe selection, light and dark themes, and external links.
- **Background task notifications.** A foreground service and notifications support active tasks. Background execution remains subject to Android power and process management.
- **Bundled pages and fonts.** The workspace opens without fetching a hosted frontend. Generation and cloud sync connect to the services you configure.

## Installation

### Requirements

| Component | Requirement |
| --- | --- |
| Android | 8.0 or later, API 26+ |
| Android System WebView | Chromium 105 or later |
| Image service | An API URL, API key, and an available model |

Oddly Image is an API client. Model hosting and generation credits are not included.

### Get an APK

Published packages appear in [Releases](https://github.com/OddlyLabs/OddlyImage/releases). If no release is available, use a successful GitHub Actions build:

1. Open [Android APK](https://github.com/OddlyLabs/OddlyImage/actions/workflows/android-build.yml) and select a successful run.
2. Sign in to GitHub and download the package under **Artifacts**. Prefer `app-release.apk` in **OddlyImage-signed** when available. Debug packages contain `app-debug.apk` in **OddlyImage-debug**.
3. Extract the APK, transfer it to your device, and follow Android's installation prompts.

**OddlyImage-signed** is available only when the run includes a signing build. Maintainers can run the workflow manually or follow the [Android build and signing guide](ANDROID.md) to build locally.

### Updating and keeping your data

Install an APK over the existing app when its signing key matches and its `versionCode` is not lower. Debug and release builds use different keys; debug keys may also differ between build runs.

If Android reports a signature conflict, export a backup from **设置 → 数据管理** before uninstalling, then install and restore it. **Uninstalling the app or clearing its data deletes your local images and configurations.**

## Quick start

The app interface is currently in Chinese. The steps below include its menu and button labels.

1. **Connect your API.** Open **设置 → API 配置** (Settings → API configuration), choose a provider, and save your API URL, API key, and model.
2. **Generate an image.** Enter a prompt, adjust size, quality, and count as needed, and select **生成图像** (Generate image).
3. **Refine the result.** Add references, take a photo, or reuse an earlier image. Switch to Agent for a continuous conversation.
4. **Save your work.** Download an image from its detail view, or export a backup from **设置 → 数据管理** (Settings → Data management).

Open an existing `gpt-image-playground://` configuration link with Oddly Image to review and import it. When sharing a configuration, choose whether to include its API key.

### More providers and configuration

Built-in profiles cover OpenAI-compatible, Google, xAI, ByteDance, and fal.ai APIs. Custom provider definitions can describe nonstandard request parameters, task polling, and response mappings.

- [Custom provider configuration and examples](docs/custom-provider-llm-prompt.md)
- [Presets, URL parameters, and advanced usage](docs/advanced-guide.md)
- [S3 / WebDAV cloud sync](docs/advanced-guide.md#cloud-sync)

The detailed guides are currently in Chinese.

## Data and privacy

- **Local library.** Configurations, image history, and images are stored locally. Export a backup before uninstalling.
- **Direct API requests.** Prompts, references, and generation requests are sent to the API service you configure. Pages and bundled fonts ship inside the APK.
- **Optional sync.** When enabled, selected data is uploaded to your S3 or WebDAV service. You choose whether to include configurations.
- **Protect credentials.** Backups containing configurations and share links that include API keys may contain service credentials.

## FAQ

<details>
<summary>Can I generate images offline?</summary>

No. Pages and fonts are bundled, but model inference runs through your configured API service and requires a network connection.

</details>

<details>
<summary>Why does the app ask me to update Android System WebView?</summary>

The app requires a system web component based on Chromium 105 or later. Update Android System WebView and reopen the app. The app provides an update link when the installed component is too old.

</details>

<details>
<summary>Do I need to configure CORS?</summary>

The Android client uses native networking for API requests, so browser CORS configuration is unnecessary. Check the API URL, credentials, model, and provider error first. A separately hosted web version still follows browser network and CORS rules.

</details>

<details>
<summary>Android reports a conflict with an installed app. What should I do?</summary>

The signing keys usually differ. Export a backup from the installed version before uninstalling it, then install the new package and restore your data. Use builds from the same source and signing key for future updates.

</details>

<details>
<summary>Are the web and Windows versions available?</summary>

This repository retains the shared frontend and desktop source. Android is this fork's primary focus. See the [advanced guide](docs/advanced-guide.md) for web deployment and desktop builds, or visit [GPT Image Playground](https://github.com/CookSleep/gpt_image_playground) for upstream distributions.

</details>

## Development

### Prerequisites

- Node.js 24 and npm
- JDK 17
- Android SDK Command-line Tools, Platform 36, Build Tools 35.0.0, and Platform Tools
- `ANDROID_HOME` configured, or `sdk.dir` set in `android/local.properties`

Install the SDK packages and accept their licenses:

```bash
sdkmanager 'platform-tools' 'platforms;android-36' 'build-tools;35.0.0'
sdkmanager --licenses
```

### Build a debug APK

```bash
git clone https://github.com/OddlyLabs/OddlyImage.git
cd OddlyImage
npm ci
node android/scripts/build-web.mjs
cd android
./gradlew :app:assembleDebug --console=plain
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk`. Use `gradlew.bat` on Windows.

For signing, releases, and upstream synchronization, see the [Android development guide](ANDROID.md). Run `npm run dev` from the repository root to work on the shared frontend; browser previews use web networking.

### Validate changes

From the repository root:

```bash
npm run build
npm test
node android/scripts/build-web.mjs
npm ci --prefix android/tools
npx --prefix android/tools playwright install chromium
npm test --prefix android/tools
```

For native unit tests, static analysis, and the APK build:

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain
```

Device and upgrade checks are documented in the [Android guide](ANDROID.md). The [mock API guide](docs/mock-image-api.md) explains local API testing.

### Repository layout

```text
android/
  app/           Android container, native networking, and system integration
  web/           WebView bridge and platform adapters
  scripts/       Web bundling, device validation, and upstream synchronization
  tools/         Browser integration tests and validation tools
src/             Shared React UI, provider configuration, and data runtime
docs/            Guides and screenshots
src-tauri/       Upstream desktop client
```

## Contributing

[Pull requests](https://github.com/OddlyLabs/OddlyImage/pulls) improving Android usability, API compatibility, tests, and documentation are welcome.

1. Fork the repository and create a branch. Keep each change focused and independently verifiable.
2. Follow [AGENTS.md](AGENTS.md), the existing code style, and data compatibility requirements.
3. Run the relevant build and tests, and explain the use case and verification results in your PR.

For Android compatibility reports, include the device model, Android and WebView versions, app version, and reproduction steps. Remove API keys, configuration links, and private service addresses from logs and screenshots. For vulnerabilities in shared upstream code, see the [upstream security policy](SECURITY.md).

## License and acknowledgments

Released under the [MIT License](LICENSE), with the original author and upstream copyright notices preserved.

- [CookSleep / GPT Image Playground](https://github.com/CookSleep/gpt_image_playground) provides the image workspace, provider integrations, and data features.
- [Android third-party notices](android/THIRD_PARTY_NOTICES.txt) and [shared dependency notices](src/assets/third-party-notices.txt) are also available in the app under **设置 → 关于 → 第三方许可** (Settings → About → Third-party licenses).
- [Font and other license files](third-party-licenses) contain the licenses for bundled fonts and other resources.
