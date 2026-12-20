# 文档总入口

[JMComic-Android](../README.md) 的文档按「使用 → 功能对照 → 架构/协议 → 构建/测试」组织。桌面端仓库为 [JMComic-qt](https://github.com/tonquer/JMComic-qt)，本目录的说明均以 Android 原生实现为准。

## 建议阅读顺序

1. [README.md](../README.md) —— 项目简介、功能概览、安装与构建入口
2. [features.md](features.md) —— 桌面端功能在 Android 的对等实现、未实现项与已知限制
3. [architecture.md](architecture.md) —— 源码结构、启动流程、数据流、缓存与会话管理
4. [protocol.md](protocol.md) —— JM 接口协议、加密、分块、鉴权与异常约定
5. [settings-mapping.md](settings-mapping.md) —— 桌面端设置键与 Android 设置项映射
6. [build.md](build.md) —— 编译环境、命令、单元测试与真机验证
7. [CHANGELOG.md](../CHANGELOG.md) —— 版本变更与修复记录
8. [screenshots/README.md](screenshots/README.md) —— 界面截图索引

## 仓库顶层结构

```text
JMComic-Android/
├── README.md                   GitHub 首页（简介/功能/使用/构建/文档索引）
├── CHANGELOG.md                版本更新日志
├── LICENSE / NOTICE            LGPL-3.0 与第三方组件声明
├── README-ANDROID.md           旧版 README 兼容入口（内容已迁移至 docs/ 与 CHANGELOG.md）
├── docs/                       本文档目录
├── .github/                    Issue 模板与 Android CI 工作流
├── gradle/                     Gradle Wrapper + libs.versions.toml
├── gradlew / gradlew.bat       Gradle Wrapper 脚本
├── build.gradle.kts            根构建脚本
├── settings.gradle.kts         工程名与模块声明（:app）
├── gradle.properties           JVM/Gradle 参数
├── app/                        Android 应用模块（唯一模块）
│   ├── build.gradle.kts        编译/依赖配置
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/java/          Kotlin 源码（见 architecture.md）
│       ├── main/res/           Android 资源、图标、主题等
│       ├── main/AndroidManifest.xml
│       └── test/               JVM 单元测试
├── dist/                       本地调试 APK 分发目录（*.apk 被 .gitignore 忽略）
└── tools/                      预留目录
```

## 桌面端 → Android 目录/模块对照

参考桌面端仓库 `JMComic-qt` 的顶层结构（`src/`、`res/`、`script/`、`translate/`、`ui/`、`lib/`、`CHANGELOG`），Android 端采用单一 Gradle 模块，按职责拆包：

| 桌面端位置 | Android 对应 | 说明 |
| --- | --- | --- |
| `src/config/setting.py` | `data/settings/AppSettings.kt`、`SettingsSchema.kt`、`SettingsRepository.kt` | 设置模型、目录（85 个 schema 条目）、DataStore/JSON 持久化 |
| `src/config`（域名/远端配置） | `core/net/JmConfigRepository.kt`、`core/protocol/JmConstants.kt` | 远端域名配置、候选线路、CDN IP 与 DoH 常量 |
| `src/server` / `src/task` | `core/net/JmApiClient.kt`、`data/repo/*.kt`、`service/DownloadService.kt` | 网络请求、账号/目录/下载任务、前台服务 |
| `src/tools`（协议/图片工具） | `core/protocol/JmCrypto.kt`、`core/image/*.kt`、`core/util/*.kt` | token/AES、图片分块还原、格式识别、屏蔽词、HTML 文本 |
| `src/view/index` | `ui/home/HomeScreen.kt`、`ui/navigation/*` | 首页推荐/最新/连载、底部导航与路由 |
| `src/view/search` | `ui/search/SearchScreen.kt` | 搜索面板、历史/热词、结果分页 |
| `src/view/category` | `ui/explore/ExploreScreen.kt` | 分类/排行/星期表、分类汇总关键词、时间筛选 |
| `src/view/info` | `ui/book/BookDetailScreen.kt`、`ui/book/BookDetailCache.kt` | 漫画详情、标签、章节、点赞/跟踪/收藏/购买、详情缓存 |
| `src/view/read` | `ui/reader/ReaderScreen.kt` | 7 种阅读模式、图片缓存/加载、菜单、分流、缩放、全屏 |
| `src/view/comment` | `ui/comment/CommentScreen.kt`、`data/repo/CommentRepository.kt` | 评论列表/回复/发送、我的评论 |
| `src/view/download` | `ui/download/*`、`data/repo/DownloadManager.kt`、`service/DownloadService.kt` | 下载队列、批量下载、格式转换规则、通知栏服务 |
| `src/view/user` | `ui/account/LoginScreen.kt`、`ui/mine/MineScreen.kt`、`ui/account/SignInDialog.kt`、`ui/account/SocialScreens.kt`、`ui/account/TaskCenterScreen.kt` | 登录注册、我的、签到、资料编辑、通知/跟踪/收藏标签、任务金币 |
| `src/view/favorite` / `src/view/history` | `ui/favorite/FavoriteScreen.kt`、`ui/history/HistoryScreen.kt`、`data/repo/FavoriteRepository.kt` 等 | 账号收藏夹、本地收藏、本地/远端历史 |
| `src/view/nas` | `ui/nas/NasScreen.kt`、`data/repo/NasRepository.kt` | WebDAV/SMB/SMBv3/本地目标上传与 ComicInfo.xml |
| `src/view/setting` | `ui/settings/SettingsScreen.kt`、`ui/settings/FontImporter.kt` | 设置页分组、字体导入、配置导入/备份、清缓存 |
| `src/view/help` / `src/view/tool` | `ui/misc/MiscScreens.kt`、`ui/navigation/Routes.kt` | 帮助、关于、更新、日志、代理、用户工具、占位页 |
| `src/interface` + `ui/`（Qt `.ui`） | `ui/**/*.kt` + `ui/theme/*` | Compose 页面与 Material 3 主题，不再使用 Qt Designer |
| `res/theme`、`res/icon`、`res/tr` | `ui/theme/*`、`app/src/main/res/`、`util/LocaleUtil.kt`、`core/protocol/JmLang.kt` | 颜色/字体/图标/语言资源 |
| `translate/` | `util/LocaleUtil.kt` + Composable 文案 | 跟随系统 Locale、简中/繁中/EN 选项（界面文案以简中为主） |
| `lib/`（waifu2x/ncnn 等原生库） | 移除（图片超分功能整体移除） | 仅保留 Android 系统/第三方库支持的图片格式与 GIF/WebP 解码 |
| `script/`、`.github/` | `gradlew`、`app/build.gradle.kts`、`.github/workflows/android-ci.yml` | 构建由 Gradle Wrapper 与 GitHub Actions 完成 |
| `CHANGELOG` | `CHANGELOG.md` | 版本更新日志（Markdown） |
| `README.md` | `README.md` + `docs/` | GitHub 首页与分主题文档 |

## 关键源码索引

| 关注点 | 入口文件 |
| --- | --- |
| 应用启动/主题/语言/字体 | `MainActivity.kt`、`JmApp.kt`、`di/AppGraph.kt` |
| 路由与底部 Tab | `ui/navigation/AppNav.kt`、`Routes.kt`、`RootScreen.kt`、`ScreenStates.kt` |
| 页面状态与分页加载 | `ui/common/PagedLoader.kt`、`ui/common/Refresh.kt`、`ui/common/Skeleton.kt` |
| 认证/会话/自动登录/自动签到 | `data/repo/AuthRepository.kt`、`core/net/SessionStore.kt`、`core/net/JmApiClient.kt` |
| 设置 | `data/settings/AppSettings.kt`、`SettingsSchema.kt`、`SettingsRepository.kt` |
| 图片加载/分块/缓存 | `core/image/ImageRepository.kt`、`ImageDescrambler.kt`、`ImageFormats.kt` |
| 阅读器 | `ui/reader/ReaderScreen.kt` |
| 下载 | `data/repo/DownloadManager.kt`、`service/DownloadService.kt`、`ui/download/*` |
| 备份与迁移 | `data/repo/BackupRepository.kt`、`util/ConfigIniImporter.kt` |

> 说明：`README-ANDROID.md` 仅保留为旧链接入口；新内容请以本文件与 `README.md`、`CHANGELOG.md` 为准。
