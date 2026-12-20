package com.jmcomic.android.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.jmcomic.android.core.image.ImageFormats
import com.jmcomic.android.core.image.PageImage
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.EpsPage
import com.jmcomic.android.core.model.PageRef
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

private const val MAX_LOAD_RETRIES = 2
private const val ANIMATED_RETAIN_BYTES = 144L * 1024 * 1024
private const val STILL_RETAIN_BYTES = 96L * 1024 * 1024

private val READ_MODES = listOf(
    "上下滚动" to 0,
    "左右翻页" to 1,
    "左右双页" to 2,
    "右左双页" to 3,
    "左右滚动" to 4,
    "右左滚动" to 5,
    "等宽模式" to 6,
)

class ReaderScreenState(
    private val bookId: String,
    private val initialEpsIndex: Int,
    private val initialPage: Int,
    private val localBookId: String? = null,
) {
    var local by mutableStateOf(localBookId != null)
        internal set
    var book by mutableStateOf<Book?>(null)
        internal set
    var epsIndex by mutableIntStateOf(initialEpsIndex)
        internal set
    var epsPage by mutableStateOf<EpsPage?>(null)
        internal set
    var offline by mutableStateOf(false)
        internal set
    var loading by mutableStateOf(true)
        internal set
    var error by mutableStateOf<String?>(null)
        internal set
    var currentPage by mutableIntStateOf(initialPage.coerceAtLeast(0))
        internal set
    var mode by mutableIntStateOf(1)
        internal set
    var overlay by mutableStateOf(true)
        internal set
    var coverAlign by mutableStateOf(false)
        internal set
    var fullscreen by mutableStateOf(false)
        internal set

    val images = mutableStateMapOf<Int, PageImage>()
    val loadingPages = mutableStateMapOf<Int, Boolean>()
    /** 最近一页真实宽高比，用来让后续未加载占位贴近真实页高（GIF 本多是横图 16:9）。 */
    var placeholderRatio by mutableFloatStateOf(0.7f)
    val failedPages = mutableStateMapOf<Int, Int>()

    // 串行加载器：所有图片请求进同一个按页码升序的队列，由单个 worker 顺序执行。
    // 旧实现每次翻页/每个可见项都各自 launch 加载，快速滑动时会并发解码大量 GIF 并把
    // 先前的前向预取取消掉，表现为中间缺页、一直转圈以及 OOM 闪退。
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = mutableListOf<Int>()
    private val queued = mutableSetOf<Int>()
    private val retryCounts = mutableMapOf<Int, Int>()
    private var worker: Job? = null
    private var generation = 0
    private var loadTargetWidth = 0

    fun dispose() {
        generation++
        scope.cancel()
        queue.clear()
        queued.clear()
        worker = null
    }

    private fun resetChapterLoading() {
        generation++
        queue.clear()
        queued.clear()
        worker?.cancel()
        worker = null
        retryCounts.clear()
        images.clear()
        loadingPages.clear()
        failedPages.clear()
    }

    val pageCount: Int get() = epsPage?.pages?.size ?: 0
    val epsTitle: String get() = book?.eps?.getOrNull(epsIndex)?.title ?: ""

    suspend fun initialize(targetWidth: Int) {
        if (localBookId != null) {
            loadLocalBook(targetWidth)
            return
        }
        loading = true
        error = null
        try {
            val b = AppGraph.bookCache[bookId] ?: AppGraph.book.detail(bookId).book.also {
                AppGraph.bookCache[bookId] = it
            }
            book = b
            val settings = AppGraph.settings.current()
            mode = settings.LookReadMode.coerceIn(0, READ_MODES.lastIndex)
            fullscreen = settings.LookReadFull != 0
            coverAlign = settings.readerCoverAlign
            val index = initialEpsIndex.coerceIn(0, (b.eps.size - 1).coerceAtLeast(0))
            loadEps(index, initialPage, targetWidth)
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    private suspend fun loadLocalBook(targetWidth: Int) {
        loading = true
        error = null
        try {
            val entity = AppGraph.localLibrary.get(localBookId!!) ?: throw JmException.NotFound()
            val children = if (entity.mainId == entity.id) AppGraph.localLibrary.epsOf(entity.id) else emptyList()
            val eps = if (children.isNotEmpty()) {
                children.mapIndexed { i, child -> com.jmcomic.android.core.model.BookEps(i, child.id, child.title) }
            } else {
                listOf(com.jmcomic.android.core.model.BookEps(0, entity.id, entity.title))
            }
            book = Book(id = entity.id, title = entity.title, eps = eps)
            val settings = AppGraph.settings.current()
            mode = settings.LookReadMode.coerceIn(0, READ_MODES.lastIndex)
            fullscreen = settings.LookReadFull != 0
            coverAlign = settings.readerCoverAlign
            val index = initialEpsIndex.coerceIn(0, eps.lastIndex)
            loadLocalEps(index, initialPage, targetWidth)
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    private suspend fun loadLocalEps(index: Int, page: Int, targetWidth: Int) {
        val b = book ?: return
        val eps = b.eps.getOrNull(index) ?: return
        loading = true
        error = null
        epsIndex = index
        resetChapterLoading()
        try {
            val names = AppGraph.localLibrary.localPages(eps.epsId)
            if (names.isEmpty()) throw JmException.NotFound()
            epsPage = EpsPage(
                epsId = eps.epsId,
                name = eps.title,
                scrambleId = 0L,
                pages = names.mapIndexed { i, name -> PageRef(i, "local:$name", name) },
            )
            currentPage = page.coerceIn(0, (names.size - 1).coerceAtLeast(0))
            requestWindow(currentPage, targetWidth)
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    suspend fun loadEps(index: Int, page: Int, targetWidth: Int) {
        if (local) {
            loadLocalEps(index, page, targetWidth)
            return
        }
        val b = book ?: return
        val eps = b.eps.getOrNull(index) ?: return
        loading = true
        error = null
        epsIndex = index
        resetChapterLoading()
        try {
            val settings = AppGraph.settings.current()
            val saved = AppGraph.downloads.offlinePages(bookId, eps.epsId)
            val ep: EpsPage
            if (!saved.isNullOrEmpty()) {
                offline = true
                ep = EpsPage(
                    epsId = eps.epsId,
                    name = eps.title,
                    scrambleId = 0L,
                    pages = saved.mapIndexed { i, path -> PageRef(i, path, "") },
                )
            } else {
                if (settings.offlineMode) throw JmException.NotFound()
                offline = false
                val net = AppGraph.book.pages(eps.epsId)
                if (net.pages.isEmpty()) {
                    throw JmException.Parse("本章没有图片（可能需要购买、已下架或接口异常）")
                }
                val scramble = if (net.scrambleId > 0) net.scrambleId else AppGraph.book.scrambleId(eps.epsId)
                ep = net.copy(scrambleId = scramble)
            }
            epsPage = ep
            currentPage = page.coerceIn(0, (ep.pages.size - 1).coerceAtLeast(0))
            requestWindow(currentPage, targetWidth)
        } catch (t: Throwable) {
            epsPage = null
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    /** 当前页/相邻页立即请求；清除此前失败的记录以便重新排队。 */
    fun requestPage(index: Int, targetWidth: Int) {
        loadTargetWidth = targetWidth
        val ep = epsPage ?: return
        if (index !in ep.pages.indices || images.containsKey(index)) return
        failedPages.remove(index)
        retryCounts.remove(index)
        enqueue(listOf(index))
    }

    /** 预取窗口：只把目标范围内的页按页码升序入队，窗口外的待加载项直接丢弃。 */
    fun requestWindow(center: Int, targetWidth: Int) {
        loadTargetWidth = targetWidth
        val ep = epsPage ?: return
        if (ep.pages.isEmpty()) return
        val settings = AppGraph.settings.current()
        val ahead = if (settings.PrefetchWholeChapter != 0) {
            ep.pages.size
        } else {
            settings.PicturePrefetchCount.coerceIn(1, 6)
        }
        // 回滚方向也多预取几页：上下滚动往回滑时，看过的页已在内存/磁盘准备好，
        // 不会每退一页又出现占位转圈。设置里的前向预取数（0~2）作为下限保留。
        val behind = maxOf(settings.PicturePrefetchFrontCount.coerceIn(0, 2), 6)
        val from = (center - behind).coerceAtLeast(0)
        val to = (center + ahead).coerceAtMost(ep.pages.size - 1)
        val keepFrom = (from - 3).coerceAtLeast(0)
        val keepTo = (to + 3).coerceAtMost(ep.pages.size - 1)
        val dropped = queue.filter { it !in keepFrom..keepTo }
        queue.removeAll { it !in keepFrom..keepTo }
        queued.retainAll(queue.toSet())
        dropped.forEach { loadingPages.remove(it) }
        // 当前页最优先，其次向后按顺序预取，最后才补前面已翻过的页；
        // 队列不重新排序，避免当前页被前面页数挤到后面。
        val ordered = buildList {
            add(center)
            for (i in (center + 1)..to) add(i)
            for (i in (center - 1) downTo from) add(i)
        }
        enqueue(ordered)
        pruneRetained(center)
    }

    /**
     * 阅读器状态里的 images 是强引用：不回收会同时钉住位图与 GIF 原始字节，
     * 121 页 GIF（每页 ~10MB）全量保留会把 Java 堆撑到 512MB 触发 OOM。
     * 按“离当前页距离优先 + 字节预算”保留：当前 ±4 静态页必留，预算内尽量留最近最多 24 页；
     * GIF 当前 ±2 必留，144MB 预算内留最近最多 12 页。超出的页由 ImageRepository 的内存 LRU
     * 与本地磁盘缓存兜底，倒回时无需重新下载。
     */
    private fun pruneRetained(center: Int) {
        val stills = images.entries
            .filter { it.value is PageImage.Still }
            .map { Triple(it.key, (it.value as PageImage.Still).bitmap.byteCount.toLong(), kotlin.math.abs(it.key - center)) }
            .sortedBy { it.third }
        var stillBytes = 0L
        val dropStill = mutableListOf<Int>()
        for ((index, size, dist) in stills) {
            val keep = dist <= 4 || (dist <= 24 && stillBytes + size <= STILL_RETAIN_BYTES)
            if (keep) stillBytes += size else dropStill.add(index)
        }
        dropStill.forEach { images.remove(it) }

        val animated = images.entries
            .filter { it.value is PageImage.Animated }
            .map { Triple(it.key, (it.value as PageImage.Animated).bytes.size.toLong(), kotlin.math.abs(it.key - center)) }
            .sortedBy { it.third }
        var animBytes = 0L
        val dropAnim = mutableListOf<Int>()
        for ((index, size, dist) in animated) {
            val keep = dist <= 2 || (dist <= 12 && animBytes + size <= ANIMATED_RETAIN_BYTES)
            if (keep) animBytes += size else dropAnim.add(index)
        }
        dropAnim.forEach { images.remove(it) }
    }

    private fun enqueue(indices: Iterable<Int>) {
        val ep = epsPage ?: return
        for (i in indices) {
            if (i !in ep.pages.indices || images.containsKey(i) || queued.contains(i) || failedPages.containsKey(i)) continue
            // 保持调用方给出的顺序追加，不按页码重排，否则当前页会被靠前的页数挤到后面。
            queue.add(i)
            queued.add(i)
            loadingPages[i] = true
        }
        startWorker()
    }

    private fun startWorker() {
        if (worker?.isActive == true) return
        worker = scope.launch { runWorker() }
    }

    private suspend fun runWorker() {
        while (true) {
            val index = queue.firstOrNull() ?: break
            queue.removeAt(0)
            queued.remove(index)
            if (images.containsKey(index)) {
                loadingPages.remove(index)
                continue
            }
            val gen = generation
            loadingPages[index] = true
            val image = try {
                loadImage(index, loadTargetWidth)
            } catch (e: kotlinx.coroutines.CancellationException) {
                loadingPages.remove(index)
                throw e
            } catch (_: Throwable) {
                null
            }
            if (gen != generation) {
                loadingPages.remove(index)
                continue
            }
            if (image != null) {
                images[index] = image
                loadingPages.remove(index)
                retryCounts.remove(index)
                failedPages.remove(index)
                val ratio = when (image) {
                    is PageImage.Still -> image.bitmap.width.toFloat() / image.bitmap.height.coerceAtLeast(1)
                    is PageImage.Animated -> image.ratio
                }
                if (ratio.isFinite() && ratio in 0.12f..4f) placeholderRatio = ratio
                pruneRetained(currentPage.coerceAtLeast(0))
            } else {
                val attempts = (retryCounts[index] ?: 0) + 1
                retryCounts[index] = attempts
                if (attempts <= MAX_LOAD_RETRIES) {
                    delay(300L * attempts * attempts)
                    if (generation == gen && !images.containsKey(index) && !queued.contains(index)) {
                        queue.add(index)
                        queued.add(index)
                    } else {
                        loadingPages.remove(index)
                    }
                } else {
                    loadingPages.remove(index)
                    failedPages[index] = attempts
                }
            }
        }
    }

    private suspend fun loadImage(index: Int, targetWidth: Int): PageImage? {
        val ep = epsPage ?: return null
        if (index !in ep.pages.indices) return null
        val ref = ep.pages[index]
        return when {
            local -> {
                val bytes = AppGraph.localLibrary.readPageBytes(ep.epsId, index) ?: return null
                AppGraph.images.decodeDownloaded(bytes, targetWidth)
            }
            offline -> {
                val bytes = AppGraph.downloads.readOfflinePage(ref.path) ?: return null
                AppGraph.images.decodeDownloaded(bytes, targetWidth)
            }
            else -> {
                val epsIdLong = ep.epsId.toLongOrNull() ?: 0L
                AppGraph.images.loadPage(
                    path = ref.path,
                    epsId = epsIdLong,
                    scrambleId = ep.scrambleId,
                    picName = ref.name,
                    targetWidth = targetWidth,
                    memoryKey = "$bookId/${ep.epsId}/$index",
                    useAnimation = AppGraph.settings.current().IsOpenReadAnime != 0,
                )
            }
        }
    }

    /** 切换图片分流：清内存缓存并按新线路重新加载当前页。 */
    suspend fun reloadForImageShunt(targetWidth: Int) {
        if (local || offline) return
        AppGraph.images.clearMemoryCache()
        resetChapterLoading()
        requestWindow(currentPage, targetWidth)
    }

    /** 切换 API 分流后按新线路重新拉取当前章节图片（离线/本地章节无需刷新）。 */
    suspend fun reloadForShunt(targetWidth: Int) {
        if (local || offline) return
        val b = book ?: return
        val eps = b.eps.getOrNull(epsIndex) ?: return
        loading = true
        error = null
        resetChapterLoading()
        try {
            val net = AppGraph.book.pages(eps.epsId)
            if (net.pages.isEmpty()) throw JmException.Parse("切换分流后本章无图片")
            val scramble = if (net.scrambleId > 0) net.scrambleId else AppGraph.book.scrambleId(eps.epsId)
            epsPage = net.copy(scrambleId = scramble)
            requestWindow(currentPage, targetWidth)
        } catch (t: Throwable) {
            epsPage = null
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    suspend fun goToEps(index: Int, page: Int = 0, targetWidth: Int) {
        loadEps(index, page, targetWidth)
    }

    fun currentEpsId(): String? = book?.eps?.getOrNull(epsIndex)?.epsId
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    nav: NavController,
    bookId: String,
    initialEpsIndex: Int,
    initialPage: Int,
    localBookId: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settings.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val targetWidth = with(density) { (configuration.screenWidthDp.dp * 1.2f).roundToPx() }

    val state = remember(bookId) { ReaderScreenState(bookId, initialEpsIndex, initialPage, localBookId) }
    var showChapters by remember { mutableStateOf(false) }
    var showModes by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    LaunchedEffect(bookId) { state.initialize(targetWidth) }

    // 阅读进度：翻页即记录，节流由 Room 写入速度保证
    LaunchedEffect(state.currentPage, state.epsPage) {
        val book = state.book ?: return@LaunchedEffect
        val epsId = state.currentEpsId() ?: return@LaunchedEffect
        if (state.pageCount == 0) return@LaunchedEffect
        AppGraph.history.addOrUpdate(
            bookId = bookId,
            name = book.title,
            epsId = epsId.toLongOrNull() ?: 0L,
            picIndex = state.currentPage,
            url = book.coverPath,
            path = "",
        )
    }

    LaunchedEffect(state.currentPage) { state.requestWindow(state.currentPage, targetWidth) }
    DisposableEffect(state) { onDispose { state.dispose() } }

    LaunchedEffect(state.fullscreen) {
        val activity = context as? android.app.Activity ?: return@LaunchedEffect
        val window = activity.window
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (state.fullscreen) {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    // 全屏只属于阅读页：退出阅读页必须恢复系统栏，否则返回首页/详情后系统栏仍然隐藏，
    // 这些页面的内容会顶到状态栏区域（之前只在阅读页内切 fullscreen 时恢复，退出时漏了）。
    DisposableEffect(Unit) {
        onDispose {
            val window = (context as? android.app.Activity)?.window ?: return@onDispose
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler {
        if (state.overlay) nav.popBackStack() else state.overlay = true
    }

    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        when {
            state.loading && state.epsPage == null -> LoadingView()
            state.error != null && state.epsPage == null -> {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    ErrorView(state.error!!) {
                        scope.launch { state.initialize(targetWidth) }
                    }
                }
            }
            state.book == null -> LoadingView()
            else -> {
                // 连续/等宽模式里一屏有多张图：缩放应作用于整个滚动内容，而不是单张图片。
                val zoomWholeLayout = isContinuousMode(state.mode) || state.mode == 6
                // 非全屏时避开系统状态栏/导航栏；全屏已隐藏系统栏，insets 为 0，内容自然铺满。
                // 之前 content 直接填满整个窗口，图片会画到状态栏时钟和图标下面。
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (state.fullscreen) {
                                Modifier
                            } else {
                                Modifier.statusBarsPadding().navigationBarsPadding()
                            }
                        )
                ) {
                    ZoomableReaderBox(key = state.epsPage to state.mode, enabled = zoomWholeLayout) {
                        ReaderContent(
                            state = state,
                            targetWidth = targetWidth,
                            mode = state.mode,
                            onPageChanged = { state.currentPage = it },
                            onOverlayToggle = { state.overlay = !state.overlay },
                            onLoadPage = { index -> state.requestPage(index, targetWidth) },
                            perImageZoom = !zoomWholeLayout,
                        )
                    }
                }

                if (state.overlay) {
                    ReaderTopBar(
                        state = state,
                        onBack = { nav.popBackStack() },
                        onChapters = { showChapters = true },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                    ReaderBottomBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        state = state,
                        onPageChange = { page ->
                            state.currentPage = page.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
                        },
                        onPrevChapter = {
                            if (state.epsIndex > 0) scope.launch {
                                state.goToEps(state.epsIndex - 1, 0, targetWidth)
                            }
                        },
                        onNextChapter = {
                            if (state.epsIndex < (state.book?.eps?.size ?: 1) - 1) scope.launch {
                                state.goToEps(state.epsIndex + 1, 0, targetWidth)
                            }
                        },
                        onModes = { showModes = true },
                        onChapters = { showChapters = true },
                        onInfo = { showInfo = true },
                        onSave = {
                            scope.launch {
                                val ep = state.epsPage
                                val ref = ep?.pages?.getOrNull(state.currentPage)
                                if (ep != null && ref != null) {
                                    val bitmap = if (state.local) {
                                        AppGraph.localLibrary.readPageBytes(ep.epsId, state.currentPage)?.let {
                                            AppGraph.images.decodeDownloaded(it, 0)?.bitmap
                                        }
                                    } else if (state.offline) {
                                        AppGraph.downloads.readOfflinePage(ref.path)?.let {
                                            AppGraph.images.decodeDownloaded(it, 0)?.bitmap
                                        }
                                    } else {
                                        AppGraph.images.loadFullBitmap(
                                            ref.path,
                                            ep.epsId.toLongOrNull() ?: 0L,
                                            ep.scrambleId,
                                            ref.name,
                                        )
                                    }
                                    if (bitmap != null) {
                                        val name = "JM${bookId}_${ep.epsId}_${state.currentPage + 1}.png"
                                        val ok = AppGraph.images.saveToGallery(bitmap, name)
                                        snackbar.showSnackbar(if (ok) "已保存到相册：$name" else "保存失败")
                                    } else {
                                        snackbar.showSnackbar("图片尚未加载完成")
                                    }
                                }
                            }
                        },
                        onPrevPage = {
                            val pages = pageCountOf(state.mode, state.pageCount, state.coverAlign)
                            val current = pageOfImage(state.mode, state.currentPage, state.coverAlign)
                            if (current > 0) {
                                state.currentPage = pageFirstImage(state.mode, current - 1, state.coverAlign)
                            }
                        },
                        onNextPage = {
                            val pages = pageCountOf(state.mode, state.pageCount, state.coverAlign)
                            val current = pageOfImage(state.mode, state.currentPage, state.coverAlign)
                            if (current < pages - 1) {
                                state.currentPage = pageFirstImage(state.mode, current + 1, state.coverAlign)
                            }
                        },
                        onToggleFullscreen = {
                            state.fullscreen = !state.fullscreen
                            val value = state.fullscreen
                            AppGraph.settings.update { it.copy(LookReadFull = if (value) 1 else 0) }
                        },
                    )
                    SnackbarHost(
                        snackbar,
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 168.dp),
                    )
                }
            }
        }
    }

    if (showChapters && state.book != null) {
        ModalBottomSheet(onDismissRequest = { showChapters = false }) {
            ChapterSheet(
                book = state.book!!,
                current = state.epsIndex,
                onSelect = { index ->
                    showChapters = false
                    scope.launch { state.goToEps(index, 0, targetWidth) }
                },
            )
        }
    }
    if (showModes) {
        ModalBottomSheet(onDismissRequest = { showModes = false }) {
            ModeSheet(
                state = state,
                settings = settings,
                onSelectMode = { mode ->
                    state.mode = mode
                    AppGraph.settings.update { it.copy(LookReadMode = mode) }
                    showModes = false
                },
                onCoverAlignChange = {
                    state.coverAlign = it
                    AppGraph.settings.update { s -> s.copy(readerCoverAlign = it) }
                },
                onApiShunt = { index ->
                    AppGraph.settings.update { it.copy(ProxySelectIndex = index) }
                    scope.launch {
                        snackbar.showSnackbar("已切换 API 分流 $index，正在刷新…")
                        state.reloadForShunt(targetWidth)
                    }
                },
                onImgShunt = { index ->
                    AppGraph.settings.update { it.copy(ProxyImgSelectIndex = index) }
                    scope.launch {
                        snackbar.showSnackbar("已切换图片分流 $index，正在刷新…")
                        state.reloadForImageShunt(targetWidth)
                    }
                },
                onDohChange = { enabled ->
                    AppGraph.settings.update { it.copy(EnableDoh = if (enabled) 1 else 0) }
                    scope.launch {
                        snackbar.showSnackbar(if (enabled) "已开启 DoH，正在刷新…" else "已关闭 DoH，正在刷新…")
                        state.reloadForShunt(targetWidth)
                    }
                },
                onIpShuntChange = { enabled ->
                    AppGraph.ipShunt.setEnabled(enabled)
                    AppGraph.images.clearMemoryCache()
                    scope.launch {
                        snackbar.showSnackbar(if (enabled) "已启用 IP 分流，正在刷新…" else "已关闭 IP 分流，正在刷新…")
                        state.reloadForShunt(targetWidth)
                    }
                },
                onOptimizeIp = {
                    scope.launch {
                        snackbar.showSnackbar("正在测速优选 IP…")
                        val outcome = runCatching { AppGraph.ipShunt.optimize() }.getOrNull()
                        AppGraph.images.clearMemoryCache()
                        snackbar.showSnackbar(outcome?.message ?: "测速失败")
                        state.reloadForShunt(targetWidth)
                    }
                },
            )
        }
    }
    if (showInfo) {
        val ep = state.epsPage
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("图片信息") },
            text = {
                Column {
                    Text("章节：${state.epsTitle}")
                    Text("位置：${state.currentPage + 1}/${state.pageCount}")
                    Text("来源：${if (state.offline) "本地已下载" else "在线（自动还原分块）"}")
                    val image = state.images[state.currentPage]
                    if (image is PageImage.Still) {
                        Text("分辨率：${image.bitmap.width} × ${image.bitmap.height}")
                    }
                    Text("翻页模式：${READ_MODES.firstOrNull { it.second == state.mode }?.first ?: ""}")
                    if (ep != null) {
                        val ref = ep.pages.getOrNull(state.currentPage)
                        if (ref != null) Text("文件：${ref.name}")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("关闭") } },
        )
    }
}

private val PAGE_MODES = setOf(1, 2, 3, 6)

private fun isContinuousMode(mode: Int): Boolean = mode == 0 || mode == 4 || mode == 5

/** 双页模式的"封面单独一页"：仅左右双页/右左双页生效。 */
private fun coverOffset(mode: Int, coverAlign: Boolean): Int =
    if (coverAlign && (mode == 2 || mode == 3)) 1 else 0

private fun imagesPerPage(mode: Int): Int = if (mode == 2 || mode == 3) 2 else 1

private fun pageCountOf(mode: Int, imageCount: Int, coverAlign: Boolean): Int {
    if (imageCount <= 0) return 0
    if (isContinuousMode(mode) || mode == 6) {
        return if (mode == 6) imageCount else imageCount
    }
    val offset = coverOffset(mode, coverAlign)
    val per = imagesPerPage(mode)
    return offset + (imageCount - offset + per - 1) / per
}

private fun pageFirstImage(mode: Int, page: Int, coverAlign: Boolean): Int {
    if (mode == 6) return page
    val offset = coverOffset(mode, coverAlign)
    val per = imagesPerPage(mode)
    return if (page < offset) page else offset + (page - offset) * per
}

private fun pageOfImage(mode: Int, index: Int, coverAlign: Boolean): Int {
    if (mode == 6) return index
    val offset = coverOffset(mode, coverAlign)
    val per = imagesPerPage(mode)
    return if (index < offset) index else offset + (index - offset) / per
}

/**
 * 整页缩放容器：双指捏合缩放整个内容布局并平移；未放大时单指事件不拦截，
 * 让内部 LazyColumn/LazyRow/Pager 正常滚动与翻页。
 */
@Composable
private fun ZoomableReaderBox(
    key: Any?,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewport = it }
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier.pointerInput(key) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var zoomed = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    zoomed = true
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        val next = (scale * zoom).coerceIn(1f, 4f)
                                        scale = next
                                        offset = if (next <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            clampZoomOffset(offset + pan, next, viewport)
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1.01f) {
                                    val pan = event.calculatePan()
                                    if (pan != Offset.Zero) {
                                        offset = clampZoomOffset(offset + pan, scale, viewport)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (zoomed) {
                                    event.changes.forEach { it.consume() }
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                            if (scale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        }
                    }
                }
            )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                    transformOrigin = TransformOrigin.Center
                }
        ) {
            content()
        }
    }
}

private fun clampZoomOffset(offset: Offset, scale: Float, viewport: IntSize): Offset {
    if (viewport.width <= 0 || viewport.height <= 0) return offset
    val maxX = viewport.width * (scale - 1f) / 2f
    val maxY = viewport.height * (scale - 1f) / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

@Composable
private fun ReaderContent(
    state: ReaderScreenState,
    targetWidth: Int,
    mode: Int,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
    perImageZoom: Boolean = true,
) {
    if (state.pageCount == 0) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("章节为空", color = androidx.compose.ui.graphics.Color.White)
        }
        return
    }
    when (mode) {
        0 -> UpDownContent(state, onPageChanged, onOverlayToggle, onLoadPage, perImageZoom)
        4, 5 -> LeftRightScrollContent(state, reverse = mode == 5, onPageChanged, onOverlayToggle, onLoadPage, perImageZoom)
        6 -> SingleWidthContent(state, onPageChanged, onOverlayToggle, onLoadPage)
        else -> PageContent(state, mode, onPageChanged, onOverlayToggle, onLoadPage)
    }
}

/** 上下滚动：图片宽度自适应屏幕，连续纵向滚动。 */
@Composable
private fun UpDownContent(
    state: ReaderScreenState,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
    perImageZoom: Boolean = true,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
    LaunchedEffect(state.currentPage, state.epsPage) {
        if (listState.firstVisibleItemIndex != state.currentPage && !listState.isScrollInProgress) {
            listState.scrollToItem(state.currentPage.coerceAtLeast(0))
        }
    }
    LaunchedEffect(listState.firstVisibleItemIndex) { onPageChanged(listState.firstVisibleItemIndex) }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(state.pageCount) { index ->
            LaunchedEffect(index) { onLoadPage(index) }
            PageImageBox(
                state = state,
                index = index,
                fillViewport = false,
                onTap = onOverlayToggle,
                onLoadPage = onLoadPage,
                allowPerImageZoom = perImageZoom,
            )
        }
    }
}

/**
 * 等宽模式：每页一张图，宽度自适应屏幕；图片高于屏幕时页内纵向滚动，
 * 滚到边界后继续滑动才翻到上一页/下一页（对应桌面端 Samewight）。
 */
@Composable
private fun SingleWidthContent(
    state: ReaderScreenState,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
) {
    val pages = state.pageCount
    val pagerState = rememberPagerState(initialPage = state.currentPage.coerceIn(0, (pages - 1).coerceAtLeast(0))) { pages }
    LaunchedEffect(pagerState.currentPage) { onPageChanged(pagerState.currentPage) }
    LaunchedEffect(state.currentPage) {
        if (pagerState.currentPage != state.currentPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(state.currentPage.coerceIn(0, (pages - 1).coerceAtLeast(0)))
        }
    }
    val scrollStates = remember(state.epsPage) { mutableMapOf<Int, androidx.compose.foundation.ScrollState>() }
    VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        LaunchedEffect(page) { onLoadPage(page) }
        val image = state.images[page]
        if (image is PageImage.Still) {
            val scroll = rememberScrollState().also { scrollStates[page] = it }
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                val ratio = image.bitmap.width.toFloat() / image.bitmap.height.coerceAtLeast(1).toFloat()
                Image(
                    bitmap = image.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .pointerInput(image) { detectTapGestures(onTap = { onOverlayToggle() }) },
                )
            }
        } else {
            PageImageBox(state, page, fillViewport = true, onTap = onOverlayToggle, onLoadPage = onLoadPage)
        }
    }
}

/** 左右翻页 / 左右双页 / 右左双页：每屏一张或两张，横向滑动翻页。 */
@Composable
private fun PageContent(
    state: ReaderScreenState,
    mode: Int,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
) {
    val double = mode == 2 || mode == 3
    val reverse = mode == 3
    val pages = pageCountOf(mode, state.pageCount, state.coverAlign)
    val initialPage = pageOfImage(mode, state.currentPage, state.coverAlign)
        .coerceIn(0, (pages - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialPage) { pages }
    LaunchedEffect(pagerState.currentPage) {
        val first = pageFirstImage(mode, pagerState.currentPage, state.coverAlign)
        onPageChanged(first.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0)))
    }
    LaunchedEffect(state.currentPage, state.coverAlign) {
        val target = pageOfImage(mode, state.currentPage, state.coverAlign)
            .coerceIn(0, (pages - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = reverse,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        if (double) {
            DoublePageContent(state, mode, page, onPageChanged, onOverlayToggle, onLoadPage)
        } else {
            val index = pageFirstImage(mode, page, state.coverAlign)
            LaunchedEffect(index) { onLoadPage(index) }
            PageImageBox(
                state = state,
                index = index.coerceIn(0, state.pageCount - 1),
                fillViewport = true,
                onTap = onOverlayToggle,
                onLoadPage = onLoadPage,
            )
        }
    }
}

@Composable
private fun DoublePageContent(
    state: ReaderScreenState,
    mode: Int,
    page: Int,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
) {
    val reverse = mode == 3
    val offset = coverOffset(mode, state.coverAlign)
    val first = pageFirstImage(mode, page, state.coverAlign)
    if (offset == 1 && page == 0) {
        LaunchedEffect(first) { onLoadPage(first) }
        PageImageBox(
            state = state,
            index = first,
            fillViewport = true,
            onTap = onOverlayToggle,
            onLoadPage = onLoadPage,
        )
        return
    }
    val second = first + 1
    LaunchedEffect(first) { onLoadPage(first) }
    LaunchedEffect(second) { if (second < state.pageCount) onLoadPage(second) }
    Row(Modifier.fillMaxSize()) {
        if (!reverse) {
            DoubleSlot(state, first, Alignment.CenterEnd, onOverlayToggle, onLoadPage)
            DoubleSlot(state, second, Alignment.CenterStart, onOverlayToggle, onLoadPage)
        } else {
            DoubleSlot(state, second, Alignment.CenterEnd, onOverlayToggle, onLoadPage)
            DoubleSlot(state, first, Alignment.CenterStart, onOverlayToggle, onLoadPage)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DoubleSlot(
    state: ReaderScreenState,
    index: Int,
    contentAlignment: Alignment,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxHeight()) {
        if (index in 0 until state.pageCount) {
            PageImageBox(
                state = state,
                index = index,
                fillViewport = true,
                contentAlignment = contentAlignment,
                onTap = onOverlayToggle,
                onLoadPage = onLoadPage,
            )
        }
    }
}

/** 左右滚动 / 右左滚动：图片高度铺满屏幕，按真实比例并排连续横向滚动。 */
@Composable
private fun LeftRightScrollContent(
    state: ReaderScreenState,
    reverse: Boolean,
    onPageChanged: (Int) -> Unit,
    onOverlayToggle: () -> Unit,
    onLoadPage: (Int) -> Unit,
    perImageZoom: Boolean = true,
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
    LaunchedEffect(state.currentPage, state.epsPage) {
        if (listState.firstVisibleItemIndex != state.currentPage && !listState.isScrollInProgress) {
            listState.scrollToItem(state.currentPage.coerceAtLeast(0))
        }
    }
    LaunchedEffect(listState.firstVisibleItemIndex) { onPageChanged(listState.firstVisibleItemIndex) }
    LazyRow(
        state = listState,
        reverseLayout = reverse,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(state.pageCount) { index ->
            LaunchedEffect(index) { onLoadPage(index) }
            val image = state.images[index]
            val ratio = when (image) {
                is PageImage.Still -> image.bitmap.width.toFloat() / image.bitmap.height.coerceAtLeast(1).toFloat()
                is PageImage.Animated -> image.ratio
                else -> state.placeholderRatio
            }
            val width = with(density) { (screenHeightPx * ratio.coerceIn(0.1f, 4f)).toDp() }
            Box(Modifier.fillMaxHeight().width(width).padding(horizontal = 1.dp)) {
                PageImageBox(
                    state = state,
                    index = index,
                    fillViewport = true,
                    onTap = onOverlayToggle,
                    onLoadPage = onLoadPage,
                    allowPerImageZoom = perImageZoom,
                )
            }
        }
    }
}

@Composable
private fun PageImageBox(
    state: ReaderScreenState,
    index: Int,
    fillViewport: Boolean,
    onTap: () -> Unit,
    onLoadPage: (Int) -> Unit,
    contentAlignment: Alignment = Alignment.Center,
    allowPerImageZoom: Boolean = true,
) {
    val image = state.images[index]
    val modifier = when {
        fillViewport -> Modifier.fillMaxSize()
        else -> Modifier.fillMaxWidth()
    }
    Box(modifier, contentAlignment = contentAlignment) {
        when {
            image is PageImage.Still -> PageImageContent(image, fillViewport, contentAlignment, onTap, allowPerImageZoom)
            image is PageImage.Animated -> AnimatedPageContent(image, fillViewport, contentAlignment, onTap)
            else -> {
                // 占位：先占住与图片比例近似的位置，避免加载完成后列表跳动；编号居中便于定位。
                val placeholder = if (fillViewport) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth().aspectRatio(state.placeholderRatio.coerceIn(0.12f, 4f))
                }
                val failed = (state.failedPages[index] ?: 0) > 0
                Box(
                    placeholder
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        // 占位不拦截单击：点击应唤出/隐藏菜单；失败页长按才重试。
                        .pointerInput(index, failed) {
                            detectTapGestures(
                                onTap = { onTap() },
                                onLongPress = { if (failed) onLoadPage(index) },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when {
                        failed -> Text(
                            "加载失败，长按重试",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 44.dp),
                        )
                        state.loadingPages[index] == true -> CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp).padding(top = 44.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 双指缩放/放大后单指平移由图片自己消费；未放大时单指滑动必须交给外层
 * Pager/LazyColumn，否则翻页与滚动会被吞掉。
 */
private suspend fun PointerInputScope.detectPinchOnly(onZoom: (zoom: Float, pan: Offset) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var zoomed = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                zoomed = true
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) onZoom(zoom, pan)
                event.changes.forEach { it.consume() }
            } else if (zoomed) {
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun PageImageContent(
    image: PageImage.Still,
    fillViewport: Boolean,
    contentAlignment: Alignment,
    onTap: () -> Unit,
    allowZoom: Boolean = true,
) {
    var scale by remember(image) { mutableFloatStateOf(1f) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }
    val ratio = image.bitmap.width.toFloat() / image.bitmap.height.coerceAtLeast(1).toFloat()
    val imageModifier = if (fillViewport) {
        Modifier.fillMaxSize()
    } else {
        Modifier.fillMaxWidth().aspectRatio(ratio)
    }
    Image(
        bitmap = image.bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = if (fillViewport) ContentScale.Fit else ContentScale.FillWidth,
        alignment = contentAlignment,
        modifier = imageModifier
            .then(
                if (allowZoom) {
                    Modifier.pointerInput(image) {
                        detectPinchOnly { zoom, pan ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            offset = if (scale > 1f) offset + pan else Offset.Zero
                        }
                    }
                } else {
                    Modifier
                }
            )
            .pointerInput(image, allowZoom) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (allowZoom) {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        }
                    },
                )
            }
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offset.x,
                translationY = offset.y,
            ),
    )
}

@Composable
private fun AnimatedPageContent(
    image: PageImage.Animated,
    fillViewport: Boolean,
    contentAlignment: Alignment,
    onTap: () -> Unit,
) {
    val ratio = image.ratio.takeIf { it.isFinite() && it > 0.05f } ?: 0.7f
    AndroidView(
        factory = { ctx ->
            android.widget.ImageView(ctx).apply {
                scaleType = if (fillViewport) {
                    when (contentAlignment) {
                        Alignment.CenterEnd -> android.widget.ImageView.ScaleType.FIT_END
                        Alignment.CenterStart -> android.widget.ImageView.ScaleType.FIT_START
                        else -> android.widget.ImageView.ScaleType.FIT_CENTER
                    }
                } else {
                    android.widget.ImageView.ScaleType.FIT_START
                }
                setOnClickListener { onTap() }
            }
        },
        update = { view ->
            // 旧实现每次重组都在 update 里重新解码 GIF，快速滑动时并发生成一堆
            // AnimatedImageDrawable 直接 OOM 闪退；同一张图只解码一次，并按目标宽度缩放。
            if (view.tag !== image) {
                view.tag = image
                runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= 28) {
                        val source = android.graphics.ImageDecoder.createSource(ByteBuffer.wrap(image.bytes))
                        val w = if (image.targetWidth > 0 && ratio > 0.05f) {
                            image.targetWidth.coerceAtMost(900).coerceAtLeast(1)
                        } else {
                            0
                        }
                        val h = if (w > 0) (w / ratio).toInt().coerceAtLeast(1) else 0
                        val drawable = android.graphics.ImageDecoder.decodeDrawable(source) { decoder, _, _ ->
                            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                            if (w > 0 && h > 0) decoder.setTargetSize(w, h)
                        }
                        view.setImageDrawable(drawable)
                        (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.start()
                    } else {
                        view.setImageBitmap(ImageFormats.decode(image.bytes))
                    }
                }.onFailure {
                    runCatching { view.setImageBitmap(ImageFormats.decode(image.bytes)) }
                }
            }
        },
        onRelease = { view ->
            view.tag = null
            (view.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
            view.setImageDrawable(null)
        },
        modifier = if (fillViewport) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxWidth().aspectRatio(ratio)
        },
    )
}

@Composable
private fun ReaderTopBar(
    state: ReaderScreenState,
    onBack: () -> Unit,
    onChapters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        tonalElevation = 4.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.book?.title ?: "",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Text(
                    state.epsTitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onChapters) {
                Icon(
                    Icons.Filled.List,
                    contentDescription = "章节",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun ReaderAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReaderBottomBar(
    state: ReaderScreenState,
    onPageChange: (Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onModes: () -> Unit,
    onChapters: () -> Unit,
    onInfo: () -> Unit,
    onSave: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageMode = PAGE_MODES.contains(state.mode)
    val total = if (pageMode) {
        pageCountOf(state.mode, state.pageCount, state.coverAlign).coerceAtLeast(1)
    } else {
        state.pageCount.coerceAtLeast(1)
    }
    val position = if (pageMode) {
        pageOfImage(state.mode, state.currentPage, state.coverAlign) + 1
    } else {
        state.currentPage + 1
    }.coerceIn(1, total)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.book?.title ?: "",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        state.epsTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    "$position / $total",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp),
                )
                val chapterCount = state.book?.eps?.size ?: 1
                if (state.epsIndex > 0) {
                    IconButton(onClick = onPrevChapter) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "上一章",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (state.epsIndex < chapterCount - 1) {
                    IconButton(onClick = onNextChapter) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "下一章",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pageMode) {
                    IconButton(onClick = onPrevPage) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上一页",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                ReaderProgressSlider(
                    value = (position - 1).toFloat(),
                    valueRange = 0f..((total - 1).coerceAtLeast(1)).toFloat(),
                    onValueChange = { raw ->
                        val index = raw.toInt().coerceIn(0, total - 1)
                        if (pageMode) {
                            onPageChange(pageFirstImage(state.mode, index, state.coverAlign))
                        } else {
                            onPageChange(index)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (pageMode) {
                    IconButton(onClick = onNextPage) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下一页",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderAction(Icons.Filled.List, "章节", onChapters)
                ReaderAction(Icons.Filled.Settings, "阅读设置", onModes)
                ReaderAction(Icons.Filled.Save, "保存", onSave)
                ReaderAction(Icons.Filled.Info, "信息", onInfo)
                ReaderAction(Icons.Filled.Fullscreen, "全屏", onToggleFullscreen)
            }
        }
    }
}

/**
 * 阅读进度条：轨道 8dp，滑块为直径约 5dp 的圆形并完整落在轨道内，
 * 触摸区域仍是整行 32dp，避免滑块变小后难以拖动。
 */
@Composable
private fun ReaderProgressSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val activeColor = MaterialTheme.colorScheme.primary
    // onPrimary 在深色主题下是深色，会与激活轨道混在一起；阅读器底色固定为黑，白色圆点最清晰。
    val thumbColor = androidx.compose.ui.graphics.Color.White
    Box(
        modifier = modifier
            .height(32.dp)
            .pointerInput(valueRange) {
                val width = size.width.coerceAtLeast(1).toFloat()
                fun update(x: Float) {
                    val f = (x / width).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    update(down.position.x)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        update(change.position.x)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val h = size.height
            val w = size.width
            drawRoundRect(
                color = trackColor,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f),
            )
            if (fraction > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset.Zero,
                    size = Size(w * fraction, h),
                    cornerRadius = CornerRadius(h / 2f),
                )
            }
            val radius = h * 0.36f
            val cx = radius + fraction * (w - 2f * radius)
            drawCircle(
                color = thumbColor,
                radius = radius,
                center = Offset(cx, h / 2f),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeSheet(
    state: ReaderScreenState,
    settings: com.jmcomic.android.data.settings.AppSettings,
    onSelectMode: (Int) -> Unit,
    onCoverAlignChange: (Boolean) -> Unit,
    onApiShunt: (Int) -> Unit,
    onImgShunt: (Int) -> Unit,
    onDohChange: (Boolean) -> Unit,
    onIpShuntChange: (Boolean) -> Unit,
    onOptimizeIp: () -> Unit,
) {
    val shuntLabels = listOf("1", "2", "3", "4", "CDN", "US", "自定义")
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            divider = {},
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("阅读") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("线路分流") })
        }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)
        ) {
            if (tab == 0) {
                SectionTitle("翻页模式")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    READ_MODES.forEach { (label, value) ->
                        FilterChip(
                            selected = state.mode == value,
                            onClick = { onSelectMode(value) },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                SectionTitle("阅读选项")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SwitchRow("全屏阅读", state.fullscreen) { enabled ->
                            state.fullscreen = enabled
                            AppGraph.settings.update { s -> s.copy(LookReadFull = if (enabled) 1 else 0) }
                        }
                        if (state.mode == 2 || state.mode == 3) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SwitchRow("封面单独一页（双页模式）", state.coverAlign, onCoverAlignChange)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "双指捏合放大内容：上下滚动 / 左右滚动 / 右左滚动 / 等宽模式放大整个列表，翻页与双页模式放大当前页。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SectionTitle("API 分流")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    (1..7).forEach { index ->
                        FilterChip(
                            selected = settings.ProxySelectIndex == index,
                            onClick = { onApiShunt(index) },
                            label = { Text("分流${shuntLabels[index - 1]}") },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionTitle("图片分流")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    (1..7).forEach { index ->
                        FilterChip(
                            selected = settings.ProxyImgSelectIndex == index,
                            onClick = { onImgShunt(index) },
                            label = { Text("分流${shuntLabels[index - 1]}") },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                SectionTitle("网络优化")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SwitchRow("DoH 解析", settings.EnableDoh != 0, onDohChange)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        SwitchRow("IP 分流（优选 CDN IP）", settings.ipShuntEnabled, onIpShuntChange)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val status = AppGraph.ipShunt.status()
                            Text(
                                "API ${status.apiIp.ifBlank { "-" }}  ${status.apiMs}ms / 图片 ${status.imgIp.ifBlank { "-" }}  ${status.imgMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            TextButton(onClick = onOptimizeIp) { Text("测速优选") }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "切换分流、DoH 或 IP 分流后会自动刷新当前章节。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChapterSheet(book: Book, current: Int, onSelect: (Int) -> Unit) {
    LazyColumn(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        itemsIndexed(book.eps) { index, eps ->
            val selected = index == current
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(30.dp),
                )
                Text(
                    eps.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
                if (selected) {
                    Text(
                        "阅读中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
