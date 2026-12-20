# 架构与数据流

本文描述 Android 原生移植的运行结构、关键状态与缓存策略；接口细节见 [protocol.md](protocol.md)，功能对照见 [features.md](features.md)。

## 1. 技术栈与工程形态

- 单 Activity + Jetpack Compose + Material 3；Navigation Compose 管理页面路由。
- 单 Gradle 模块 `:app`；Kotlin 2.2.20、AGP 8.13.2、Gradle 8.13、JDK 17。
- `minSdk 26`、`targetSdk 36`、`compileSdk 36`；`versionName = "1.3.8-android.2"`；调试包 `applicationIdSuffix = ".debug"`。
- 持久化：DataStore Preferences（设置 JSON 字符串）、Room（下载/收藏/历史/本地目录等）、应用私有文件（会话、日志、远端配置）、Keystore（密码）、磁盘图片缓存。
- 无 Hilt/KAPT，服务定位集中在 `di/AppGraph.kt`。

## 2. 启动流程

1. `JmApp`（`Application`）调用 `AppGraph.init(this)`：
   - 初始化 `JmAppContext`、`SupervisorJob() + Dispatchers.IO` 的应用作用域；
   - 创建 `SettingsRepository` 并异步读取 DataStore；`KeystoreSecret`、`JmCookieJar`、`SessionStore.load()`、`JmConfigRepository`；
   - 创建 `JmApiClient`、Room 数据库、各数据仓库、`ImageRepository`；
   - 创建 `AuthRepository`，把 `api.authRecovery = { auth.handleAuthRequired(it) }` 接上会话恢复回调；
   - 启动协程：`auth.initSession()`（无会话时自动登录；有会话时校验 token）、`auth.autoSignIfNeeded()`；
   - 启动缓存自动清理循环（启动一次 + 每 6 小时强制一次）。
2. `MainActivity.onCreate()`：`enableEdgeToEdge()`、请求通知权限；Compose 中等待 `settings.ready`，根据设置应用主题、主题色、字号/界面缩放、导入字体，并在自定义 `LocalImageLoader` 中创建 Coil 加载器（共享代理/DoH/IP 分流，磁盘缓存 256MB）。
3. `MainActivity.onResume()`：触发 `auth.validateSession()`（15 分钟节流），并在 Compose 中收集 `auth.events` 展示 Toast。
4. `AppNav` 根据 `Routes` 注册页面；`RootScreen` 承载底部 5 个 Tab（首页/探索/搜索/下载/我的）与系统返回键逻辑；`ScreenStates` 常驻各 Tab 的 ViewModel-like 状态对象。

## 3. 源码目录

```text
app/src/main/java/com/jmcomic/android/
├── JmApp.kt / MainActivity.kt       Application 与单 Activity
├── di/AppGraph.kt                   手工依赖注入
├── core/
│   ├── protocol/                    JmConstants、JmCrypto、JmException、JmLang
│   ├── parse/                       JmParser、JsonExt（容错 JSON/HTML 解析）
│   ├── net/                         JmApiClient、JmConfigRepository、SessionStore、
│   │                                JmCookieJar、DohDns、IpShunt、ProxyProvider、CoilClients
│   ├── image/                       ImageRepository、ImageDescrambler、ImageFormats
│   ├── storage/                     KeystoreSecret、StorageGateway（内部/SAF 读写）
│   └── util/                        AppLog、ForbidFilter、HtmlText
├── data/
│   ├── settings/                    AppSettings、SettingsSchema、SettingsRepository
│   ├── db/                          JmDatabase、Entities、Daos（Room）
│   └── repo/                        Auth/Catalog/Book/Comment/Favorite/History/Social/
│                                    Tasks/DownloadManager/LocalLibrary/Nas/Backup/Update 等
├── service/DownloadService.kt       下载前台服务
├── ui/                              Compose 页面（见 docs/README.md 对照表）
└── util/                            ConfigIniImporter、LocaleUtil
```

## 4. 设置与状态

- `AppSettings` 是一个大型不可变 data class，包含桌面端键名对应的全部字段（包含已移除功能的兼容字段，仅用于导入旧配置）。
- `SettingsSchema.items` 共 **85** 项：81 项桌面保留（其中 10 项是仅内部保存的 Info）、1 项 Android 专用（`LockOrientation` 屏蔽自动旋转）、3 项 Android 操作入口（`Backup`、`ClearCache`、`ImportDesktopConfig`）。键名与桌面一致，详见 [settings-mapping.md](settings-mapping.md)。
- `SettingsRepository` 把设置序列化为 JSON 字符串存入 DataStore；`update{}` 立即更新内存 `StateFlow` 并异步持久化；启动时 `start()` 读取，UI 可 `collectAsState`。
- 新增设置项需要同时修改 `AppSettings`、`SettingsSchema` 与测试中的数量期望（`SettingsSchemaTest`）。
- 屏蔽词由 `ForbidFilter` 在列表/搜索层过滤；分类/标签/标题开关分别对应 `IsForbidCategory/IsForbidTag/IsForbidTitle`。

## 5. 网络层与分流

- `JmConfigRepository` 读取内置常量与远端 `remote_config.json` 候选 API/图片域名；`JmApiClient` 生成 `token/tokenparam/version` 请求头、按 `JmApiSpec` 选择 GET/POST、附带 Bearer token（`withAuth`）。
- AES 解密、`ts±1` 容错与错误类型见 `core/protocol` 与 [protocol.md](protocol.md)。
- 分流：`ProxySelectIndex` / `ProxyImgSelectIndex` 选择线路；`HostApiDomain` / `HostImgDomain` 自定义域名；`IpShunt`/`IpShuntManager` 对解析出的候选 IP 做测速并以 DNS 固定；`DohDns` 提供 DoH；`ProxyProvider` 应用 HTTP/SOCKS5 代理。设置变更通过指纹触发 OkHttpClient 重建。
- 图片 URL 组装在 `JmImageUrls`；封面/头像走 Coil `CoilClients.buildImageLoader`，同样共享代理与 DNS 设置。
- 应用内所有页面使用协程 + `withContext(Dispatchers.IO)` 访问网络/数据库；`AppLog` 记录诊断日志到 `files/logs`。

## 6. 会话、自动登录与自动签到

- `SessionStore` 在内存与 `files/session.json` 保存 `StoredSession`（uid/昵称/等级/金币/token/photo/savedAt 等）；`session.state` 为 `StateFlow<StoredSession?>`，是“是否已登录”的唯一来源；页面通过 `AppGraph.auth.state.collectAsState()` 响应变化。
- 密码使用 `KeystoreSecret` 加密保存在 Android Keystore，不以明文进入会话文件；登录时 `SavePassword != 0 || AutoLogin != 0` 都会保存密码，以保证自动登录可用。
- 服务端 401/「請先登入會員」由 `JmApiClient` 抛 `JmException.LoginRequired`。带登录态的请求出错时，`execute()` 调用 `api.authRecovery`（即 `AuthRepository.handleAuthRequired`）：
  1. 若其它并发请求已完成重登（token 已变化）直接重试；
  2. 若 `AutoLogin != 0` 且保存了密码，则 `login()` 静默重登，成功后原请求在新 token 下重试一次；
  3. 否则清除失效会话：账号密码被拒时 `session.clear()` 并关闭自动登录；网络异常时 `clearSessionOnly()` 并保留加密密码/自动登录设置，供下次重试；两种不可恢复情况都会通过 `events` 发提示，UI 自动切为未登录。
- token 校验接口用 `/tags_favorite`（对失效 token 返回 401）。`/useredit`、`/daily`、`/notifications` 对失效 token 仍返回 200 空数据，不能作为校验依据。启动、回前台（15 分钟节流）和进入「我的」页会校验会话。
- 自动签到 `autoSignIfNeeded()`：受 `autoSignMutex` 保护；`AutoSign` 默认开启；按当天日期判断是否已处理（记录于 `shared_prefs/auto_sign.xml`）；登录成功、启动、回前台/进入「我的」触发；当天已签只记录日期，未签则调用 `sign()`，成功后提示。
- 登出 `serverLogout()` 调 `/logout` 后清理会话、账号、密码与自动登录开关。

## 7. 图片管线与阅读器

### 7.1 ImageRepository

- `loadPage(...)` 输入相对路径、`epsId`、`scrambleId`、`picName`、目标宽度、`memoryKey` 与 `useAnimation`。
- **内存 LRU**：`memory` 保存位图，上限为 `min(MemCacheSize MB, maxMemory/4)`；`animatedMemory` 保存动图原始字节，上限 48MB；key 包含 `targetWidth/64` 分桶。
- **磁盘缓存**：`cache/page_cache`，按请求路径 MD5 命名；阅读页请求总是先读盘、抓取后写入（不再依赖 `IsOpenDiskCache` 开关），读取时刷新 `lastModified` 实现 LRU。
- **自动清理**：应用启动 + 每 6 小时；`page_cache` 上限 `min(DiskCacheSize, 256MB)`、7 天未访问删除；每写入 10 次也会裁剪；Coil 封面缓存上限 256MB（自动 LRU）且清理 7 天旧文件；`files/logs` 保留 7 天。
- **解码/还原**：`ImageDescrambler.segmentCount` 按桌面端规则计算分块数（图片名不带扩展名），先还原分块再套 EXIF 方向再采样；支持 GIF/WebP/APNG（Android 9+ 动图播放，低版本首帧）。解码捕获 OOM。
- **动图**：`PageImage.Animated` 保留原始字节与宽高比；阅读器 `AnimatedPageContent` 用 `ImageDecoder.setTargetSize` + `SOFTWARE` allocator 解码为 `AnimatedImageDrawable`，同一 `PageImage` 只解码一次（`view.tag`），释放时停止动画并清空 drawable；单边 >12000px 退回首帧采样位图。

### 7.2 ReaderScreenState 与加载调度

- `images: SnapshotStateMap<Int, PageImage>` 保存当前章节加载结果；`loadingPages`/`failedPages`/`retryCounts` 支持占位与重试；`placeholderRatio` 记录最近真实页宽高比用于占位高度。
- **串行 worker**：所有请求进入单队列，`loadEps`/`requestWindow` 跨协程代次（`generation`）防旧结果覆盖新章节；队列按当前页最优先、向后升序预取、再向前回看的顺序追加；快速滑动时丢弃窗口外待加载项；失败自动重试 2 次（0.3s/1.2s），仍失败显示长按重试占位。
- **预取窗口**：向后预取 `PicturePrefetchCount`（默认 5），向前至少 `max(PicturePrefetchFrontCount, 6)` 页；仅在当前章范围内。
- **有界保留（`pruneRetained`）**：
  - 静态页：当前 ±4 页必留；距离 ≤24 页且在 96MB 位图字节预算内尽量保留（按离当前页由近到远）；
  - 动图：当前 ±2 页必留；距离 ≤12 页且在 144MB 原始字节预算内尽量保留；
  - 超出预算的页面从 `images` 移除，内存 LRU / 本地磁盘缓存兜底；倒回时优先命中内存缓存，再走磁盘读取，不重新下载。
  - 该策略用于解决 121 页、每页约 10MB 的 GIF 章节滚到底时 Java 堆达到 512MB OOM 闪退的问题。
- **缩放/滚动**：`ZoomableReaderBox` 对上下滚动、左右/右左滚动、等宽模式统一做 1~4 倍整页缩放与平移；左右翻页/双页保留单页/跨页缩放。`ReaderProgressSlider` 为自绘 8dp 轨道 + 约 5.8dp 圆形滑块（触摸热区 32dp）。
- **UI**：顶栏返回/标题/章节；底栏标题、进度、条件显示的上一章/下一章、滑块与 章节/阅读设置/保存/信息/全屏 操作；`ModeSheet` 双 Tab（阅读/线路分流）；`ChapterSheet` 整行章节列表；全屏时隐藏系统栏，非全屏加 `statusBarsPadding().navigationBarsPadding()`，退出阅读页时 `DisposableEffect.onDispose` 恢复 `systemBars`。
- 其他阅读模式（左右翻页/双页等）由同一 `ReaderScreenState` 的 `pages`/`PageImageBox` 共用；本地/离线章节走 `local`/`offline` 分支，不访问网络。

## 8. 下载、本地与网络存储

- `DownloadManager` 将任务与进度写入 Room；`DownloadService` 为前台服务（通知栏显示进度、支持全部暂停/继续），下载完成后按设置转换格式并落盘到选择目录。
- `LocalLibraryRepository` 通过 SAF 目录/ZIP/CBZ 导入本地漫画，`LocalFavoriteRepository` 保存本地收藏；阅读器对本地章节复用同一套模式，但跳过分流与在线接口。
- `NasRepository` 支持 WebDAV/SMB/SMBv3/本地目标、zip/cbz 打包与 ComicInfo.xml 写入；当前为“立即执行并记录”，没有桌面端的多任务队列/断点续传。
- `BackupRepository` 与 `ConfigIniImporter` 负责 zip 备份恢复及桌面 `config.ini` 导入；`SettingsRepository.exportJson/importJson` 供设置迁移使用。

## 9. 线程、生命周期与安全约定

- 应用级协程作用域为 `SupervisorJob() + Dispatchers.IO`（`AppGraph.scope`）；单页内异步操作使用 `rememberCoroutineScope()`；Room 操作挂起执行。
- Activity 声明 `configChanges`，旋转不重建；`LockOrientation` 开启时固定竖屏。
- AndroidManifest 权限：网络、网络状态、通知（Android 13+ 运行时申请）、前台数据同步服务、Wake Lock；下载服务使用 `foregroundServiceType="dataSync"`。
- 敏感信息：密码仅存 Keystore 加密值 + 会话内存；`files/session.json` 保存 token（应用私有目录，未额外加密）；Git 仓库禁止提交 `local.properties`、签名文件、`*.keystore`、真实账号/令牌、构建产物。
- 本地缓存自动清理只影响缓存/日志，不删除已下载漫画、本地收藏或数据库。

## 10. 扩展指引

- 新接口：在 `JmApiClient` 约定 `JmApiSpec` path/params，在 `JmParser` 解析，在对应 `data/repo/*` 封装；注意服务端可能返回空 body、HTML/明文 JSON 或 401 登录失效。
- 新页面：在 `Routes.kt` 注册路由、`AppNav.kt` 绑定 Composable、`RootScreen`/`MineScreen` 加入口；跨返回保留的状态放 `ScreenStates` 或 repo。
- 新设置：同时加入 `AppSettings`、`SettingsSchema`、`SettingsSchemaTest` 数量断言；桌面键名对齐以保证 `config.ini` 兼容。
- UI 组件优先复用 `ui/common`（TopBar、PagedLoader、RefreshableBox、Skeleton、Images、Components），字体/颜色通过 `MaterialTheme`。
