package com.jmcomic.android.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.HomeBlock
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.AutoPagerFooter
import com.jmcomic.android.ui.common.BookGrid
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.ErrorView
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

private val SERIAL_TYPES = listOf(
    Triple("全部", "all", 0),
    Triple("日漫", "manga", 1),
    Triple("韩漫", "hanman", 2),
)

private val SERIAL_DAYS = listOf(
    "周一" to 1, "周二" to 2, "周三" to 3, "周四" to 4,
    "周五" to 5, "周六" to 6, "周日" to 7, "已完结" to 0,
)

class HomeScreenState {
    var blocks by mutableStateOf<List<HomeBlock>>(emptyList())
        internal set
    var blocksError by mutableStateOf<String?>(null)
        internal set
    var blocksLoading by mutableStateOf(false)
        internal set
    var selectedTab by mutableIntStateOf(0)
    private var blocksLoaded = false
    private var blocksBusy = false

    val latest = PagedLoader<Book> { page ->
        val settings = AppGraph.settings.current()
        val items = AppGraph.catalog.latest(page - 1).absoluteCovers(settings, AppGraph.config)
            .forbidFiltered(settings)
        PageSlice(items, items.isNotEmpty() && page < 999)
    }

    var serialDay by mutableIntStateOf(1)
    var serialType by mutableIntStateOf(0)
    internal var serialLoadedKey by mutableIntStateOf(-1)

    val serial = PagedLoader<Book> { page ->
        val settings = AppGraph.settings.current()
        val type = SERIAL_TYPES[serialType.coerceIn(0, SERIAL_TYPES.lastIndex)].second
        val items = AppGraph.catalog.serialization(serialDay, type, page).books
            .absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
        PageSlice(items, items.isNotEmpty() && page < 999)
    }

    suspend fun refreshBlocks() {
        blocksLoaded = false
        ensureBlocks()
    }

    suspend fun ensureBlocks() {
        if (blocksLoaded || blocksBusy) return
        blocksBusy = true
        blocksLoading = true
        blocksError = null
        try {
            val settings = AppGraph.settings.current()
            blocks = AppGraph.catalog.promote().map { block ->
                block.copy(
                    books = block.books.absoluteCovers(settings, AppGraph.config)
                        .forbidFiltered(settings)
                )
            }
            blocksLoaded = true
        } catch (t: Throwable) {
            blocksError = t.userMessage()
        } finally {
            blocksBusy = false
            blocksLoading = false
        }
    }
}

@Composable
fun HomeScreen(nav: NavController, state: HomeScreenState) {
    val settings by AppGraph.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var showShunt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { state.ensureBlocks() }
    val (refreshing, onRefresh) = rememberRefreshAction {
        when {
            state.selectedTab >= state.blocks.size + 1 -> {
                state.serialLoadedKey = -1
                state.serial.refresh()
            }
            state.selectedTab == state.blocks.size -> state.latest.refresh()
            else -> state.refreshBlocks()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("JMComic", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { showShunt = true }) {
                Icon(Icons.Filled.Tune, contentDescription = "切换分流")
            }
            IconButton(onClick = {
                scope.launch {
                    state.ensureBlocks()
                    when {
                        state.selectedTab >= state.blocks.size + 1 -> {
                            state.serialLoadedKey = -1
                            state.serial.refresh()
                        }
                        state.selectedTab == state.blocks.size -> state.latest.refresh()
                    }
                }
            }) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新")
            }
        }

        RefreshableBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
        when {
            state.blocksLoading && state.blocks.isEmpty() -> SkeletonBookGrid()
            state.blocksError != null && state.blocks.isEmpty() -> ErrorView(state.blocksError!!) {
                scope.launch { state.ensureBlocks() }
            }
            else -> {
                // PullToRefreshBox 的内容是 Box 布局：Tab 行和列表不包 Column 会叠在一起，
                // 列表把上方标签（Tab）盖住。
                Column(Modifier.fillMaxSize()) {
                val titles = remember(state.blocks) {
                    state.blocks.map { it.title }.ifEmpty { listOf("推荐") } + listOf("最新上传", "连载")
                }
                ScrollableTabRow(
                    selectedTabIndex = state.selectedTab.coerceIn(0, titles.lastIndex),
                    edgePadding = 12.dp,
                    divider = {},
                ) {
                    titles.forEachIndexed { index, title ->
                        Tab(
                            selected = state.selectedTab == index,
                            onClick = { state.selectedTab = index },
                            text = { Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    when {
                        state.selectedTab < state.blocks.size -> {
                            val books = state.blocks[state.selectedTab].books
                            if (books.isEmpty()) {
                                EmptyView("暂无内容")
                            } else {
                                BookGrid(
                                    books = books,
                                    coverSizePercent = settings.CoverSize,
                                    titleLine = settings.TitleLine,
                                    showCategory = settings.NotCategoryShow != 0,
                                    onBookClick = { nav.navigate(Routes.book(it.id)) },
                                )
                            }
                        }
                        state.selectedTab == state.blocks.size -> {
                            LatestTab(nav, state)
                        }
                        else -> SerialTab(nav, state)
                    }
                }
                }
            }
        }
        }
        if (showShunt) {
            HomeShuntDialog(
                onDismiss = { showShunt = false },
                onApplied = {
                    scope.launch {
                        state.refreshBlocks()
                        when {
                            state.selectedTab == state.blocks.size -> state.latest.refresh()
                            state.selectedTab > state.blocks.size -> {
                                state.serialLoadedKey = -1
                                state.serial.refresh()
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun HomeShuntDialog(
    onDismiss: () -> Unit,
    onApplied: () -> Unit,
) {
    val settings by AppGraph.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val labels = listOf("1", "2", "3", "4", "CDN", "US", "自定义")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分流设置") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("API 分流", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    (1..7).forEach { index ->
                        FilterChip(
                            selected = settings.ProxySelectIndex == index,
                            onClick = {
                                AppGraph.settings.update { it.copy(ProxySelectIndex = index) }
                                onApplied()
                            },
                            label = { Text("分流" + labels[index - 1]) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("图片分流", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    (1..7).forEach { index ->
                        FilterChip(
                            selected = settings.ProxyImgSelectIndex == index,
                            onClick = {
                                AppGraph.settings.update { it.copy(ProxyImgSelectIndex = index) }
                                AppGraph.images.clearMemoryCache()
                                onApplied()
                            },
                            label = { Text("分流" + labels[index - 1]) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("IP 分流（优选 IP）", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.ipShuntEnabled,
                        onCheckedChange = {
                            AppGraph.ipShunt.setEnabled(it)
                            AppGraph.images.clearMemoryCache()
                            onApplied()
                        },
                    )
                }
                val status = AppGraph.ipShunt.status()
                Text(
                    "API：" + status.apiIp.ifBlank { "-" } + " " + status.apiMs + "ms / 图片：" +
                        status.imgIp.ifBlank { "-" } + " " + status.imgMs + "ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            runCatching { AppGraph.ipShunt.optimize() }
                            AppGraph.images.clearMemoryCache()
                            busy = false
                            onApplied()
                        }
                    },
                ) { Text(if (busy) "测速中…" else "测速并优选 IP") }
            }
        },
        confirmButton = { TextButton(onClick = { onApplied(); onDismiss() }) { Text("完成") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun LatestTab(nav: NavController, state: HomeScreenState) {
    val settings by AppGraph.settings.state.collectAsState()
    LaunchedEffect(Unit) {
        if (state.latest.page == 0 && !state.latest.isLoading) state.latest.refresh()
    }
    val loader = state.latest
    if (loader.items.isEmpty()) {
        when {
            loader.isLoading -> SkeletonBookGrid()
            loader.error != null -> ErrorView(loader.error!!) { }
            loader.loadedOnce -> EmptyView()
        }
    } else {
        BookGrid(
            books = loader.items,
            coverSizePercent = settings.CoverSize,
            titleLine = settings.TitleLine,
            showCategory = settings.NotCategoryShow != 0,
            onBookClick = { nav.navigate(Routes.book(it.id)) },
            footer = { AutoPagerFooter(loader) { } },
        )
    }
}

@Composable
private fun SerialTab(nav: NavController, state: HomeScreenState) {
    val settings by AppGraph.settings.state.collectAsState()
    val key = state.serialDay * 10 + state.serialType
    LaunchedEffect(key) {
        if (state.serialLoadedKey != key) {
            state.serialLoadedKey = key
            state.serial.refresh()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            SERIAL_DAYS.forEach { (label, day) ->
                FilterChip(
                    selected = state.serialDay == day,
                    onClick = { state.serialDay = day },
                    label = { Text(label) },
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            SERIAL_TYPES.forEachIndexed { index, item ->
                FilterChip(
                    selected = state.serialType == index,
                    onClick = { state.serialType = index },
                    label = { Text(item.first) },
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
        }
        val loader = state.serial
        Box(Modifier.fillMaxSize()) {
            when {
                loader.isLoading && loader.items.isEmpty() -> SkeletonBookGrid()
                loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                loader.items.isEmpty() && loader.loadedOnce -> EmptyView()
                loader.items.isNotEmpty() -> BookGrid(
                    books = loader.items,
                    coverSizePercent = settings.CoverSize,
                    titleLine = settings.TitleLine,
                    showCategory = settings.NotCategoryShow != 0,
                    onBookClick = { nav.navigate(Routes.book(it.id)) },
                    footer = { AutoPagerFooter(loader) { } },
                )
            }
        }
    }
}
