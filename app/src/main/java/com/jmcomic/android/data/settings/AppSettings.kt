package com.jmcomic.android.data.settings

import kotlinx.serialization.Serializable

/**
 * 设置模型。字段名与桌面端 config/setting.py 的键名保持一致，
 * 这样备份、config.ini 导入和问题排查都能直接对照。
 *
 * 默认值同样来自桌面端；改动默认值会影响所有已安装用户的行为，非必要不要改。
 */
@Serializable
data class AppSettings(
    // 通用
    val IsUpdate: Int = 1,
    val Language: Int = 0,
    val ThemeIndex: Int = 0,
    val ThemeColorIndex: Int = 0,
    val LogDirPath: String = "",
    val LogIndex: Int = 0,
    val CoverSize: Int = 100,
    val TitleLine: Int = 2,
    val NotCategoryShow: Int = 0,
    val CategorySize: Int = 80,
    val IsUseScaleFactor: Int = 0,
    val ScaleFactor: Int = 100,
    val IsUseTitleBar: Int = 1,
    /** 屏蔽自动旋转：1=固定竖屏（Android 专用选项，不在桌面设置目录内）。 */
    val LockOrientation: Int = 0,
    val FontName: String = "",
    val FontSize: String = "",
    val FontStyle: Int = 0,
    val IsNotShowCloseTip: Int = 0,
    val ShowCloseType: Int = 0,
    val MultiNum: Int = 5,

    // 代理与分流
    val IsHttpProxy: Int = 0,
    val HttpProxy: String = "",
    val Sock5Proxy: String = "",
    val PreferCDNIP: String = "104.18.227.172",
    val PreferCDNList: String = "104.18.227.172,104.16.16.230,104.16.108.62,104.24.169.89,104.19.229.139,104.21.73.214",
    val IsUseHttps: Int = 1,
    val ProxySelectIndex: Int = 1,
    val DohAddress: String = "https://parse.jpacg.cc/parse",
    val EchConfig: String = "",
    val EchProxyIndex: Int = 0,
    val EnableEch: Int = 1,
    val EnableDoh: Int = 1,
    val IsOpenHTTP3: Int = 0,
    val ApiVersion: Int = 0,
    val LastProxyResult: String = "",
    val ProxyImgSelectIndex: Int = 1,
    val PreferCDNIPImg: String = "104.18.227.172",
    val LastIpResult: String = "",
    val ProxyIpCountry: String = "",
    val HostApiDomain: String = "www.cdnutc.me",
    val HostImgDomain: String = "cdn-msp.jmapinodeudzn.net",
    val IsLoginProxy: Int = 0,
    val RegisterProsyIndex: Int = 1,
    val ApiTimeOut: Int = 1,
    val ImgTimeOut: Int = 1,

    // 下载与缓存
    val IsInitSave: Int = 0,
    val SavePath: String = "",
    val SaveNameType: Int = 0,
    val IsOpenMemCache: Int = 1,
    val MemCacheSize: Int = 512,
    val IsOpenDiskCache: Int = 0,
    val DiskCacheSize: Int = 10240,
    val DiskCacheDay: Int = 30,
    val DownloadConvertFmt: String = "",

    // 看图
    val LookReadMode: Int = 1,
    val LookReadFull: Int = 0,
    val ScrollSpeed: Int = 20,
    val TurnSpeed: Int = 5000,
    val ScrollInitSpeed: Int = 400,
    val ScrollTime: Int = 100,
    val IsOpenOpenGL: Int = 0,
    val IsOpenReadAnime: Int = 1,
    val PicturePrefetchFrontCount: Int = 3,
    val PicturePrefetchCount: Int = 5,
    val CrossChapterPrefetch: Int = 1,
    val PrefetchWholeChapter: Int = 0,
    val PictureShowFrontCount: Int = 2,
    val PictureShowCount: Int = 4,

    // 其他
    val UserId: String = "",
    val Password: String = "",
    val ChatSendAction: Int = 0,
    val ScreenIndex: Int = 0,
    val AutoLogin: Int = 0,
    val AutoSign: Int = 1,
    val SavePassword: Int = 1,
    val IsShowCmd: Int = 0,
    val IsGrabGesture: Int = 0,
    val IsReDownload: Int = 0,
    val IsPreUpdate: Int = 0,
    val UerAgent: String = "",
    val GlobalConfig: String = "",
    val ForbidWords: List<String> = emptyList(),
    val AddForbidWords: List<String> = emptyList(),
    val IsForbidCategory: Int = 1,
    val IsForbidTag: Int = 0,
    val IsForbidTitle: Int = 0,

    // Android 运行时状态（不属于桌面设置项，但需要持久化）
    val schemaVersion: Int = 1,
    val firstRunDone: Boolean = false,
    val offlineMode: Boolean = false,
    /** IP 分流：将 API/图片域名解析固定到优选 IP（内部字段，不在设置目录中）。 */
    val ipShuntEnabled: Boolean = false,
    val ipShuntResult: String = "",
    /** 阅读器“封面单独一页”选项（内部字段，跟随翻页模式一起持久化）。 */
    val readerCoverAlign: Boolean = false,
    /** 已评价过的漫画 id（服务端 liked 字段在部分 CDN 上不即时更新，本地兜底）。 */
    val ratedBooks: List<String> = emptyList(),
) {
    fun bool(key: String): Boolean = when (key) {
        "IsUpdate" -> IsUpdate != 0
        "NotCategoryShow" -> NotCategoryShow != 0
        "IsUseScaleFactor" -> IsUseScaleFactor != 0
        "IsUseTitleBar" -> IsUseTitleBar != 0
        "IsNotShowCloseTip" -> IsNotShowCloseTip != 0
        "EnableEch" -> EnableEch != 0
        "EnableDoh" -> EnableDoh != 0
        "IsOpenHTTP3" -> IsOpenHTTP3 != 0
        "IsOpenMemCache" -> IsOpenMemCache != 0
        "IsOpenDiskCache" -> IsOpenDiskCache != 0
        "LookReadFull" -> LookReadFull != 0
        "IsOpenOpenGL" -> IsOpenOpenGL != 0
        "IsOpenReadAnime" -> IsOpenReadAnime != 0
        "CrossChapterPrefetch" -> CrossChapterPrefetch != 0
        "PrefetchWholeChapter" -> PrefetchWholeChapter != 0
        "AutoLogin" -> AutoLogin != 0
        "AutoSign" -> AutoSign != 0
        "SavePassword" -> SavePassword != 0
        "IsShowCmd" -> IsShowCmd != 0
        "IsGrabGesture" -> IsGrabGesture != 0
        "IsReDownload" -> IsReDownload != 0
        "IsPreUpdate" -> IsPreUpdate != 0
        "IsForbidCategory" -> IsForbidCategory != 0
        "IsForbidTag" -> IsForbidTag != 0
        "IsForbidTitle" -> IsForbidTitle != 0
        else -> false
    }
}
