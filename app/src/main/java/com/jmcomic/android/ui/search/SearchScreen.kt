package com.jmcomic.android.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.SearchFilter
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

private val SEARCH_TYPES = listOf(
    "全部" to null,
    "站内" to "site",
    "作品" to "work",
    "作者" to "author",
    "标签" to "tag",
    "登场人物" to "character",
)

private val SORTS = listOf(
    "最新" to "mr",
    "最多点击" to "mv",
    "最多图片" to "mp",
    "最多爱心" to "tf",
)

private val MONTHS = (1..12).map { it.toString() }

/** 分类页关键词点击后切换到搜索 Tab 并立即搜索。 */
object SearchLauncher {
    var pending by mutableStateOf<String?>(null)
    var pendingType by mutableStateOf<String?>(null)
}

class SearchScreenState {
    var query by mutableStateOf("")
    var searchType by mutableStateOf<String?>(null)
    var sort by mutableStateOf("mr")
    var year by mutableStateOf("")
    var month by mutableStateOf("")
    var resultsVisible by mutableStateOf(false)
        internal set
    var hotTags by mutableStateOf<List<String>>(emptyList())
        internal set
    private var hotBusy = false
    private var hotLoaded = false

    val results = PagedLoader<Book> { page ->
        val settings = AppGraph.settings.current()
        val filter = SearchFilter(
            keyword = query.trim(),
            searchType = searchType,
            sort = sort,
            year = year.ifBlank { null },
            month = month.ifBlank { null },
            page = page,
        )
        val data = AppGraph.catalog.search(filter)
        val items = data.books.absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
        val maxPage = if (data.total > 0) (data.total - 1) / 20 + 1 else page
        PageSlice(items, items.isNotEmpty() && page < maxPage)
    }

    suspend fun loadHotTags() {
        if (hotLoaded || hotBusy) return
        hotBusy = true
        try {
            hotTags = AppGraph.catalog.hotTags()
            hotLoaded = true
        } catch (_: Throwable) {
        } finally {
            hotBusy = false
        }
    }

    internal var appliedFilterKey: String? = null

    fun filterKey(): String = "$searchType|$sort|$year|$month"

    suspend fun search() {
        val keyword = query.trim()
        if (keyword.isBlank()) return
        appliedFilterKey = filterKey()
        resultsVisible = true
        AppGraph.db.searchHistoryDao().insert(
            com.jmcomic.android.data.db.SearchHistoryEntity(
                text = keyword,
                tick = System.currentTimeMillis(),
            )
        )
        results.refresh()
    }

    fun reset() {
        resultsVisible = false
        results.reset()
    }

    /** 从底栏其他页面切回搜索页时回到默认搜索页（清空结果、关键词与筛选项）。 */
    fun clearForTabSwitch() {
        query = ""
        searchType = null
        sort = "mr"
        year = ""
        month = ""
        appliedFilterKey = null
        reset()
    }
}

private val JM_ID_REGEX = Regex("^(?:jm)?(\\d+)$", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(nav: NavController, state: SearchScreenState) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val settings by AppGraph.settings.state.collectAsState()
    val historyFlow = remember { AppGraph.db.searchHistoryDao().observe() }
    val history by historyFlow.collectAsState(initial = emptyList())

    var filtersOpen by remember { mutableStateOf(false) }
    var yearMenu by remember { mutableStateOf(false) }
    var monthMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { state.loadHotTags() }
    val (refreshing, onRefresh) = rememberRefreshAction {
        if (state.resultsVisible && state.query.isNotBlank()) state.search()
    }

    // 已展示结果时，切换类型/排序/年份/月份立即重新搜索，不用再点“搜索”
    LaunchedEffect(state.searchType, state.sort, state.year, state.month) {
        if (state.resultsVisible && state.query.isNotBlank() &&
            state.appliedFilterKey != state.filterKey()
        ) {
            state.search()
        }
    }

    fun submit() {
        keyboard?.hide()
        val keyword = state.query.trim()
        val jm = JM_ID_REGEX.matchEntire(keyword)
        if (jm != null) {
            state.query = ""
            nav.navigate(Routes.book(jm.groupValues[1]))
            return
        }
        scope.launch { state.search() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = { Text("输入关键词或 JM 编号搜索…") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { submit() }) {
                        Icon(Icons.Filled.Search, contentDescription = "搜索")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { filtersOpen = !filtersOpen }) {
                Icon(Icons.Filled.Tune, contentDescription = "高级搜索")
            }
        }
        if (filtersOpen) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SEARCH_TYPES.forEach { (label, value) ->
                        FilterChip(
                            selected = state.searchType == value,
                            onClick = { state.searchType = value },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SORTS.forEach { (label, value) ->
                        FilterChip(
                            selected = state.sort == value,
                            onClick = { state.sort = value },
                            label = { Text(label) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box {
                        AssistChip(
                            onClick = { yearMenu = true },
                            label = { Text(if (state.year.isBlank()) "全部年份" else state.year) },
                        )
                        DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                            DropdownMenuItem(text = { Text("全部年份") }, onClick = {
                                state.year = ""; yearMenu = false
                            })
                            for (year in currentYear() downTo 2010) {
                                DropdownMenuItem(text = { Text("$year") }, onClick = {
                                    state.year = year.toString(); yearMenu = false
                                })
                            }
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(2.dp))
                    Box {
                        AssistChip(
                            onClick = { monthMenu = true },
                            label = { Text(if (state.month.isBlank()) "全部月份" else "${state.month} 月") },
                        )
                        DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                            DropdownMenuItem(text = { Text("全部月份") }, onClick = {
                                state.month = ""; monthMenu = false
                            })
                            MONTHS.forEach { m ->
                                DropdownMenuItem(text = { Text("$m 月") }, onClick = {
                                    state.month = m; monthMenu = false
                                })
                            }
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    TextButton(onClick = { submit() }) { Text("搜索") }
                }
            }
        }

        if (!state.resultsVisible) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                if (history.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text("搜索历史", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { AppGraph.db.searchHistoryDao().clear() } }) {
                            Text("清空")
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        history.take(20).forEach { item ->
                            AssistChip(
                                onClick = {
                                    state.query = item.text
                                    submit()
                                },
                                label = { Text(item.text, maxLines = 1) },
                            )
                        }
                    }
                }
                if (state.hotTags.isNotEmpty()) {
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
                    Text("热门标签", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        state.hotTags.take(30).forEach { tag ->
                            AssistChip(
                                onClick = {
                                    state.query = tag
                                    state.searchType = "tag"
                                    submit()
                                },
                                label = { Text(tag, maxLines = 1) },
                            )
                        }
                    }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Text(
                    "搜索提示：支持“全彩 +人妻”“全彩 -人妻”等组合；输入 JM 号可直接打开漫画。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val loader = state.results
            RefreshableBox(
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    loader.isLoading && loader.items.isEmpty() -> SkeletonBookGrid()
                    loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                    loader.items.isEmpty() && loader.loadedOnce -> EmptyView("没有找到相关漫画")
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
}

private fun currentYear(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
