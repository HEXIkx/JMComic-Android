# 桌面端设置 → Android 映射

桌面端 `src/config/setting.py` 共 108 项。Android 端处理：

- 移除 23 项图片超分相关设置；
- 移除 4 项自动阅读设置（`ScrollSpeed`、`ScrollInitSpeed`、`ScrollTime`、`TurnSpeed`）；
- 新增 1 项 Android 专用设置 `LockOrientation`（屏蔽自动旋转）；
- 新增 3 项 Android 操作入口：`Backup`（配置备份）、`ClearCache`（清理缓存）、`ImportDesktopConfig`（导入桌面版配置）。

因此 `SettingsSchema.items` 共 **85** 项 = 81 项桌面保留（其中 10 项为仅内部保存的 Info 行）+ 1 项 Android 专用（`LockOrientation`）+ 3 项 Android 操作入口（`Backup`、`ClearCache`、`ImportDesktopConfig`）。设置页共显示 **85** 行：75 行可编辑/可操作 + 10 项内部 Info 行。`SettingsSchema` 初始化时校验数量与键唯一性，`SettingsSchemaTest` 校验 85 项数量与默认值。桌面键名尽量保持一致，保证备份/`config.ini` 导入兼容。

> 自动阅读 4 项与超分 23 项已从设置页删除；`AppSettings` 中旧字段部分保留以兼容桌面配置导入，但界面不再提供。阅读页缓存始终落盘，不依赖 `IsOpenDiskCache` 开关；上限/清理规则见 [architecture.md](architecture.md)。

## 已移除：图片超分（23 项）

`SelectEncodeGpu`, `Waifu2xCpuCore`, `Waifu2xTileSize`, `ProcThreadNum`,
`CoverIsOpenWaifu`, `CoverMaxNum`, `CoverLookModelName`, `CoverLookScale`,
`IsOpenWaifu`, `LookMaxNum`, `LookModelName`, `LookScale`,
`DownloadAuto`, `DownloadModelName`, `DownloadScale`, `PreDownWaifu2x`,
`BatchSrImportDir`, `BatchSrExportDir`, `BatchSrState`, `BatchSrFmt`,
`BatchSrModelName`, `BatchSrScale`, `IsSkipPic`。

## 已移除：自动阅读（4 项）

`ScrollSpeed`（自动滚动速度）、`ScrollInitSpeed`（自动滚动初始速度）、
`ScrollTime`（滚动间隔）、`TurnSpeed`（自动翻页速度）。

## 可见设置行（75 项，按设置页分组顺序）

| 键 | 设置页标题 | 分组 | Android 说明 |
| --- | --- | --- | --- |
| `IsUpdate` | 启动时检查更新 | 通用 |  |
| `Language` | 语言 | 通用 |  |
| `ThemeIndex` | 主题 | 通用 |  |
| `ThemeColorIndex` | 主题颜色 | 通用 |  |
| `LogIndex` | 日志等级 | 通用 | 控制文件日志等级（当前主要记录网络错误） |
| `LogDirPath` | 日志目录 | 通用 | Android 固定写应用私有目录；点击查看日志目录 |
| `IsNotShowCloseTip` | 退出时不再提示 | 通用 |  |
| `ShowCloseType` | 返回键行为 | 通用 | 桌面关闭窗口行为；Android 映射为返回键行为并保留值 |
| `CoverSize` | 封面显示大小 | 外观与字体 |  |
| `TitleLine` | 标题显示行数 | 外观与字体 |  |
| `NotCategoryShow` | 显示分类 | 外观与字体 |  |
| `CategorySize` | 分类封面大小 | 外观与字体 |  |
| `IsUseScaleFactor` | 自定义界面缩放 | 外观与字体 |  |
| `ScaleFactor` | 界面缩放比例 | 外观与字体 |  |
| `IsUseTitleBar` | 显示顶部栏 | 外观与字体 | 手机端映射为是否显示应用顶栏（保留默认值） |
| `LockOrientation` | 屏蔽自动旋转 | 外观与字体 | Android 专用：开启后固定竖屏（屏蔽自动旋转） |
| `FontName` | 字体 | 外观与字体 | 通过字体选择器导入字体文件并全局生效 |
| `FontSize` | 字体大小 | 外观与字体 |  |
| `FontStyle` | 字体粗细 | 外观与字体 |  |
| `ProxySelectIndex` | API 分流 | 网络与分流 |  |
| `ProxyImgSelectIndex` | 图片分流 | 网络与分流 |  |
| `HostApiDomain` | 自定义 API 域名 | 网络与分流 |  |
| `HostImgDomain` | 自定义图片域名 | 网络与分流 |  |
| `EnableDoh` | 启用 DOH（DNS-over-HTTPS） | 网络与分流 |  |
| `DohAddress` | DOH 地址 | 网络与分流 |  |
| `EnableEch` | 启用 ECH（Encrypted Client Hello） | 网络与分流 | Android 不支持 ECH，保留值不生效 |
| `EchProxyIndex` | ECH 代理 | 网络与分流 |  |
| `IsOpenHTTP3` | 启用 HTTP3（UDP） | 网络与分流 | Android 不支持 HTTP/3，保留值不生效 |
| `ApiTimeOut` | API 超时时间 | 网络与分流 |  |
| `ImgTimeOut` | 图片超时时间 | 网络与分流 |  |
| `RegisterProsyIndex` | 注册分流 | 网络与分流 |  |
| `PreferCDNIP` | 优选 CDN IP | 网络与分流 |  |
| `PreferCDNList` | 优选 CDN IP 列表 | 网络与分流 |  |
| `PreferCDNIPImg` | 图片优选 CDN IP | 网络与分流 |  |
| `IsHttpProxy` | 代理类型 | 代理 |  |
| `HttpProxy` | HTTP 代理地址 | 代理 |  |
| `Sock5Proxy` | Sock5 代理地址 | 代理 |  |
| `IsUseHttps` | 使用 HTTPS | 代理 | 保留用于兼容；实际协议由域名/线路决定 |
| `SavePath` | 下载保存目录 | 下载与缓存 | 通过 SAF 选择下载保存目录 |
| `SaveNameType` | 保存目录命名 | 下载与缓存 |  |
| `MultiNum` | 下载并发数 | 下载与缓存 |  |
| `IsOpenMemCache` | 内存缓存 | 下载与缓存 |  |
| `MemCacheSize` | 内存缓存上限 | 下载与缓存 |  |
| `IsOpenDiskCache` | 磁盘缓存 | 下载与缓存 | 阅读页 `cache/page_cache` 始终启用；此项保留用于兼容桌面，当前不控制阅读页缓存开关 |
| `DiskCacheSize` | 磁盘缓存上限 | 下载与缓存 | 阅读页实际上限取本值与 256MB 的较小值；另按 7 天未访问清理 |
| `DiskCacheDay` | 缓存保留天数 | 下载与缓存 | 用于缓存兼容；自动清理对阅读页按 7 天未访问执行 |
| `DownloadConvertFmt` | 图片格式转换 | 下载与缓存 | 点击管理下载图片格式转换规则 |
| `IsReDownload` | 失败后自动重试 | 下载与缓存 |  |
| `ClearCache` | 清理图片缓存 | 下载与缓存 | Android 新增操作：清理 `page_cache` + `image_cache` 与内存图片 LRU |
| `LookReadMode` | 翻页模式 | 看图 |  |
| `LookReadFull` | 全屏阅读 | 看图 |  |
| `IsOpenReadAnime` | 播放动图 | 看图 | 播放 GIF/动图（Android 9+；低版本首帧） |
| `PicturePrefetchFrontCount` | 向前预取图片数 | 看图 | 向前预取下限为 max(本值, 6) 页 |
| `PicturePrefetchCount` | 向后预取图片数 | 看图 |  |
| `CrossChapterPrefetch` | 跨章节预取 | 看图 | 保留用于兼容；当前不跨章节预取 |
| `PrefetchWholeChapter` | 预取整章 | 看图 | 与跨章节预取等桌面选项保留用于兼容；当前主要通过串行队列和窗口预取 |
| `PictureShowFrontCount` | 驻留前页数 | 看图 | 为兼容桌面保留；当前由有界内存策略控制 |
| `PictureShowCount` | 驻留后页数 | 看图 | 为兼容桌面保留；当前由有界内存策略控制 |
| `IsOpenOpenGL` | OpenGL 加速 | 看图 | 桌面 OpenGL 渲染选项；Android 不适用，仅保留值 |
| `IsGrabGesture` | 触控优化 | 看图 | 桌面触控手势选项；Android 为原生手势，仅保留值 |
| `AutoLogin` | 自动登录 | 其他 | 开启后启动无会话时自动登录；token 失效时保存的密码用于静默重登（`SavePassword` 也会随之保存） |
| `SavePassword` | 保存密码 | 其他 | 密码以 Android Keystore 加密保存；开启自动登录时自动保存 |
| `AutoSign` | 自动签到 | 其他 | 默认开启；启动/登录成功/回前台时检查当天签到，每天最多一次 |
| `ChatSendAction` | 评论发送方式 | 其他 |  |
| `IsPreUpdate` | 预更新通道 | 其他 |  |
| `UerAgent` | 自定义 User-Agent | 其他 | 留空使用内置 UA；填写后覆盖应用 API 请求 UA |
| `IsShowCmd` | 显示调试控制台 | 其他 | 桌面调试控制台，Android 不显示，仅保留值 |
| `ForbidWords` | 屏蔽词 | 其他 | 点击管理屏蔽词列表 |
| `IsForbidCategory` | 按分类屏蔽 | 其他 |  |
| `IsForbidTag` | 按标签屏蔽 | 其他 |  |
| `IsForbidTitle` | 按标题屏蔽 | 其他 |  |
| `UserId` | 登录账号 | 其他 |  |
| `Password` | 保存的密码 | 其他 |  |
| `Backup` | 配置备份 | 备份与迁移 | Android 新增操作：打开备份/恢复页 |
| `ImportDesktopConfig` | 导入桌面版配置 | 备份与迁移 | Android 新增操作：导入桌面版 `config.ini` |

## 内部状态 Info 行（10 项，不提供界面编辑）

这些项来自桌面端设置，用于备份/恢复与配置导入兼容，设置页以说明行展示：

| 键 | 分组 | 说明 |
| --- | --- | --- |
| `IsInitSave` | 高级/内部 | 首次初始化标记，仅内部保存 |
| `ScreenIndex` | 高级/内部 | 桌面窗口位置，Android 不使用，仅保留值 |
| `ApiVersion` | 高级/内部 | 接口版本选择，Android 固定用最新接口，仅保留值 |
| `LastProxyResult` | 高级/内部 | 上次代理测速结果缓存 |
| `LastIpResult` | 高级/内部 | 上次 IP 测速结果缓存 |
| `ProxyIpCountry` | 高级/内部 | 上次代理节点国家信息 |
| `EchConfig` | 高级/内部 | ECH 配置缓存（Android 不生效） |
| `IsLoginProxy` | 高级/内部 | 登录是否走代理的缓存值 |
| `GlobalConfig` | 高级/内部 | 远端域名配置缓存 |
| `AddForbidWords` | 高级/内部 | 额外屏蔽词缓存 |

## 桌面端内部状态（不作为 Android 用户选项）

`BestCfIpLastList`, `ProxyIpLastList`, `ProxyIpValue` 是桌面端测速结果缓存，Android 端不持久化这三项；`LastProxyResult`, `LastIpResult` 等以内部设置保留以兼容配置导入。

## 相关实现

- 模型：`app/src/main/java/com/jmcomic/android/data/settings/AppSettings.kt`
- 目录/校验：`SettingsSchema.kt`（`SettingsSchema.items`，85 项）
- 持久化：`SettingsRepository.kt`（DataStore + JSON）
- 单元测试：`app/src/test/java/com/jmcomic/android/data/SettingsSchemaTest.kt`
- 导入：`util/ConfigIniImporter.kt`；备份：`data/repo/BackupRepository.kt`
