package com.jmcomic.android.ui.favorite

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.Folder
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.AutoPagerFooter
import com.jmcomic.android.ui.common.BookCard
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.RefreshableBox
import com.jmcomic.android.ui.common.SkeletonBookGrid
import com.jmcomic.android.ui.common.rememberRefreshAction
import com.jmcomic.android.ui.common.PageSlice
import com.jmcomic.android.ui.common.PagedLoader
import com.jmcomic.android.ui.common.absoluteCovers
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.core.util.forbidFiltered
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

private val FAVORITE_SORTS = listOf("收藏时间" to "mr", "更新时间" to "mp")

class RemoteFavoriteState {
    var folderId by mutableStateOf("")
        internal set
    var sort by mutableStateOf("mr")
        internal set
    var folders by mutableStateOf<List<Folder>>(emptyList())
        internal set
    var total by mutableIntStateOf(0)
        internal set
    var showFolderManager by mutableStateOf(false)
        internal set

    val loader = PagedLoader<Book> { page ->
        val settings = AppGraph.settings.current()
        val data = AppGraph.remoteFavorite.page(page, folderId, sort)
        folders = data.folders
        total = data.total
        val items = data.books.absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
        val maxPage = if (data.count > 0) (data.total - 1) / data.count + 1 else page
        PageSlice(items, items.isNotEmpty() && page < maxPage)
    }
}

@Composable
fun RemoteFavoritesScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val session by AppGraph.auth.state.collectAsState()
    val state = com.jmcomic.android.ui.navigation.ScreenStates.remoteFavorites
    var actionBook by remember { mutableStateOf<Book?>(null) }

    LaunchedEffect(state.folderId, state.sort) {
        if (session != null) state.loader.refresh()
    }
    val (refreshing, onRefresh) = rememberRefreshAction {
        if (session != null) state.loader.refresh()
    }

    Scaffold(
        topBar = {
            JmTopBar(
                title = "我的收藏（${state.total}）",
                onBack = { nav.popBackStack() },
                actions = {
                    IconButton(onClick = { state.showFolderManager = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "管理收藏夹")
                    }
                    IconButton(onClick = { scope.launch { state.loader.refresh() } }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (session == null) {
                EmptyView("请先登录后查看账号收藏")
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                ) {
                    FilterChip(
                        selected = state.folderId.isBlank(),
                        onClick = { state.folderId = "" },
                        label = { Text("全部") },
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    state.folders.forEach { folder ->
                        FilterChip(
                            selected = state.folderId == folder.fid,
                            onClick = { state.folderId = folder.fid },
                            label = { Text(folder.name) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    FAVORITE_SORTS.forEach { (label, value) ->
                        FilterChip(
                            selected = state.sort == value,
                            onClick = { state.sort = value },
                            label = { Text(label) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                val loader = state.loader
                RefreshableBox(
                    refreshing = refreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        loader.isLoading && loader.items.isEmpty() -> SkeletonBookGrid()
                        loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                        loader.items.isEmpty() && loader.loadedOnce -> EmptyView("收藏为空")
                        loader.items.isNotEmpty() -> LazyVerticalGrid(
                            columns = GridCells.Fixed(com.jmcomic.android.ui.common.bookGridColumns()),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(loader.items, key = { it.id }) { book ->
                                BookCard(
                                    book = book,
                                    titleLine = 2,
                                    showCategory = false,
                                    onClick = { nav.navigate(Routes.book(book.id)) },
                                    onLongClick = { actionBook = book },
                                )
                            }
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                AutoPagerFooter(loader) { }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showFolderManager) {
        FavoriteFolderManager(
            folders = state.folders,
            onDismiss = { state.showFolderManager = false },
            onAdd = { name ->
                scope.launch {
                    val (ok, msg) = runCatching { AppGraph.remoteFavorite.addFolder(name) }
                        .getOrElse { false to it.userMessage() }
                    snackbar.showSnackbar(if (ok) "已创建收藏夹" else "创建失败：$msg")
                    state.loader.refresh()
                }
            },
            onDelete = { folder ->
                scope.launch {
                    val (ok, msg) = runCatching { AppGraph.remoteFavorite.delFolder(folder.fid) }
                        .getOrElse { false to it.userMessage() }
                    snackbar.showSnackbar(if (ok) "已删除收藏夹" else "删除失败：$msg")
                    state.loader.refresh()
                }
            },
        )
    }

    actionBook?.let { book ->
        AlertDialog(
            onDismissRequest = { actionBook = null },
            title = { Text(book.title, maxLines = 2) },
            text = {
                Column {
                    TextButton(onClick = {
                        actionBook = null
                        scope.launch {
                            val (ok, msg) = runCatching { AppGraph.remoteFavorite.moveBook(book.id, "0") }
                                .getOrElse { false to it.userMessage() }
                            snackbar.showSnackbar(if (ok) msg.ifBlank { "操作成功" } else "失败：$msg")
                            state.loader.refresh()
                        }
                    }) { Text("移出收藏夹") }
                    state.folders.forEach { folder ->
                        TextButton(onClick = {
                            actionBook = null
                            scope.launch {
                                val (ok, msg) = runCatching {
                                    AppGraph.remoteFavorite.moveBook(book.id, folder.fid)
                                }.getOrElse { false to it.userMessage() }
                                snackbar.showSnackbar(if (ok) "已移动到 ${folder.name}" else "失败：$msg")
                                state.loader.refresh()
                            }
                        }) { Text("移动到：${folder.name}") }
                    }
                    TextButton(onClick = {
                        actionBook = null
                        scope.launch {
                            AppGraph.localFavorite.add(book)
                            snackbar.showSnackbar("已加入本地收藏")
                        }
                    }) { Text("加入本地收藏") }
                }
            },
            confirmButton = { TextButton(onClick = { actionBook = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun FavoriteFolderManager(
    folders: List<Folder>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onDelete: (Folder) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("管理收藏夹") },
        text = {
            Column {
                folders.forEach { folder ->
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(folder.name, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDelete(folder) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除")
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("新收藏夹名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onAdd(name.trim())
                    name = ""
                },
            ) { Text("新建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
fun LocalFavoritesScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val books by AppGraph.localFavorite.observe().collectAsState(initial = emptyList())
    var folders by remember { mutableStateOf<List<Folder>>(emptyList()) }
    var mapping by remember { mutableStateOf<Map<Long, Set<String>>>(emptyMap()) }
    var selectedFolder by remember { mutableStateOf<Long?>(null) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var actionBook by remember { mutableStateOf<Book?>(null) }
    var busy by remember { mutableStateOf("") }
    val session by AppGraph.auth.state.collectAsState()

    suspend fun reloadFolders() {
        folders = AppGraph.localFavorite.folders()
        mapping = AppGraph.localFavorite.folderBookMap()
    }
    LaunchedEffect(Unit) { reloadFolders() }
    val (refreshing, onRefresh) = rememberRefreshAction { reloadFolders() }

    fun filtered(): List<Book> {
        val fid = selectedFolder ?: return books
        val ids = mapping[fid].orEmpty()
        return books.filter { it.id in ids }
    }

    Scaffold(
        topBar = {
            JmTopBar(
                title = "本地收藏（${books.size}）",
                onBack = { nav.popBackStack() },
                actions = {
                    IconButton(onClick = {
                        if (session == null) {
                            scope.launch { snackbar.showSnackbar("请先登录") }
                        } else {
                            scope.launch {
                                busy = "正在从账号导入收藏…"
                                try {
                                    val count = AppGraph.localFavorite.importFromRemote(AppGraph.remoteFavorite) { text ->
                                        busy = "导入中 $text"
                                    }
                                    reloadFolders()
                                    snackbar.showSnackbar("已导入 $count 本")
                                } catch (t: Throwable) {
                                    snackbar.showSnackbar("导入失败：${t.userMessage()}")
                                } finally {
                                    busy = ""
                                }
                            }
                        }
                    }) { Icon(Icons.Filled.Download, contentDescription = "导入账号收藏") }
                    IconButton(onClick = { showFolderDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "新建文件夹")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            busy = "正在更新章节数…"
                            try {
                                val count = AppGraph.localFavorite.refreshMeta(AppGraph.book) { done, total ->
                                    busy = "更新章节数 $done/$total"
                                }
                                reloadFolders()
                                snackbar.showSnackbar("已更新 $count 本")
                            } finally {
                                busy = ""
                            }
                        }
                    }) { Icon(Icons.Filled.Refresh, contentDescription = "更新章节数") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy.isNotBlank()) {
                Text(busy, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
            ) {
                FilterChip(
                    selected = selectedFolder == null,
                    onClick = { selectedFolder = null },
                    label = { Text("全部") },
                    modifier = Modifier.padding(end = 6.dp),
                )
                folders.forEach { folder ->
                    val fid = folder.fid.toLongOrNull()
                    FilterChip(
                        selected = selectedFolder == fid,
                        onClick = { selectedFolder = fid },
                        label = { Text(folder.name) },
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
            }
            val list = filtered()
            if (list.isEmpty()) {
                EmptyView("本地收藏为空")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(com.jmcomic.android.ui.common.bookGridColumns()),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.id }) { book ->
                        BookCard(
                            book = book,
                            titleLine = 2,
                            showCategory = false,
                            onClick = { nav.navigate(Routes.book(book.id)) },
                            onLongClick = { actionBook = book },
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("新建收藏夹") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch {
                        AppGraph.localFavorite.addFolder(name.trim())
                        reloadFolders()
                        showFolderDialog = false
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("取消") } },
        )
    }

    actionBook?.let { book ->
        AlertDialog(
            onDismissRequest = { actionBook = null },
            title = { Text(book.title, maxLines = 2) },
            text = {
                Column {
                    folders.forEach { folder ->
                        val fid = folder.fid.toLongOrNull() ?: return@forEach
                        TextButton(onClick = {
                            scope.launch {
                                AppGraph.localFavorite.moveBooks(listOf(book.id), fid)
                                reloadFolders()
                                actionBook = null
                                snackbar.showSnackbar("已移动到 ${folder.name}")
                            }
                        }) { Text("移动到：${folder.name}") }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            AppGraph.localFavorite.remove(book.id)
                            reloadFolders()
                            actionBook = null
                            snackbar.showSnackbar("已从本地收藏移除")
                        }
                    }) { Text("删除") }
                }
            },
            confirmButton = { TextButton(onClick = { actionBook = null }) { Text("关闭") } },
        )
    }
}
