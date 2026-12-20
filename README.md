# JMComic Android（禁漫天堂 Android 原生客户端）

[![License](https://img.shields.io/badge/License-LGPL--3.0-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/HEXIkx/JMComic-Android)](https://github.com/HEXIkx/JMComic-Android/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20%28API%2026%2B%29-3DDC84.svg)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.20-7F52FF.svg)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-4285F4.svg)](https://developer.android.com/jetpack/compose)

- `JMComic-qt`（PySide6 桌面客户端）的 **Android 原生移植**，使用 Kotlin + Jetpack Compose + Material 3 重写。
- 保留桌面端大部分功能与全部网络/阅读设置项（图片超分按需求移除），不是套 WebView 的壳应用。
- 本仓库是非官方移植，仅供技术研究使用，请勿用于其他用途；请遵守所在地区的法律法规。
- 原桌面仓库不做修改：[tonquer/JMComic-qt](https://github.com/tonquer/JMComic-qt)。

## 功能

- **账号**：登录/注册/找回密码、保存密码（Keystore 加密）、**自动登录**、会话失效自动校验与静默重登、**自动签到**/补签、用户资料编辑、服务端登出。
- **首页/探索/搜索**：首页推荐、最新、连载；分类/排行/星期表（可横滑分类 Tab、热词、时间筛选）；关键词/标签/作者/作品/角色搜索、JM 号直达；搜索历史、热词、骨架屏、下拉刷新。
- **漫画详情/评论**：收藏、点赞、连载跟踪、章节列表（按 10 话折叠）、相关作品/作者/人物、评论列表/回复/发送、购买入口、标签跳转搜索。
- **阅读器**：7 种桌面翻页模式、串行图片加载队列、分块还原、GIF/动图播放、整页缩放、全屏、进度滑块、章节菜单、内置 API/图片分流，GIF 大章节有界内存 + 本地磁盘缓存，退出全屏自动恢复系统状态栏。
- **下载与本地**：前台下载服务、批量下载、暂停/继续、下载格式转换规则、本地收藏、本地漫画（目录/ZIP/CBZ/SAF）、历史记录。
- **网络存储与迁移**：WebDAV/SMB/SMBv3 上传、ComicInfo.xml、备份/恢复、桌面 `config.ini` 导入、屏蔽词。
- **账号社交**：通知中心、连载跟踪、收藏标签、任务/金币商店（AVS Cookie 自动补齐）、我的评论/观看记录、随机推荐。
- **界面**：主题（跟随系统/浅色/深色 + 主题色）、界面缩放、字体导入/字号、语言选项、屏蔽自动旋转、IP 分流/DoH/代理、设置项与桌面端键名保持一致。

完整对照表与限制见 [docs/features.md](docs/features.md)，设置项映射见 [docs/settings-mapping.md](docs/settings-mapping.md)，最新变更见 [CHANGELOG.md](CHANGELOG.md)。

## 如何使用

1. 从本仓库 [Releases](https://github.com/HEXIkx/JMComic-Android/releases/latest) 下载最新的 `jmcomic-android-1.3.8-release.apk`（正式签名包，包名 `com.jmcomic.android`）或 `jmcomic-android-1.3.8-debug.apk`（调试包，包名 `com.jmcomic.android.debug`，可与正式包共存）；Release 同时附带 `SHA256SUMS.txt`。
2. 安装到 Android 8.0（API 26）及以上设备；调试包包名为 `com.jmcomic.android.debug`，正式包为 `com.jmcomic.android`。
3. 首次启动如遇到域名解析失败，可在「设置 → 网络」中开启 DoH、切换 API/图片分流，或在首页标题栏打开「切换分流」。
4. 登录页可勾选「保存密码 / 自动登录 / 自动签到」；开启自动登录后，token 过期时会使用加密保存的账号密码静默重登，失败则自动退回未登录状态，不会继续显示旧账号信息。
5. 阅读器支持 7 种翻页模式：左右翻页、上下滚动、左右/右左双页、左右/右左滚动、等宽模式；阅读设置面板内可切换线路分流。
6. 下载、本地漫画、网络存储、备份恢复等入口位于底部「下载」页与「我的 → 设置」。

## 如何编译

### 环境

- Android Studio 或 Android SDK Platform 36（Build-Tools 最新版）
- JDK 17+
- Gradle Wrapper 已随仓库提供（Gradle 8.13 / AGP 8.13.2 / Kotlin 2.2.20）
- 设备需 Android 8.0（API 26）及以上

### 命令

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- 调试 APK 输出：`app/build/outputs/apk/debug/app-debug.apk`
- 运行单元测试：`./gradlew :app:testDebugUnitTest`
- 如需本地分发，可自行复制到 `dist/`（`dist/*.apk` 默认不提交进 Git，见 [.gitignore](.gitignore)）
- 正式发布签名的配置方式：在仓库根目录创建（已忽略的）`keystore.properties`，或使用环境变量 `JMCOMIC_KEYSTORE_FILE`、`JMCOMIC_KEYSTORE_PASSWORD`、`JMCOMIC_KEY_ALIAS`、`JMCOMIC_KEY_PASSWORD`；字段示例见 [keystore.properties.example](keystore.properties.example)。配置后执行 `./gradlew :app:assembleRelease` 即生成签名正式包。
- 正式签名密钥应单独备份并妥善保管；更换密钥后旧版本无法覆盖安装。详见 [docs/build.md](docs/build.md#release-签名与发布)。

更完整的构建、测试、真机验证与常见问题见 [docs/build.md](docs/build.md)。

## 界面

| 首页 | 分类（横滑 Tab + 汇总关键词） |
| --- | --- |
| ![首页](docs/screenshots/home_3col.png) | ![分类](docs/screenshots/category_tabs.png) |

| 搜索（历史/热词，流式换行） | 阅读器：上下滚动 |
| --- | --- |
| ![搜索](docs/screenshots/tag_search.png) | ![上下滚动](docs/screenshots/reader_updown.png) |

| 设置 | 我的 |
| --- | --- |
| ![设置](docs/screenshots/settings.png) | ![我的](docs/screenshots/mine.png) |

> 截图来自开发阶段的模拟器/真机联调，可能晚于最新界面；最新效果以实际构建为准。截图中出现的漫画封面与阅读内容均已做马赛克处理（18+ 内容合规）。全部截图及说明见 [docs/screenshots/README.md](docs/screenshots/README.md)。

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [docs/README.md](docs/README.md) | **文档总入口**：仓库结构、桌面端目录/模块如何对应到 Android、阅读顺序 |
| [docs/features.md](docs/features.md) | 桌面端 → Android 功能对照、已实现/未实现/已知限制、页面与源码入口 |
| [docs/architecture.md](docs/architecture.md) | 源码架构、启动流程、数据存储、网络、图片/阅读器管线、下载/本地/NAS、会话与缓存 |
| [docs/build.md](docs/build.md) | 编译环境、命令、单元测试、真机验证、故障排查 |
| [docs/protocol.md](docs/protocol.md) | JM 接口协议、token/AES、图片分块、域名与分流、登录 401/AVS 约定 |
| [docs/settings-mapping.md](docs/settings-mapping.md) | 桌面端设置键到 Android 设置项/操作入口的完整映射 |
| [docs/screenshots/README.md](docs/screenshots/README.md) | 截图图库索引 |
| [CHANGELOG.md](CHANGELOG.md) | 版本更新日志（含 2026-12 移植与真机联调修复记录） |
| [README-ANDROID.md](README-ANDROID.md) | 旧版说明入口（保留兼容；主文档已迁移至本 README 与 docs/） |

## 项目结构

```text
JMComic-Android/
├── README.md                  GitHub 首页说明（本文件）
├── CHANGELOG.md               更新日志
├── LICENSE / NOTICE           LGPL-3.0 许可与第三方组件声明
├── docs/                      架构、功能对照、构建、协议、设置映射、截图
├── .github/                   Issue 模板与 Android CI 工作流
├── gradle/                    version catalog 与 wrapper
├── app/                       唯一 Android 应用模块
│   └── src/main/java/com/jmcomic/android/
│       ├── core/              协议/解析/网络/图片/存储/工具
│       ├── data/              settings、Room、数据仓库（repo）
│       ├── di/                AppGraph 手工依赖注入
│       ├── service/           下载前台服务
│       ├── ui/                Compose 页面（home/explore/search/book/reader/...）
│       └── util/              配置导入、Locale
├── app/src/test/              JVM 单元测试
└── dist/                      本地分发的调试 APK（APK 不纳入 Git）
```

## 已知限制

- 图片超分（waifu2x/Real-ESRGAN 等）按需求整体移除；自动翻页/自动滚动已移除。
- 桌面专属设置（ECH、HTTP/3、OpenGL、窗口位置等）保留键值但手机端不生效，设置页内有说明。
- JXL 无系统解码器；AVIF 仅 Android 12+；动图在 Android 9+ 播放，低版本显示首帧。
- 小说模块、创作者模块、`album_download_2`、`daily_list` 未实现；评论投票已被官方停用。
- 界面文案目前以简体中文为主，语言选项影响系统 Locale 与部分格式化。
- 当前网络环境下直连 JM 域名可能 DNS 失败，应用会提示开启 DoH/切换分流并允许重试。

更多差异见 [docs/features.md](docs/features.md) 与 [docs/architecture.md](docs/architecture.md)。

## 参考与致谢

- 桌面客户端：[tonquer/JMComic-qt](https://github.com/tonquer/JMComic-qt)（LGPL-3.0；本项目的功能语义、协议细节与部分图标资源来源）
- 接口参考：[JMComic-Api-Java](https://github.com/Jukomu/JMComic-Api-Java)（APP 接口请求头、token/AES、登录态与接口行为）
- 下载协议参考：[JMComic-Crawler-Python](https://github.com/hect0x7/JMComic-Crawler-Python)

## 许可与免责声明

- 本项目以 **GNU LGPL-3.0** 许可发布，详见 [LICENSE](LICENSE) 与 [NOTICE](NOTICE)。
- 本项目与原桌面项目作者、禁漫天堂官方均无隶属关系，为非官方技术研究性质的移植。
- 请勿将本项目用于商业用途或任何违法用途；因使用本项目产生的后果由使用者自行承担。
