package com.jmcomic.android.data.settings

enum class SettingsGroup(val title: String) {
    General("通用"),
    Appearance("外观与字体"),
    Network("网络与分流"),
    Proxy("代理"),
    Download("下载与缓存"),
    Reader("看图"),
    Other("其他"),
    Advanced("高级/内部"),
    Backup("备份与迁移"),
}

sealed interface SettingControl {
    data class Toggle(val onText: String = "开", val offText: String = "关") : SettingControl
    data class Choice(val options: List<SettingChoice>) : SettingControl
    data class Slider(val min: Int, val max: Int, val step: Int = 1, val unit: String = "") : SettingControl
    data class Text(val placeholder: String = "", val numeric: Boolean = false, val multiline: Boolean = false) : SettingControl
    data class Action(val action: SettingAction) : SettingControl
    data class Info(val text: String = "") : SettingControl
}

enum class SettingAction {
    ChooseSaveDir,
    OpenLogDir,
    ClearCache,
    ImportFont,
    ManageConvertRules,
    ManageForbidWords,
    OpenBackup,
    ImportDesktopConfig,
}

data class SettingChoice(val label: String, val value: Int)

data class SettingItem(
    val key: String,
    val group: SettingsGroup,
    val title: String,
    val description: String = "",
    val control: SettingControl,
    val get: (AppSettings) -> Any,
    val set: (AppSettings, Any) -> AppSettings,
    val enabled: Boolean = true,
    val note: String = "",
)

private fun Any.asInt(): Int = when (this) {
    is Int -> this
    is Long -> toInt()
    is Boolean -> if (this) 1 else 0
    is String -> toIntOrNull() ?: 0
    else -> 0
}

private fun Any.asString(): String = when (this) {
    is String -> this
    else -> toString()
}

private val readModeOptions = listOf(
    SettingChoice("上下滚动", 0),
    SettingChoice("默认（左右）", 1),
    SettingChoice("左右双页", 2),
    SettingChoice("右左双页", 3),
    SettingChoice("左右滚动", 4),
    SettingChoice("右左滚动", 5),
    SettingChoice("等宽模式", 6),
)

private val languageOptions = listOf(
    SettingChoice("跟随系统", 0),
    SettingChoice("简体中文", 1),
    SettingChoice("繁體中文", 2),
    SettingChoice("English", 3),
)

private val themeOptions = listOf(
    SettingChoice("跟随系统", 0),
    SettingChoice("浅色", 1),
    SettingChoice("深色", 2),
)

/**
 * 设置目录。桌面端 108 项去掉 23 项超分相关后保留 85 项用户选项，另加 3 个 Android 操作入口（打开备份/清缓存/导入桌面配置），共 88 行。
 * 键名不可改名：备份/导入与文档依赖它。
 */
object SettingsSchema {

    val items: List<SettingItem> = buildList {
        // ---------------- 通用 ----------------
        add(
            SettingItem(
                "IsUpdate", SettingsGroup.General, "启动时检查更新",
                control = SettingControl.Toggle(),
                get = { it.IsUpdate }, set = { s, v -> s.copy(IsUpdate = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "Language", SettingsGroup.General, "语言",
                control = SettingControl.Choice(languageOptions),
                get = { it.Language }, set = { s, v -> s.copy(Language = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ThemeIndex", SettingsGroup.General, "主题",
                control = SettingControl.Choice(themeOptions),
                get = { it.ThemeIndex }, set = { s, v -> s.copy(ThemeIndex = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ThemeColorIndex", SettingsGroup.General, "主题颜色",
                control = SettingControl.Choice(listOf(SettingChoice("橙色", 0), SettingChoice("粉色", 1))),
                get = { it.ThemeColorIndex }, set = { s, v -> s.copy(ThemeColorIndex = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "LogIndex", SettingsGroup.General, "日志等级",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("Warn", 0),
                        SettingChoice("Info", 1),
                        SettingChoice("Debug", 2),
                    )
                ),
                get = { it.LogIndex }, set = { s, v -> s.copy(LogIndex = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "LogDirPath", SettingsGroup.General, "日志目录",
                description = "查看或导出应用日志，便于反馈问题",
                control = SettingControl.Action(SettingAction.OpenLogDir),
                get = { it.LogDirPath }, set = { s, v -> s.copy(LogDirPath = v.asString()) },
            )
        )
        add(
            SettingItem(
                "IsNotShowCloseTip", SettingsGroup.General, "退出时不再提示",
                control = SettingControl.Toggle(),
                get = { it.IsNotShowCloseTip }, set = { s, v -> s.copy(IsNotShowCloseTip = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ShowCloseType", SettingsGroup.General, "返回键行为",
                description = "退出应用，或退到后台继续下载",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("退出应用", 0),
                        SettingChoice("退到后台继续下载", 1),
                    )
                ),
                get = { it.ShowCloseType }, set = { s, v -> s.copy(ShowCloseType = v.asInt()) },
            )
        )

        // ---------------- 外观与字体 ----------------
        add(
            SettingItem(
                "CoverSize", SettingsGroup.Appearance, "封面显示大小",
                control = SettingControl.Slider(60, 150, 5, "%"),
                get = { it.CoverSize }, set = { s, v -> s.copy(CoverSize = v.asInt().coerceIn(60, 150)) },
            )
        )
        add(
            SettingItem(
                "TitleLine", SettingsGroup.Appearance, "标题显示行数",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("不显示", 0),
                        SettingChoice("1 行", 1),
                        SettingChoice("2 行", 2),
                        SettingChoice("3 行", 3),
                        SettingChoice("全部", 4),
                    )
                ),
                get = { it.TitleLine }, set = { s, v -> s.copy(TitleLine = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "NotCategoryShow", SettingsGroup.Appearance, "显示分类",
                control = SettingControl.Toggle(),
                get = { it.NotCategoryShow }, set = { s, v -> s.copy(NotCategoryShow = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "CategorySize", SettingsGroup.Appearance, "分类封面大小",
                control = SettingControl.Slider(60, 120, 5, "%"),
                get = { it.CategorySize }, set = { s, v -> s.copy(CategorySize = v.asInt().coerceIn(60, 120)) },
            )
        )
        add(
            SettingItem(
                "IsUseScaleFactor", SettingsGroup.Appearance, "自定义界面缩放",
                control = SettingControl.Toggle(),
                get = { it.IsUseScaleFactor }, set = { s, v -> s.copy(IsUseScaleFactor = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ScaleFactor", SettingsGroup.Appearance, "界面缩放比例",
                control = SettingControl.Slider(85, 130, 5, "%"),
                get = { it.ScaleFactor }, set = { s, v -> s.copy(ScaleFactor = v.asInt().coerceIn(85, 130)) },
            )
        )
        add(
            SettingItem(
                "IsUseTitleBar", SettingsGroup.Appearance, "显示顶部栏",
                control = SettingControl.Toggle(),
                get = { it.IsUseTitleBar }, set = { s, v -> s.copy(IsUseTitleBar = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "LockOrientation", SettingsGroup.Appearance, "屏蔽自动旋转",
                description = "开启后固定竖屏，不随设备旋转",
                control = SettingControl.Toggle(),
                get = { it.LockOrientation }, set = { s, v -> s.copy(LockOrientation = v.asInt().coerceIn(0, 1)) },
            )
        )
        add(
            SettingItem(
                "FontName", SettingsGroup.Appearance, "字体",
                description = "可导入 TTF/OTF 字体文件；留空使用系统字体",
                control = SettingControl.Action(SettingAction.ImportFont),
                get = { it.FontName }, set = { s, v -> s.copy(FontName = v.asString()) },
            )
        )
        add(
            SettingItem(
                "FontSize", SettingsGroup.Appearance, "字体大小",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("默认", 0),
                        SettingChoice("12", 12),
                        SettingChoice("14", 14),
                        SettingChoice("16", 16),
                        SettingChoice("18", 18),
                        SettingChoice("20", 20),
                        SettingChoice("24", 24),
                        SettingChoice("28", 28),
                        SettingChoice("30", 30),
                    )
                ),
                get = { it.FontSize.toIntOrNull() ?: 0 },
                set = { s, v -> s.copy(FontSize = v.asInt().let { if (it == 0) "" else it.toString() }) },
            )
        )
        add(
            SettingItem(
                "FontStyle", SettingsGroup.Appearance, "字体粗细",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("默认", 0),
                        SettingChoice("高亮", 1),
                        SettingChoice("正常", 2),
                        SettingChoice("半粗体", 3),
                        SettingChoice("粗体", 4),
                        SettingChoice("黑体", 5),
                    )
                ),
                get = { it.FontStyle }, set = { s, v -> s.copy(FontStyle = v.asInt()) },
            )
        )

        // ---------------- 网络与分流 ----------------
        add(
            SettingItem(
                "ProxySelectIndex", SettingsGroup.Network, "API 分流",
                description = "分流 1-4 / CDN 分流 / US 反代 / 自定义域名",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("分流 1", 1),
                        SettingChoice("分流 2", 2),
                        SettingChoice("分流 3", 3),
                        SettingChoice("分流 4", 4),
                        SettingChoice("CDN 分流", 5),
                        SettingChoice("US 反代", 6),
                        SettingChoice("自定义域名", 7),
                    )
                ),
                get = { it.ProxySelectIndex }, set = { s, v -> s.copy(ProxySelectIndex = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ProxyImgSelectIndex", SettingsGroup.Network, "图片分流",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("分流 1", 1),
                        SettingChoice("分流 2", 2),
                        SettingChoice("分流 3", 3),
                        SettingChoice("分流 4", 4),
                        SettingChoice("CDN 分流", 5),
                        SettingChoice("US 反代", 6),
                        SettingChoice("自定义域名", 7),
                    )
                ),
                get = { it.ProxyImgSelectIndex }, set = { s, v -> s.copy(ProxyImgSelectIndex = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "HostApiDomain", SettingsGroup.Network, "自定义 API 域名",
                description = "仅“自定义域名”分流生效，例如 www.cdnutc.me",
                control = SettingControl.Text("www.cdnutc.me"),
                get = { it.HostApiDomain }, set = { s, v -> s.copy(HostApiDomain = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "HostImgDomain", SettingsGroup.Network, "自定义图片域名",
                control = SettingControl.Text("cdn-msp.jmapinodeudzn.net"),
                get = { it.HostImgDomain }, set = { s, v -> s.copy(HostImgDomain = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "EnableDoh", SettingsGroup.Network, "启用 DOH（DNS-over-HTTPS）",
                control = SettingControl.Toggle(),
                get = { it.EnableDoh }, set = { s, v -> s.copy(EnableDoh = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "DohAddress", SettingsGroup.Network, "DOH 地址",
                control = SettingControl.Text("https://parse.jpacg.cc/parse"),
                get = { it.DohAddress }, set = { s, v -> s.copy(DohAddress = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "EnableEch", SettingsGroup.Network, "启用 ECH（Encrypted Client Hello）",
                description = "Android 网络栈不支持 ECH，此项仅保留记录",
                control = SettingControl.Toggle(),
                get = { it.EnableEch }, set = { s, v -> s.copy(EnableEch = v.asInt()) },
                enabled = false, note = "当前平台不支持",
            )
        )
        add(
            SettingItem(
                "EchProxyIndex", SettingsGroup.Network, "ECH 代理",
                description = "仅桌面端有效",
                control = SettingControl.Choice(
                    listOf(SettingChoice("自动", 0), SettingChoice("开启", 1), SettingChoice("关闭", 2))
                ),
                get = { it.EchProxyIndex }, set = { s, v -> s.copy(EchProxyIndex = v.asInt()) },
                enabled = false, note = "当前平台不支持",
            )
        )
        add(
            SettingItem(
                "IsOpenHTTP3", SettingsGroup.Network, "启用 HTTP3（UDP）",
                description = "Android 网络栈不支持 HTTP/3，此项仅保留记录",
                control = SettingControl.Toggle(),
                get = { it.IsOpenHTTP3 }, set = { s, v -> s.copy(IsOpenHTTP3 = v.asInt()) },
                enabled = false, note = "当前平台不支持",
            )
        )
        add(
            SettingItem(
                "ApiTimeOut", SettingsGroup.Network, "API 超时时间",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("2 秒", 0),
                        SettingChoice("5 秒", 1),
                        SettingChoice("7 秒", 2),
                        SettingChoice("10 秒", 3),
                    )
                ),
                get = { it.ApiTimeOut }, set = { s, v -> s.copy(ApiTimeOut = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ImgTimeOut", SettingsGroup.Network, "图片超时时间",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("2 秒", 0),
                        SettingChoice("5 秒", 1),
                        SettingChoice("7 秒", 2),
                        SettingChoice("10 秒", 3),
                        SettingChoice("15 秒", 4),
                    )
                ),
                get = { it.ImgTimeOut }, set = { s, v -> s.copy(ImgTimeOut = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "RegisterProsyIndex", SettingsGroup.Network, "注册分流",
                control = SettingControl.Slider(1, 7),
                get = { it.RegisterProsyIndex }, set = { s, v -> s.copy(RegisterProsyIndex = v.asInt().coerceIn(1, 7)) },
            )
        )
        add(
            SettingItem(
                "PreferCDNIP", SettingsGroup.Network, "优选 CDN IP",
                description = "留空则使用 DNS 解析结果",
                control = SettingControl.Text("104.18.227.172"),
                get = { it.PreferCDNIP }, set = { s, v -> s.copy(PreferCDNIP = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "PreferCDNList", SettingsGroup.Network, "优选 CDN IP 列表",
                control = SettingControl.Text("逗号分隔", multiline = true),
                get = { it.PreferCDNList }, set = { s, v -> s.copy(PreferCDNList = v.asString()) },
            )
        )
        add(
            SettingItem(
                "PreferCDNIPImg", SettingsGroup.Network, "图片优选 CDN IP",
                control = SettingControl.Text("104.18.227.172"),
                get = { it.PreferCDNIPImg }, set = { s, v -> s.copy(PreferCDNIPImg = v.asString().trim()) },
            )
        )

        // ---------------- 代理 ----------------
        add(
            SettingItem(
                "IsHttpProxy", SettingsGroup.Proxy, "代理类型",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("无代理", 0),
                        SettingChoice("HTTP 代理", 1),
                        SettingChoice("Sock5 代理", 2),
                        SettingChoice("使用系统代理", 3),
                    )
                ),
                get = { it.IsHttpProxy }, set = { s, v -> s.copy(IsHttpProxy = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "HttpProxy", SettingsGroup.Proxy, "HTTP 代理地址",
                description = "例如 http://127.0.0.1:10809",
                control = SettingControl.Text("http://127.0.0.1:10809"),
                get = { it.HttpProxy }, set = { s, v -> s.copy(HttpProxy = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "Sock5Proxy", SettingsGroup.Proxy, "Sock5 代理地址",
                description = "例如 socks5://127.0.0.1:10808",
                control = SettingControl.Text("socks5://127.0.0.1:10808"),
                get = { it.Sock5Proxy }, set = { s, v -> s.copy(Sock5Proxy = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "IsUseHttps", SettingsGroup.Proxy, "使用 HTTPS",
                description = "接口与图片均为 HTTPS，此项仅保留记录",
                control = SettingControl.Toggle(),
                get = { it.IsUseHttps }, set = { s, v -> s.copy(IsUseHttps = v.asInt()) },
                enabled = false, note = "固定开启",
            )
        )

        // ---------------- 下载与缓存 ----------------
        add(
            SettingItem(
                "SavePath", SettingsGroup.Download, "下载保存目录",
                description = "选择后下载文件保存到该目录；未选择时使用应用私有目录",
                control = SettingControl.Action(SettingAction.ChooseSaveDir),
                get = { it.SavePath }, set = { s, v -> s.copy(SavePath = v.asString()) },
            )
        )
        add(
            SettingItem(
                "SaveNameType", SettingsGroup.Download, "保存目录命名",
                control = SettingControl.Choice(
                    listOf(
                        SettingChoice("作品名（默认）", 0),
                        SettingChoice("[作者名]作品名", 1),
                        SettingChoice("作者名单独目录", 2),
                    )
                ),
                get = { it.SaveNameType }, set = { s, v -> s.copy(SaveNameType = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "MultiNum", SettingsGroup.Download, "下载并发数",
                description = "同时下载的漫画数量（每本内部顺序下载）",
                control = SettingControl.Slider(1, 16, 1),
                get = { it.MultiNum }, set = { s, v -> s.copy(MultiNum = v.asInt().coerceIn(1, 16)) },
            )
        )
        add(
            SettingItem(
                "IsOpenMemCache", SettingsGroup.Download, "内存缓存",
                control = SettingControl.Toggle(),
                get = { it.IsOpenMemCache }, set = { s, v -> s.copy(IsOpenMemCache = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "MemCacheSize", SettingsGroup.Download, "内存缓存上限",
                description = "实际生效值不超过可用堆内存的四分之一",
                control = SettingControl.Slider(32, 512, 32, "MB"),
                get = { it.MemCacheSize }, set = { s, v -> s.copy(MemCacheSize = v.asInt().coerceIn(32, 512)) },
            )
        )
        add(
            SettingItem(
                "IsOpenDiskCache", SettingsGroup.Download, "磁盘缓存",
                control = SettingControl.Toggle(),
                get = { it.IsOpenDiskCache }, set = { s, v -> s.copy(IsOpenDiskCache = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "DiskCacheSize", SettingsGroup.Download, "磁盘缓存上限",
                control = SettingControl.Slider(256, 20480, 256, "MB"),
                get = { it.DiskCacheSize }, set = { s, v -> s.copy(DiskCacheSize = v.asInt().coerceIn(256, 20480)) },
            )
        )
        add(
            SettingItem(
                "DiskCacheDay", SettingsGroup.Download, "缓存保留天数",
                control = SettingControl.Slider(1, 365, 1, "天"),
                get = { it.DiskCacheDay }, set = { s, v -> s.copy(DiskCacheDay = v.asInt().coerceIn(1, 365)) },
            )
        )
        add(
            SettingItem(
                "DownloadConvertFmt", SettingsGroup.Download, "图片格式转换",
                description = "下载时按规则把图片转换为指定格式",
                control = SettingControl.Action(SettingAction.ManageConvertRules),
                get = { it.DownloadConvertFmt }, set = { s, v -> s.copy(DownloadConvertFmt = v.asString()) },
            )
        )
        add(
            SettingItem(
                "IsReDownload", SettingsGroup.Download, "失败后自动重试",
                control = SettingControl.Toggle(),
                get = { it.IsReDownload }, set = { s, v -> s.copy(IsReDownload = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ClearCache", SettingsGroup.Download, "清理图片缓存",
                description = "清除阅读器磁盘缓存（不影响已下载文件）",
                control = SettingControl.Action(SettingAction.ClearCache),
                get = { "" }, set = { s, _ -> s },
            )
        )

        // ---------------- 看图 ----------------
        add(
            SettingItem(
                "LookReadMode", SettingsGroup.Reader, "翻页模式",
                control = SettingControl.Choice(readModeOptions),
                get = { it.LookReadMode }, set = { s, v -> s.copy(LookReadMode = v.asInt().coerceIn(0, 6)) },
            )
        )
        add(
            SettingItem(
                "LookReadFull", SettingsGroup.Reader, "全屏阅读",
                control = SettingControl.Toggle(),
                get = { it.LookReadFull }, set = { s, v -> s.copy(LookReadFull = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "IsOpenReadAnime", SettingsGroup.Reader, "播放动图",
                description = "GIF/动态 WebP 是否自动播放",
                control = SettingControl.Toggle(),
                get = { it.IsOpenReadAnime }, set = { s, v -> s.copy(IsOpenReadAnime = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "PicturePrefetchFrontCount", SettingsGroup.Reader, "向前预取图片数",
                control = SettingControl.Slider(0, 10, 1),
                get = { it.PicturePrefetchFrontCount }, set = { s, v -> s.copy(PicturePrefetchFrontCount = v.asInt().coerceIn(0, 10)) },
            )
        )
        add(
            SettingItem(
                "PicturePrefetchCount", SettingsGroup.Reader, "向后预取图片数",
                control = SettingControl.Slider(0, 20, 1),
                get = { it.PicturePrefetchCount }, set = { s, v -> s.copy(PicturePrefetchCount = v.asInt().coerceIn(0, 20)) },
            )
        )
        add(
            SettingItem(
                "CrossChapterPrefetch", SettingsGroup.Reader, "跨章节预取",
                control = SettingControl.Toggle(),
                get = { it.CrossChapterPrefetch }, set = { s, v -> s.copy(CrossChapterPrefetch = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "PrefetchWholeChapter", SettingsGroup.Reader, "预取整章",
                description = "忽略预取数量限制，预取当前页之后直到章节末尾",
                control = SettingControl.Toggle(),
                get = { it.PrefetchWholeChapter }, set = { s, v -> s.copy(PrefetchWholeChapter = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "PictureShowFrontCount", SettingsGroup.Reader, "驻留前页数",
                control = SettingControl.Slider(0, 10, 1),
                get = { it.PictureShowFrontCount }, set = { s, v -> s.copy(PictureShowFrontCount = v.asInt().coerceIn(0, 10)) },
            )
        )
        add(
            SettingItem(
                "PictureShowCount", SettingsGroup.Reader, "驻留后页数",
                control = SettingControl.Slider(1, 20, 1),
                get = { it.PictureShowCount }, set = { s, v -> s.copy(PictureShowCount = v.asInt().coerceIn(1, 20)) },
            )
        )
        add(
            SettingItem(
                "IsOpenOpenGL", SettingsGroup.Reader, "OpenGL 加速",
                description = "Android 默认使用硬件加速渲染",
                control = SettingControl.Toggle(),
                get = { it.IsOpenOpenGL }, set = { s, v -> s.copy(IsOpenOpenGL = v.asInt()) },
                enabled = false, note = "系统默认开启",
            )
        )
        add(
            SettingItem(
                "IsGrabGesture", SettingsGroup.Reader, "触控优化",
                description = "桌面端鼠标拖拽手势，Android 使用系统列表手势",
                control = SettingControl.Toggle(),
                get = { it.IsGrabGesture }, set = { s, v -> s.copy(IsGrabGesture = v.asInt()) },
                enabled = false, note = "桌面专用",
            )
        )

        // ---------------- 其他 ----------------
        add(
            SettingItem(
                "AutoLogin", SettingsGroup.Other, "自动登录",
                control = SettingControl.Toggle(),
                get = { it.AutoLogin }, set = { s, v -> s.copy(AutoLogin = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "SavePassword", SettingsGroup.Other, "保存密码",
                description = "密码使用系统密钥库加密存储",
                control = SettingControl.Toggle(),
                get = { it.SavePassword }, set = { s, v -> s.copy(SavePassword = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "AutoSign", SettingsGroup.Other, "自动签到",
                control = SettingControl.Toggle(),
                get = { it.AutoSign }, set = { s, v -> s.copy(AutoSign = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ChatSendAction", SettingsGroup.Other, "评论发送方式",
                control = SettingControl.Choice(
                    listOf(SettingChoice("点击发送按钮", 0), SettingChoice("回车发送", 1))
                ),
                get = { it.ChatSendAction }, set = { s, v -> s.copy(ChatSendAction = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "IsPreUpdate", SettingsGroup.Other, "预更新通道",
                description = "检查更新时使用预发布版本",
                control = SettingControl.Toggle(),
                get = { it.IsPreUpdate }, set = { s, v -> s.copy(IsPreUpdate = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "UerAgent", SettingsGroup.Other, "自定义 User-Agent",
                description = "留空使用内置 UA",
                control = SettingControl.Text("留空使用默认"),
                get = { it.UerAgent }, set = { s, v -> s.copy(UerAgent = v.asString().trim()) },
            )
        )
        add(
            SettingItem(
                "IsShowCmd", SettingsGroup.Other, "显示调试控制台",
                control = SettingControl.Toggle(),
                get = { it.IsShowCmd }, set = { s, v -> s.copy(IsShowCmd = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "ForbidWords", SettingsGroup.Other, "屏蔽词",
                description = "命中分类/标签/标题的漫画在列表中被隐藏",
                control = SettingControl.Action(SettingAction.ManageForbidWords),
                get = { it.ForbidWords.size }, set = { s, _ -> s },
            )
        )
        add(
            SettingItem(
                "IsForbidCategory", SettingsGroup.Other, "按分类屏蔽",
                control = SettingControl.Toggle(),
                get = { it.IsForbidCategory }, set = { s, v -> s.copy(IsForbidCategory = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "IsForbidTag", SettingsGroup.Other, "按标签屏蔽",
                control = SettingControl.Toggle(),
                get = { it.IsForbidTag }, set = { s, v -> s.copy(IsForbidTag = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "IsForbidTitle", SettingsGroup.Other, "按标题屏蔽",
                control = SettingControl.Toggle(),
                get = { it.IsForbidTitle }, set = { s, v -> s.copy(IsForbidTitle = v.asInt()) },
            )
        )
        add(
            SettingItem(
                "UserId", SettingsGroup.Other, "登录账号",
                control = SettingControl.Info(),
                get = { it.UserId }, set = { s, _ -> s },
                enabled = false, note = "在登录页管理",
            )
        )
        add(
            SettingItem(
                "Password", SettingsGroup.Other, "保存的密码",
                control = SettingControl.Info(),
                get = { if (it.Password.isBlank()) "未保存" else "已加密保存" }, set = { s, _ -> s },
                enabled = false, note = "在登录页管理",
            )
        )

        // ---------------- 高级/内部（保持 85 项完整） ----------------
        add(internal("IsInitSave", SettingsGroup.Advanced, { it.IsInitSave }) { s, v -> s.copy(IsInitSave = v.asInt()) })
        add(internal("ScreenIndex", SettingsGroup.Advanced, { it.ScreenIndex }) { s, v -> s.copy(ScreenIndex = v.asInt()) })
        add(internal("ApiVersion", SettingsGroup.Advanced, { it.ApiVersion }) { s, v -> s.copy(ApiVersion = v.asInt()) })
        add(internal("LastProxyResult", SettingsGroup.Advanced, { it.LastProxyResult }) { s, v -> s.copy(LastProxyResult = v.asString()) })
        add(internal("LastIpResult", SettingsGroup.Advanced, { it.LastIpResult }) { s, v -> s.copy(LastIpResult = v.asString()) })
        add(internal("ProxyIpCountry", SettingsGroup.Advanced, { it.ProxyIpCountry }) { s, v -> s.copy(ProxyIpCountry = v.asString()) })
        add(internal("EchConfig", SettingsGroup.Advanced, { it.EchConfig }) { s, v -> s.copy(EchConfig = v.asString()) })
        add(internal("IsLoginProxy", SettingsGroup.Advanced, { it.IsLoginProxy }) { s, v -> s.copy(IsLoginProxy = v.asInt()) })
        add(internal("GlobalConfig", SettingsGroup.Advanced, { it.GlobalConfig }) { s, v -> s.copy(GlobalConfig = v.asString()) })
        add(internal("AddForbidWords", SettingsGroup.Advanced, { it.AddForbidWords.size }) { s, v -> s.copy(AddForbidWords = emptyList()) })

        // ---------------- 备份与迁移 ----------------
        add(
            SettingItem(
                "Backup", SettingsGroup.Backup, "配置备份",
                description = "导出设置、收藏、历史、下载清单与本地库记录",
                control = SettingControl.Action(SettingAction.OpenBackup),
                get = { "" }, set = { s, _ -> s },
            )
        )
        add(
            SettingItem(
                "ImportDesktopConfig", SettingsGroup.Backup, "导入桌面版配置",
                description = "从 JMComic-qt 的 config.ini 导入设置",
                control = SettingControl.Action(SettingAction.ImportDesktopConfig),
                get = { "" }, set = { s, _ -> s },
            )
        )

    }.also { list ->
        require(list.map { it.key }.toSet().size == list.size) { "设置键重复" }
        require(list.size == 85) { "设置项数量应为 85（81 项桌面保留选项 + 1 个 Android 专用选项 + 3 个 Android 操作入口；自动阅读相关 4 项已随功能移除），实际 ${list.size}" }
    }

    private fun internal(
        key: String,
        group: SettingsGroup,
        get: (AppSettings) -> Any,
        set: (AppSettings, Any) -> AppSettings,
    ): SettingItem = SettingItem(
        key = key,
        group = group,
        title = key,
        description = "内部状态（备份/恢复保留，无界面操作）",
        control = SettingControl.Info(),
        get = get,
        set = set,
        enabled = false,
        note = "内部状态",
    )

    fun find(key: String): SettingItem? = items.firstOrNull { it.key == key }

    fun byGroup(): Map<SettingsGroup, List<SettingItem>> =
        items.groupBy { it.group }

    val userVisibleCount: Int
        get() = items.count { it.control !is SettingControl.Info }
}
