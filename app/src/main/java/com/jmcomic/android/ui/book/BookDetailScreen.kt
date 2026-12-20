package com.jmcomic.android.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.BookDetailResult
import com.jmcomic.android.core.model.BookEps
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.BookCard
import com.jmcomic.android.ui.common.ConfirmDialog
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.SkeletonDetail
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookDetailScreen(nav: NavController, bookId: String) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by AppGraph.settings.state.collectAsState()
    val session by AppGraph.auth.state.collectAsState()
    // 详情页缓存：进入阅读器/评论/标签搜索再返回时直接复用，不重新请求。
    val cached = remember(bookId) { BookDetailCache.get(bookId) }
    var loading by remember { mutableStateOf(cached == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var book by remember { mutableStateOf(cached?.book) }
    var isFavorite by remember { mutableStateOf(cached?.isFavorite ?: false) }
    var isLiked by remember {
        mutableStateOf(
            (cached?.book?.liked ?: false) ||
                AppGraph.settings.current().ratedBooks.contains(bookId)
        )
    }
    var busy by remember { mutableStateOf(false) }
    var showDownload by remember { mutableStateOf(false) }
    var selectedEps by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var showUploadPicker by remember { mutableStateOf(false) }
    var showCleanConfirm by remember { mutableStateOf(false) }
    var lastReadEps by remember { mutableStateOf(cached?.lastReadEps) }
    var lastReadPage by remember { mutableStateOf(cached?.lastReadPage ?: 0) }

    var expandedChapterGroups by remember(bookId) { mutableStateOf(setOf(0)) }
    var tracking by remember(bookId) { mutableStateOf(false) }
    val downloadEpsFlow = remember(bookId) { AppGraph.db.downloadDao().observeEps(bookId) }
    val downloadedEps by downloadEpsFlow.collectAsState(initial = emptyList())

    fun toast(text: String) = scope.launch { snackbar.showSnackbar(text) }

    fun persistCache() {
        val b = book ?: return
        val old = BookDetailCache.get(bookId)
        BookDetailCache.put(
            bookId,
            BookDetailCache.Entry(
                book = b,
                isFavorite = isFavorite,
                lastReadEps = lastReadEps,
                lastReadPage = lastReadPage,
                scrollIndex = old?.scrollIndex ?: 0,
                scrollOffset = old?.scrollOffset ?: 0,
            ),
        )
    }

    fun searchTag(query: String, type: String) {
        val text = query.trim()
        if (text.isBlank()) return
        com.jmcomic.android.ui.search.SearchLauncher.pending = text
        com.jmcomic.android.ui.search.SearchLauncher.pendingType = type
        // 推入一个新的 ROOT（而不是清空返回栈）：搜索页按返回键会回到当前漫画详情，
        // 与"从哪个页面点标签就退回哪个页面"的预期一致。
        nav.navigate(Routes.ROOT)
    }

    suspend fun load() {
        loading = true
        error = null
        try {
            val result: BookDetailResult = AppGraph.book.detail(bookId)
            AppGraph.bookCache[bookId] = result.book
            book = result.book
            isFavorite = result.isFavorite
            isLiked = result.book.liked || AppGraph.settings.current().ratedBooks.contains(bookId)
            AppGraph.history.get(bookId)?.let { history ->
                lastReadPage = history.picIndex
                lastReadEps = result.book.eps.indexOfFirst { it.epsId == history.epsId.toString() }
                    .takeIf { it >= 0 }
            }
            persistCache()
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = cached?.scrollIndex ?: 0,
        initialFirstVisibleItemScrollOffset = cached?.scrollOffset ?: 0,
    )
    LaunchedEffect(bookId) {
        if (cached == null) {
            load()
        } else {
            // 缓存命中时只刷新本地阅读进度（DB 查询，无网络请求）。
            AppGraph.history.get(bookId)?.let { history ->
                lastReadPage = history.picIndex
                lastReadEps = book?.eps?.indexOfFirst { it.epsId == history.epsId.toString() }
                    ?.takeIf { it >= 0 }
                persistCache()
            }
        }
    }
    LaunchedEffect(book?.id) {
        val b = book ?: return@LaunchedEffect
        tracking = runCatching { AppGraph.social.trackingStatus(b.id) }.getOrDefault(false)
    }
    DisposableEffect(bookId) {
        onDispose {
            BookDetailCache.saveScroll(bookId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
    }
    BackHandler {
        BookDetailCache.remove(bookId)
        nav.popBackStack()
    }

    Scaffold(
        topBar = {
            JmTopBar(
                title = book?.title?.ifBlank { "JM$bookId" } ?: "JM$bookId",
                onBack = {
                    BookDetailCache.remove(bookId)
                    nav.popBackStack()
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            loading -> Box(Modifier.fillMaxSize().padding(padding)) { LoadingView() }
            error != null -> Box(Modifier.fillMaxSize().padding(padding)) {
                ErrorView(error!!) { scope.launch { load() } }
            }
            book != null -> {
                val b = book!!
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(padding)) {
                    item { BookHeader(b, settings, AppGraph.config) }
                    item {
                        ActionRow(
                            book = b,
                            isFavorite = isFavorite,
                            busy = busy,
                            onClickRead = {
                                val idx = lastReadEps ?: 0
                                nav.navigate(Routes.reader(b.id, idx, lastReadPage), )
                            },
                            onClickFavorite = {
                                if (session == null) {
                                    toast("请先登录")
                                    nav.navigate(Routes.LOGIN)
                                } else {
                                    scope.launch {
                                        busy = true
                                        runCatching { AppGraph.book.toggleFavorite(b.id) }
                                            .onSuccess {
                                                isFavorite = !isFavorite
                                                persistCache()
                                            }
                                            .onFailure { toast("操作失败：${it.userMessage()}") }
                                        busy = false
                                    }
                                }
                            },
                            onClickLocal = {
                                scope.launch {
                                    val isLocal = AppGraph.localFavorite.isFavorite(b.id)
                                    if (isLocal) AppGraph.localFavorite.remove(b.id)
                                    else AppGraph.localFavorite.add(b)
                                    toast(if (isLocal) "已取消本地收藏" else "已添加到本地收藏")
                                }
                            },
                            onClickDownload = {
                                selectedEps = downloadedEps.mapNotNull { eps ->
                                    b.eps.indexOfFirst { it.epsId == eps.epsId }.takeIf { it >= 0 }
                                }.toSet()
                                if (selectedEps.isEmpty()) selectedEps = emptySet()
                                showDownload = true
                            },
                            onClickStorage = { showUploadPicker = true },
                            onClickClean = { showCleanConfirm = true },
                            isLiked = isLiked,
                            onClickLike = {
                                scope.launch {
                                    busy = true
                                    runCatching { AppGraph.book.toggleLike(b.id) }
                                        .onSuccess { msg ->
                                            val next = !isLiked
                                            isLiked = next
                                            AppGraph.settings.update { current ->
                                                current.copy(
                                                    ratedBooks = if (next) {
                                                        (current.ratedBooks - b.id + b.id).takeLast(500)
                                                    } else {
                                                        current.ratedBooks - b.id
                                                    }
                                                )
                                            }
                                            book = book?.copy(liked = next)
                                            persistCache()
                                            toast(msg)
                                        }
                                        .onFailure { toast("操作失败：${it.userMessage()}") }
                                    busy = false
                                }
                            },
                            onClickComment = { nav.navigate(Routes.comments(b.id)) },
                            onClickBuy = {
                                scope.launch {
                                    busy = true
                                    runCatching { AppGraph.book.buy(b.id) }
                                        .onSuccess {
                                            toast(it.ifBlank { "购买成功" })
                                            load()
                                        }
                                        .onFailure { toast("购买失败：${it.userMessage()}") }
                                    busy = false
                                }
                            },
                        )
                    }
                    item { AuthorRelTags(b, ::searchTag) }
                    item { BookTagCloud(b, ::searchTag) }
                    if (b.description.isNotBlank()) {
                        item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text("描述", style = MaterialTheme.typography.titleSmall)
                                Text(b.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "章节（${b.eps.size}）" +
                                    if (downloadedEps.isNotEmpty()) " · 已下载 ${downloadedEps.size}" else "",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { AppGraph.social.setTracking(b.id) }
                                        .onSuccess {
                                            tracking = !tracking
                                            toast(if (tracking) "已跟踪连载" else "已取消跟踪")
                                        }
                                        .onFailure { toast("操作失败：${it.userMessage()}") }
                                }
                            }) { Text(if (tracking) "已跟踪" else "跟踪") }
                            TextButton(onClick = { showDownload = true }) { Text("选择下载") }
                        }
                    }
                    val groups = b.eps.chunked(10)
                    val downloadedIds = downloadedEps.map { it.epsId }.toSet()
                    groups.forEachIndexed { groupIndex, group ->
                        item(key = "eps-group-$groupIndex") {
                            val expanded = groupIndex in expandedChapterGroups
                            val first = group.firstOrNull()?.index?.plus(1) ?: 1
                            val last = group.lastOrNull()?.index?.plus(1) ?: first
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedChapterGroups = if (expanded) {
                                            expandedChapterGroups - groupIndex
                                        } else {
                                            expandedChapterGroups + groupIndex
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "第 $first~$last 话（${group.size}）",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "收起" else "展开",
                                )
                            }
                            if (expanded) {
                                FlowRow(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    group.forEach { eps ->
                                        val downloaded = eps.epsId in downloadedIds
                                        AssistChip(
                                            onClick = { nav.navigate(Routes.reader(b.id, eps.index, -1)) },
                                            label = {
                                                Text(
                                                    eps.title + if (downloaded) " ↓" else "",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (b.related.isNotEmpty()) {
                        item {
                            Text(
                                "更多相关",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                items(b.related) { item ->
                                    Column(Modifier.width(96.dp)) {
                                        BookCard(
                                            book = item,
                                            titleLine = 2,
                                            showCategory = false,
                                            onClick = { nav.navigate(Routes.book(item.id)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showUploadPicker && book != null) {
        val profiles = AppGraph.nas.observeProfiles().collectAsState(initial = emptyList()).value
        AlertDialog(
            onDismissRequest = { showUploadPicker = false },
            title = { Text("上传到网络存储") },
            text = {
                if (profiles.isEmpty()) {
                    Text("还没有配置网络存储，请先到「我的-网络存储」添加。")
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.height(280.dp)) {
                        items(profiles, key = { it.id }) { profile ->
                            TextButton(onClick = {
                                showUploadPicker = false
                                scope.launch {
                                    val epsIds = downloadedEps
                                        .filter { it.status == com.jmcomic.android.data.repo.DownloadStatus.Success.name }
                                        .map { it.epsId }
                                    if (epsIds.isEmpty()) {
                                        toast("没有已下载完成的章节")
                                        return@launch
                                    }
                                    toast("开始上传 ${epsIds.size} 章…")
                                    val useCbz = profile.optionsJson.contains("\"package\":\"cbz\"")
                                    val (ok, msg) = AppGraph.nas.uploadBook(profile, book!!, epsIds, useCbz)
                                    toast(if (ok) msg else "上传失败：$msg")
                                }
                            }) {
                                Text("${profile.name}（${com.jmcomic.android.ui.nas.nasProtocolName(profile.protocol)}）")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadPicker = false }) { Text("关闭") } },
        )
    }

    if (showCleanConfirm && book != null) {
        AlertDialog(
            onDismissRequest = { showCleanConfirm = false },
            title = { Text("清理") },
            text = {
                Column {
                    TextButton(onClick = {
                        showCleanConfirm = false
                        scope.launch {
                            AppGraph.downloads.deleteRecord(bookId, deleteFiles = true)
                            toast("已删除下载记录和文件")
                        }
                    }) { Text("删除本书下载记录和文件") }
                    TextButton(onClick = {
                        showCleanConfirm = false
                        scope.launch {
                            AppGraph.history.delete(bookId)
                            toast("已清除本书阅读记录")
                        }
                    }) { Text("清除阅读记录") }
                }
            },
            confirmButton = { TextButton(onClick = { showCleanConfirm = false }) { Text("取消") } },
        )
    }

    if (showDownload && book != null) {
        val b = book!!
        DownloadChapterDialog(
            book = b,
            downloadedEps = downloadedEps.mapNotNull { eps ->
                eps.epsId.toIntOrNull()
            }.toSet(),
            onDismiss = { showDownload = false },
            onConfirm = { indexes ->
                showDownload = false
                if (indexes.isEmpty()) {
                    toast("未选择章节")
                } else {
                    scope.launch {
                        val ok = AppGraph.downloads.enqueue(b, indexes)
                        toast(if (ok) "已加入下载队列" else "加入下载队列失败")
                    }
                }
            },
        )
    }
}

@Composable
private fun BookHeader(
    book: Book,
    settings: com.jmcomic.android.data.settings.AppSettings,
    config: com.jmcomic.android.core.net.JmConfigRepository,
) {
    Row(Modifier.fillMaxWidth().padding(16.dp)) {
        AsyncImage(
            model = JmImageUrls.cover(book.coverPath, settings, config),
            contentDescription = book.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 118.dp, height = 158.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                "作者：${book.authorText.ifBlank { "未知" }}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("JM${book.id}", style = MaterialTheme.typography.bodySmall)
            Text(
                "爱心 ${book.likes.ifBlank { "-" }}   观看 ${book.views.ifBlank { "-" }}   评论 ${book.commentTotal}",
                style = MaterialTheme.typography.bodySmall,
            )
            if (book.price > 0) {
                Text(
                    if (book.purchased) "已购买" else "价格：${book.price} JCoins",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionRow(
    book: Book,
    isFavorite: Boolean,
    busy: Boolean,
    isLiked: Boolean,
    onClickLike: () -> Unit,
    onClickRead: () -> Unit,
    onClickFavorite: () -> Unit,
    onClickLocal: () -> Unit,
    onClickDownload: () -> Unit,
    onClickComment: () -> Unit,
    onClickStorage: () -> Unit,
    onClickClean: () -> Unit,
    onClickBuy: () -> Unit,
) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Button(onClick = onClickRead) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("阅读")
        }
        FilledTonalButton(onClick = onClickFavorite, enabled = !busy) {
            Icon(
                if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(if (isFavorite) "已收藏" else "收藏")
        }
        FilledTonalButton(onClick = onClickLike) {
            Icon(
                if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(if (isLiked) "已点赞" else "点赞")
        }
        OutlinedButton(onClick = onClickDownload) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("下载")
        }
        OutlinedButton(onClick = onClickComment) {
            Icon(Icons.Filled.Comment, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("${book.commentTotal}")
        }
        OutlinedButton(onClick = onClickStorage) {
            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("存储")
        }
        OutlinedButton(onClick = onClickClean) {
            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("清理")
        }
        if (book.price > 0 && !book.purchased) {
            OutlinedButton(onClick = onClickBuy, enabled = !busy) {
                Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("购买")
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = onClickLocal) { Text("本地收藏") }
        Text(
            "下载/缓存与桌面端同目录结构",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
        )
    }
    HorizontalDivider(Modifier.padding(top = 8.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthorRelTags(
    book: Book,
    onSearch: (String, String) -> Unit,
) {
    val sections = buildList {
        if (book.authors.isNotEmpty()) add("作者" to book.authors.map { it to "author" })
        if (book.works.isNotEmpty()) add("关联作品" to book.works.map { it to "work" })
        if (book.actors.isNotEmpty()) add("登场人物" to book.actors.map { it to "character" })
    }
    if (sections.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        sections.forEach { (title, chips) ->
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CollapsedChips(chips, onSearch)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookTagCloud(
    book: Book,
    onSearch: (String, String) -> Unit,
) {
    val chips = buildList {
        if (book.category.isNotBlank()) add(book.category to "tag")
        if (book.subCategory.isNotBlank()) add(book.subCategory to "tag")
        book.tags.forEach { add(it to "tag") }
    }
    if (chips.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text("标签", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CollapsedChips(chips, onSearch)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollapsedChips(
    chips: List<Pair<String, String>>,
    onSearch: (String, String) -> Unit,
    collapsedCount: Int = 12,
) {
    var expanded by remember { mutableStateOf(false) }
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val visible = if (expanded) chips else chips.take(collapsedCount)
        visible.forEach { (label, type) ->
            AssistChip(onClick = { onSearch(label, type) }, label = { Text(label) })
        }
        if (chips.size > collapsedCount) {
            AssistChip(
                onClick = { expanded = !expanded },
                label = { Text(if (expanded) "收起" else "展开(${chips.size})") },
            )
        }
    }
}

@Composable
private fun DownloadChapterDialog(
    book: Book,
    downloadedEps: Set<Int>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
) {
    var selected by remember {
        mutableStateOf(book.eps.filter { it.index !in downloadedEps }.map { it.index }.toSet())
    }
    var reverse by remember { mutableStateOf(true) }
    val eps: List<BookEps> = if (reverse) book.eps.reversed() else book.eps
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择下载章节") },
        text = {
            Column(Modifier.height(360.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected = book.eps.map { it.index }.toSet() }) { Text("全选") }
                    TextButton(onClick = { selected = emptySet() }) { Text("反选") }
                    TextButton(onClick = { reverse = !reverse }) {
                        Text(if (reverse) "正序" else "倒序")
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${selected.size}/${book.eps.size}", style = MaterialTheme.typography.bodySmall)
                }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
                    items(eps, key = { it.index }) { epsItem ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (epsItem.index in selected) {
                                        selected - epsItem.index
                                    } else {
                                        selected + epsItem.index
                                    }
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = epsItem.index in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + epsItem.index else selected - epsItem.index
                                },
                            )
                            Text(
                                epsItem.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (epsItem.index in downloadedEps) {
                                Text(
                                    " 已下载",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selected.sorted()) },
                enabled = selected.isNotEmpty(),
            ) { Text("开始下载") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
