package com.jmcomic.android.di

import android.app.Application
import com.jmcomic.android.core.image.ImageRepository
import com.jmcomic.android.core.net.DohDns
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmConfigRepository
import com.jmcomic.android.core.net.JmCookieJar
import com.jmcomic.android.core.net.SessionStore
import com.jmcomic.android.core.storage.JmAppContext
import com.jmcomic.android.core.storage.KeystoreSecret
import com.jmcomic.android.core.storage.StorageGateway
import com.jmcomic.android.data.db.JmDatabase
import com.jmcomic.android.data.repo.AuthRepository
import com.jmcomic.android.data.repo.BackupRepository
import com.jmcomic.android.data.repo.BookRepository
import com.jmcomic.android.data.repo.CatalogRepository
import com.jmcomic.android.data.repo.CommentRepository
import com.jmcomic.android.data.repo.FavoriteRepository
import com.jmcomic.android.data.repo.HistoryRepository
import com.jmcomic.android.data.repo.LocalFavoriteRepository
import com.jmcomic.android.data.repo.RemoteHistoryRepository
import com.jmcomic.android.data.repo.SocialRepository
import com.jmcomic.android.data.repo.TasksRepository
import com.jmcomic.android.data.repo.DownloadManager
import com.jmcomic.android.data.repo.IpShuntManager
import com.jmcomic.android.data.repo.LocalLibraryRepository
import com.jmcomic.android.data.repo.NasRepository
import com.jmcomic.android.data.repo.UpdateRepository
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手动依赖注入。单模块小工程不引入 Hilt，避免 KAPT/注解处理带来的构建复杂度；
 * 初始化顺序：上下文 -> 设置 -> 密钥/会话 -> 网络 -> 数据库 -> 仓库。
 */
object AppGraph {
    lateinit var app: Application
        private set
    lateinit var scope: CoroutineScope
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var keystore: KeystoreSecret
        private set
    lateinit var cookieJar: JmCookieJar
        private set
    lateinit var session: SessionStore
        private set
    lateinit var config: JmConfigRepository
        private set
    lateinit var ipShunt: IpShuntManager
        private set
    lateinit var api: JmApiClient
        private set
    lateinit var db: JmDatabase
        private set

    lateinit var auth: AuthRepository
        private set
    lateinit var catalog: CatalogRepository
        private set
    lateinit var book: BookRepository
        private set
    lateinit var comment: CommentRepository
        private set
    lateinit var remoteFavorite: FavoriteRepository
        private set
    lateinit var localFavorite: LocalFavoriteRepository
        private set
    lateinit var history: HistoryRepository
        private set
    lateinit var remoteHistory: RemoteHistoryRepository
        private set
    lateinit var update: UpdateRepository
        private set
    lateinit var storage: StorageGateway
        private set
    lateinit var images: ImageRepository
        private set
    lateinit var downloads: DownloadManager
        private set
    lateinit var localLibrary: LocalLibraryRepository
        private set
    lateinit var nas: NasRepository
        private set
    lateinit var backup: BackupRepository
        private set
    lateinit var social: SocialRepository
        private set
    lateinit var tasks: TasksRepository
        private set

    /** 详情页加载后缓存，阅读器不再重复请求 /album。 */
    val bookCache = java.util.concurrent.ConcurrentHashMap<String, com.jmcomic.android.core.model.Book>()

    private var initialized = false

    fun init(application: Application) {
        if (initialized) return
        initialized = true
        app = application
        JmAppContext.init(application)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsRepository(application, scope).also { it.start() }
        keystore = KeystoreSecret()
        cookieJar = JmCookieJar(application)
        session = SessionStore(application, keystore).also { it.load() }
        config = JmConfigRepository(application)
        ipShunt = IpShuntManager(settings, config)
        api = JmApiClient(settings, config, session, cookieJar)
        db = JmDatabase.get(application)
        auth = AuthRepository(api, settings, session, keystore, application, scope)
        api.authRecovery = { failedToken -> auth.handleAuthRequired(failedToken) }
        scope.launch {
            runCatching { auth.initSession() }
            runCatching { auth.autoSignIfNeeded() }
        }
        catalog = CatalogRepository(api, settings)
        book = BookRepository(api, settings)
        comment = CommentRepository(api, settings, session)
        remoteFavorite = FavoriteRepository(api, settings)
        localFavorite = LocalFavoriteRepository(db.favoriteDao())
        history = HistoryRepository(db.historyDao())
        remoteHistory = RemoteHistoryRepository(api)
        update = UpdateRepository(api, settings, config)
        storage = StorageGateway(application, settings)
        images = ImageRepository(application, settings, api)
        scope.launch {
            runCatching { images.autoCleanCache() }
            while (true) {
                kotlinx.coroutines.delay(ImageRepository.AUTO_CLEAN_INTERVAL_MS)
                runCatching { images.autoCleanCache(force = true) }
            }
        }
        downloads = DownloadManager(application, scope, db.downloadDao(), book, api, settings, storage).also { it.start() }
        localLibrary = LocalLibraryRepository(application, db.localDao())
        nas = NasRepository(application, db.nasDao(), db.downloadDao(), keystore, storage, downloads, book)
        backup = BackupRepository(application, settings, db)
        social = SocialRepository(api, settings)
        tasks = TasksRepository(api)
    }

    /** DoH 默认使用的引导客户端，供设置页测试使用。 */
    fun bootstrapClient(): okhttp3.OkHttpClient = DohDns.bootstrapClient()
}
