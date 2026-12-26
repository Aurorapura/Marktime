# Third-Party Notices — 时痕 Marktime

时痕 Marktime 应用代码以 MIT License 授权，全文见 [`LICENSE`](LICENSE)。
本文件记录当前版本（versionName 1.0.0）实际使用的第三方组件、内置素材与字体的授权状态。
依赖版本以 `gradle/libs.versions.toml` 为准，应用版本以 `app/build.gradle.kts` 为准。

## 运行时依赖（随 APK 分发）

| 组件 | 版本 | 许可 | 著作权 / 备注 |
| --- | --- | --- | --- |
| AndroidX Core KTX (`androidx.core:core-ktx`) | 1.19.0 | Apache-2.0 | © The Android Open Source Project |
| AndroidX Activity Compose (`androidx.activity:activity-compose`) | 1.13.0 | Apache-2.0 | © The Android Open Source Project |
| AndroidX Lifecycle（runtime-compose、viewmodel-compose） | 2.10.0 | Apache-2.0 | © The Android Open Source Project |
| AndroidX Room（room-runtime、room-ktx、room-compiler） | 2.8.5 | Apache-2.0 | © The Android Open Source Project；compiler 仅参与编译 |
| AndroidX SQLite（sqlite、sqlite-ktx） | 2.6.2 | Apache-2.0 | © The Android Open Source Project |
| AndroidX DataStore Preferences | 1.3.0 | Apache-2.0 | © The Android Open Source Project |
| AndroidX WorkManager (`work-runtime-ktx`) | 2.12.0 | Apache-2.0 | © The Android Open Source Project；批量处理后台任务 |
| AndroidX ExifInterface | 1.4.1 | Apache-2.0 | © The Android Open Source Project |
| AndroidX CameraX（camera-core、camera-camera2、camera-lifecycle、camera-view） | 1.7.0 | Apache-2.0 | © The Android Open Source Project |
| Jetpack Compose BOM 2026.12.00：Compose UI、UI Graphics、UI Tooling Preview、Material 3、Material Icons Extended、Animation | 由 BOM 管理 | Apache-2.0 | © The Android Open Source Project |
| Kotlin（stdlib、Compose compiler plugin、Serialization compiler plugin） | 2.5.0 | Apache-2.0 | © JetBrains s.r.o. and contributors |
| KSP（Kotlin Symbol Processing） | 2.3.15 | Apache-2.0 | © Google LLC；仅参与编译 |
| kotlinx.coroutines（android） | 1.11.0 | Apache-2.0 | © JetBrains s.r.o. and contributors |
| kotlinx.serialization（json） | 1.8.1 | Apache-2.0 | © JetBrains s.r.o. and contributors |

## 构建与测试工具（不进入 APK）

| 组件 | 版本 | 许可 | 备注 |
| --- | --- | --- | --- |
| Android Gradle Plugin | 9.5.3 | Apache-2.0 | 构建期工具 |
| Gradle wrapper | 9.9.3 | Apache-2.0 | 构建期工具 |
| JUnit 4 | 4.13.2 | Eclipse Public License 1.0 | 仅 `testImplementation` |
| kotlinx.coroutines-test | 1.11.0 | Apache-2.0 | 仅 `testImplementation` |

完整 Apache License 2.0 文本见 [`LICENSES/Apache-2.0.txt`](LICENSES/Apache-2.0.txt)（另：<https://www.apache.org/licenses/LICENSE-2.0>）。
上述组件各自的版权、Apache-2.0 §4 通知与 NOTICE 文件保留在对应上游构件中；本项目不修改其源文件。
Eclipse Public License 1.0 文本：<https://www.eclipse.org/legal/epl-v10.html>（仅测试期使用，不随应用分发）。

## 字体

- 本仓库与 APK **未打包任何 `.ttf` / `.otf` / `.woff` 字体文件**，`app/src/main/assets/` 下仅有 `luts/`。
- 字体选择中的“系统黑体 / 系统宋体 / 等宽”仅为运行时引用 Android 系统字体族 `sans-serif` / `serif` / `monospace`（另有一档 `serif` 加宽字距的“手写衬线感”样式）。系统字体由设备厂商随系统提供，本项目不复制、不打包、不再分发，因此不需要在仓库中附带 OFL 许可证；不同设备上的实际字形可能不同。
- 用户自行导入的 TTF / OTF 字体会被复制到应用私有目录 `filesDir/fonts`，**仅限本机个人使用**：不上传、不随模板、仓库或 APK 分发。导入者应自行确认所导入字体的授权。

## 内置 LUT 素材

`app/src/main/assets/luts/` 下 16 个 `.cube` 文件（33×33×33，约 0.97 MB/个）：原有 8 个（`original`、`cream_warm`、`film_olympus`、`forest_mist`、`neon_dusk`、`doc_crisp`、`clarity_mono`、`slate_pro`）由
[`tools/generate_luts.py`](tools/generate_luts.py) 以纯 Python 标准库、确定性程序化生成；
新增太阳高度系列 8 个（`solar_01_dawn`、`solar_02_sunrise`、`solar_03_late_morning`、`solar_04_noon`、`solar_05_golden`、`solar_06_horizon`、`solar_07_dusk`、`solar_08_moon`）由
[`tools/gen_solar_luts.py`](tools/gen_solar_luts.py) 以 Python + numpy、确定性程序化生成。两者均
未从任何商业 App（如 NOMO、醒图、VSCO 等）提取、采样、逆向或复制任何 LUT、滤镜包或素材。

- 生成器源码：**MIT License**（文件头注明）。
- 生成的 LUT 数据：**CC0 1.0 Universal**（<https://creativecommons.org/publicdomain/zero/1.0/>）。
- 每个 `.cube` 文件头带有 `Marktime original procedural 3D LUT ... - MIT / CC0` 来源声明；原有 look 的数学构造与文件名用途记录在 `tools/generate_luts.py` 的 `LUT_SPECS` 中，太阳高度系列记录在 `tools/gen_solar_luts.py` 的 `LOOKS` 中；重新运行对应生成器即可复现同名同内容文件。`tools/gen_solar_luts.py` 与创作目录中的生成器一致；`.cube` 注释头保留的 `调色研发/gen_solar_luts.py` 是同一生成器的创作时路径标签，不涉及授权变化，数值数据不受影响。

## 应用图标与界面素材

启动图标为 Marktime 项目原创素材，随项目代码以 MIT License 授权，不含第三方图形库资源。

## 演示取景与摄影素材

Marktime App 本体**不包含商业字体或第三方商业 LUT**：16 个内置 `.cube` 均为本项目原创（CC0 1.0 / MIT），字体仅在运行时引用设备系统字体。README 与宣传演示中出现的海湾夕阳等摄影样片来自 Unsplash，依 [Unsplash License](https://unsplash.com/license) 使用：可免费商用、可修改，无需强制署名。这些摄影素材仅用于演示与文档，不随 APK 分发。

| 用途 | 摄影样片 | 来源 URL | 授权 |
| --- | --- | --- | --- |
| 演示主场景（README 截图 / 宣传背景） | 海湾夕阳 | <https://images.unsplash.com/photo-1439405326854-014607f694d7> | [Unsplash License](https://unsplash.com/license) |
| 备选场景 | 森林雾气 | <https://images.unsplash.com/photo-1470071459604-3b5ec3a7fe05> | [Unsplash License](https://unsplash.com/license) |

`docs/screenshots/` 展示 Marktime 的真实运行界面截图，仅包含应用界面与上述演示照片素材，不包含用户个人数据。App 内 16 款 `.cube` LUT 均为原创 CC0（8 款太阳高度系列 + 8 款原有系列；其中“原色直出”为第 9 个主预设，其余 7 款原有 look 为保留资源）。