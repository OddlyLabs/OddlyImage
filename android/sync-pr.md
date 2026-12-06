合并 CookSleep/gpt_image_playground 的最新代码，沿用独立的安卓适配层。

已完成 TypeScript 检查、前端打包与 APK 构建。合并前手动运行 Android APK 工作流，确认浏览器、原生网络与实际 WebView 检查通过。

发布新 APK 前递增 android/version.properties 中的 versionCode，并按需调整 revision。
