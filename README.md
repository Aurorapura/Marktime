<div align="center">

# 时痕 Marktime

**把时间，留在画面里。**

完全开源（MIT）· 无会员墙 · 无内购 · 无广告 · 本地隐私可审计的胶片滤镜水印相机

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-2EA44F?style=flat-square" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Android-10%2B%20%28API%2029%29-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 10+ (API 29)">
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.5.0">
  <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
</p>

<p align="center">
  <a href="https://github.com/Aurorapura/Marktime/releases/latest"><img src="https://img.shields.io/badge/%E7%AB%8B%E5%8D%B3%E4%B8%8B%E8%BD%BD%20APK-v1.0.0-E4572E?style=for-the-badge&logo=android&logoColor=white" alt="立即下载 Marktime APK v1.0.0"></a>
  <a href="https://github.com/Aurorapura/Marktime/releases"><img src="https://img.shields.io/badge/%E7%89%88%E6%9C%AC%E5%8E%86%E5%8F%B2-All%20Releases-121110?style=for-the-badge" alt="All Releases"></a>
</p>

</div>

---

## 📥 下载安装

**最新版本：v1.0.0** · Android 10 及以上（API 29+）· 约 63.2 MB

| 下载 | 说明 |
| :--- | :--- |
| **⬇️ [Marktime-1.0.0-release.apk](https://github.com/Aurorapura/Marktime/releases/latest/download/Marktime-1.0.0-release.apk)** | 正式签名 Release APK（GitHub Releases 永久直链） |
| [Marktime-1.0.0-release.apk.sha256](https://github.com/Aurorapura/Marktime/releases/latest/download/Marktime-1.0.0-release.apk.sha256) | SHA-256 校验值（`<哈希>  <文件名>` 格式） |
| [全部版本 · GitHub Releases](https://github.com/Aurorapura/Marktime/releases) | 版本历史与更新说明 |

**安装步骤**

1. 点击上方 **立即下载 APK** 或下载表格中的直链，保存 `Marktime-1.0.0-release.apk`。
2. 首次安装时，按系统提示允许浏览器 / 文件管理器“安装未知应用”。
3. 打开 APK 安装，首次启动授予相机与照片读取权限即可开始拍摄。

**升级与签名校验**

- Android 只允许**签名一致**的 APK 覆盖安装。请始终使用由同一发布密钥签名的 Marktime 新版本升级；若此前装过其他签名的版本（包括自行编译的 debug 包），请先备份数据并卸载旧版。
- 正式版签名证书（RSA 2048）SHA-256 指纹：`881148a9567b17bfb2a835a996a0c48ab99d830c0d3a5bc074b8bfc249e76917`
- 下载后可对照发布页的 `.sha256` 文件校验 APK 完整性。

## ✨ 功能亮点

时痕把胶片滤镜、矢量水印与时间印记收进一条本地工作流：从取景拍摄、编辑配方，到批量重出，全程留在你的 Android 设备上。

### 🌅 八阶太阳高度 · 原创胶片调色

以太阳在天空中的高度为线索，**8 阶太阳高度**原创 3D LUT 串起一天的光线情绪；再加 **原色直出**，共 **9 个主预设**。

| # | 预设 | 太阳高度 | 光线气质 |
| :-: | :--- | :-: | :--- |
| 01 | **清晨微光** DAWN | −6° | 冷青蓝晨雾 · 微玫瑰金高光 |
| 02 | **破晓日出** SUNRISE | +1° | 金琥珀高光 · 蜜桃珊瑚中调 |
| 03 | **晨光向午** LATE MORNING | +24° | 清亮通透 · 明净钴蓝 |
| 04 | **正午烈阳** HIGH NOON | +62° | 硬朗烈阳 · 翠绿钴蓝 |
| 05 | **斜阳渐落** GOLDEN | +14° | 蜜金暖调 · 奶油滚降 |
| 06 | **悬日地平线** HORIZON | 0° | 熔金橙 × 暮紫 |
| 07 | **暮色蓝调** DUSK | −6° | 宝石钴蓝 · 洋红残光 |
| 08 | **皓月当空** MOONLIGHT | 月上中天 | 银蓝月色 |

- 每款 LUT 为 **33×33×33** 精度，由仓库内的生成器确定性计算得出，**未从任何商业 App 提取、采样或复制**；每个 `.cube` 文件头都带有原创声明与授权信息。
- 另有 7 款早期风格（奶油暖阳、清透胶片、森系青雾、暮色霓虹、文档净白、质感黑白、冷灰专业）以 `.cube` 形式保留，共 16 个原创 LUT 随仓库与 APK 分发，全部以 **CC0 1.0 / MIT** 开源。
- 滤镜强度可调，生活 / 工作场景独立切换。

### 🎞 实时 3D LUT · 胶片暗房

- **所见即所得**：CameraX 取景预览上实时套用 3D LUT；拍摄、相册编辑与批量重出共用 OpenGL ES 3 / EGL 离屏渲染管线，成片与预览一致。
- **胶片暗房动效**：切换预设时有 160 ms 的暖纸显影呼吸（0 → 10% → 0），让每次调色都有暗房显影的仪式感。
- **双指捏合变焦 1×–10×**：优先使用 CameraX 硬件变焦，设备不支持时自动回退为中心裁切软件变焦。
- **非破坏性配方**：滤镜、水印、输出参数以 JSON 配方存入 Room；原图永不改写，随时可以回来调整并重出。

### 🖋 自由排版矢量水印

- 水印由 Canvas 按**成片分辨率**直接绘制：文字、底板、阴影 / 描边与 Logo 保持矢量清晰。
- **9 款内置模板**：5 款生活模板（胶片边框日期、拍立得便签、旅行坐标条、电影字幕、极简签名）+ 4 款工作模板（工程打卡四要素、考勤时间戳、巡检取证记录、纯白便签工作卡）；也可把当前水印另存为自定义模板。
- 支持九宫格锚点、拖动预览定位、双指缩放字号，字号 / 颜色 / 透明度等自由调整。
- 占位符自动填充：`{date}` `{time}` `{location}` `{latlng}` `{project}` `{note}` `{weather}` `{sn}`。

### 📚 批量原图重出

- 从相册多选原图，复用同一配方，一次批量渲染成片。
- 由 WorkManager 前台任务逐张处理，通知栏展示实时进度，可取消并继续；每张都从原图重新渲染，不损失画质。

### 🗂 导出与本地记录

- 成片以 JPEG 写入系统相册 `Pictures/Marktime`（MediaStore），原图不改写。
- 详情页可通过系统分享面板发送成片；没有账号体系，也不含广告或追踪。

## 📷 界面实拍

> 以下为 Marktime v1.0.0 实拍截图（`docs/screenshots/`）。

| 实时取景 | 八阶太阳高度 | 水印编辑器 | 水印模板库 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-viewfinder.jpg" width="240" alt="实时取景界面"> | <img src="docs/screenshots/02-filter-solar.jpg" width="240" alt="八阶太阳高度滤镜"> | <img src="docs/screenshots/03-watermark-editor.jpg" width="240" alt="水印编辑器"> | <img src="docs/screenshots/04-batch.jpg" width="240" alt="水印模板库（9 款内置模板）"> |

## 🧱 技术栈

| 层 | 选型 |
| :--- | :--- |
| 语言与 UI | Kotlin 2.5.0 · Jetpack Compose（Material 3，Compose BOM 2026.12.00） |
| 相机 | CameraX 1.7.0（core / camera2 / lifecycle / view） |
| 渲染 | OpenGL ES 3 / EGL 离屏渲染 · 33³ 3D LUT（Adobe `.cube`）与 GLSL 调色 |
| 数据 | Room 2.8.5 · DataStore Preferences · kotlinx.serialization JSON |
| 后台与媒体 | WorkManager 2.12.0 · MediaStore · ExifInterface 1.4.1 |
| 构建 | Gradle Wrapper 9.9.3 · Android Gradle Plugin 9.5.3 · KSP 2.3.15 · JDK 17 |
| Android SDK | compileSdk 37.1 · targetSdk 36 · minSdk 29（Android 10+） |

## 🛠 构建指南

**环境要求**：JDK 17、Android SDK Platform 37.1（`compileSdk = 37`、`compileSdkMinor = 1`）。其余依赖版本由 `gradle/libs.versions.toml` 管理。

```bash
git clone https://github.com/Aurorapura/Marktime.git
cd Marktime

# 调试构建（无需任何密钥）
./gradlew :app:assembleDebug

# 本地单元测试
./gradlew :app:testDebugUnitTest
```

Windows PowerShell 使用 `.\gradlew.bat` 代替 `./gradlew`。调试 APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。

### 已签名 Release 构建

仓库**不包含任何密钥或密码**。`app/build.gradle.kts` 只有在设置了环境变量 `MARKTIME_KEYSTORE_PROPS`、且其指向的 `keystore.properties` 存在时，才创建 release signingConfig；否则 release 构建自动回退为不签名，克隆仓库的任何人仍可正常编译。

1. 在仓库**之外**生成你自己的密钥库（示例：RSA 2048、有效期 10950 天）：

   ```bash
   keytool -genkeypair -v -keystore marktime-release.jks \
     -storetype PKCS12 -alias marktime -keyalg RSA -keysize 2048 -validity 10950
   ```

2. 在仓库之外新建 `keystore.properties`（UTF-8），键名如下，值请换成你自己的：

   ```properties
   storeFile=/absolute/path/to/marktime-release.jks
   storePassword=<your-store-password>
   keyAlias=marktime
   keyPassword=<your-key-password>
   ```

3. 设置环境变量并构建：

   ```bash
   MARKTIME_KEYSTORE_PROPS=/absolute/path/to/keystore.properties ./gradlew :app:assembleRelease
   ```

   Windows PowerShell：

   ```powershell
   $env:MARKTIME_KEYSTORE_PROPS = '<keystore.properties 的绝对路径>'
   .\gradlew.bat :app:assembleRelease
   ```

> **安全提示**：`keystore.properties`、`.jks`、`.keystore`、`local.properties` 与构建产物均已在 `.gitignore` 中忽略。请把密钥库与口令备份到离线安全位置——丢失签名密钥将无法为已安装用户提供覆盖升级。仓库不包含本机 SDK 路径配置；请通过 `ANDROID_HOME` 等环境变量或 Android Studio 自动生成本机配置。

## 🔐 隐私与权限

时痕是**本地优先**的相机：不创建账号，不接入广告，不包含统计 / 追踪 SDK，当前源码中也没有上传照片或埋点的实现。取景、LUT 调色、水印绘制、批量渲染全部在本机完成。应用关闭了系统备份（`android:allowBackup="false"`）并禁止明文 HTTP（`usesCleartextTraffic="false"`）；配方与模板保存在应用私有数据中，成片写入系统相册的 `Pictures/Marktime`。

Manifest 实际声明的权限如下（如实披露，包括网络权限）：

| 权限 | 用途 |
| :--- | :--- |
| `CAMERA` | 相机取景与拍摄 |
| `READ_MEDIA_IMAGES` | Android 13+ 从相册读取原图进行编辑 / 批量重出 |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Android 14+ 仅授权所选照片 |
| `READ_EXTERNAL_STORAGE`（maxSdkVersion 32） | Android 12 及以下读取相册原图 |
| `WRITE_EXTERNAL_STORAGE`（maxSdkVersion 28） | 旧系统兼容声明；minSdk 为 29，实际安装不会请求 |
| `ACCESS_MEDIA_LOCATION` | 访问照片中的位置等媒体元数据（EXIF） |
| `INTERNET` | Manifest 确实声明了网络权限，用于系统分享 / 依赖兼容等场景；因此不宣称“零网络权限”。当前代码不含照片上传、广告或统计逻辑，欢迎审计 |
| `POST_NOTIFICATIONS` | Android 13+ 展示批量处理进度通知 |
| `FOREGROUND_SERVICE` | 批量处理前台服务 |
| `FOREGROUND_SERVICE_DATA_SYNC` | 批量处理前台服务类型（dataSync） |

## 📄 开源许可

- **应用代码**：MIT License，全文见 [`LICENSE`](LICENSE)。Copyright (c) 2026 Aurorapura。
- **内置 LUT**：16 个 `.cube` 素材均为原创程序化生成，以 **CC0 1.0 / MIT** 授权；生成器 [`tools/generate_luts.py`](tools/generate_luts.py) 与 [`tools/gen_solar_luts.py`](tools/gen_solar_luts.py) 以 MIT 授权。未使用任何商业滤镜或来源不明的 LUT 素材。
- **第三方依赖**：AndroidX、Kotlin、Jetpack Compose、CameraX、Room、WorkManager 等为 Apache-2.0；逐项版本、版权与许可说明见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)，Apache-2.0 全文见 [`LICENSES/Apache-2.0.txt`](LICENSES/Apache-2.0.txt)。
- **字体**：仓库与 APK 不包含 `.ttf` / `.otf` 字体文件，仅运行时引用设备系统字体；用户自行导入的字体只在本地使用，不随仓库或 APK 分发。

## 🤝 支持与赞助

时痕以 MIT 完全开源：没有会员墙、内购或付费滤镜包，核心功能在本地完整可用。如果你喜欢它，欢迎 Star、分享给朋友，或通过 Issue / PR 一起改进。项目未来仅接受 GitHub Sponsors / 爱发电等**自愿赞助**，不改变 MIT 许可与本地功能的完整性。

## 📝 演示素材与隐私说明

- README 截图与宣传演示中的海湾夕阳等摄影样片来自 Unsplash（[Unsplash License](https://unsplash.com/license)：可免费商用、修改，无需强制署名），来源与授权明细见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)；App 本体不包含商业字体或第三方商业 LUT。
- 内置 16 款 3D LUT 全部为本项目原创开源（CC0 1.0 / MIT）。
- 时痕不创建账号，不接入广告或统计 SDK；取景、LUT 调色、水印绘制、批量渲染等所有照片处理均在本地完成。

---

**English** — Marktime is a fully open-source (MIT) Android film-filter, watermark-camera and batch re-render studio. No paywall, no in-app purchases, no ads, no account; photos are processed entirely on-device. Requires Android 10+ (API 29). Grab the latest signed APK from [GitHub Releases](https://github.com/Aurorapura/Marktime/releases/latest) and see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for third-party licenses.
