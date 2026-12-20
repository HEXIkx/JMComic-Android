package com.jmcomic.android.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavController
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.CategoryPage
import com.jmcomic.android.core.model.WeekCategory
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

private val SORTS = listOf(
    "最新" to "mr",
    "总排行" to "mv",
    "月排行" to "mv_m",
    "周排行" to "mv_w",
    "日排行" to "mv_t",
    "最多图片" to "mp",
    "最多爱心" to "tf",
)

private val WEEK_TYPES = listOf("日漫" to "manga", "韩漫" to "hanman", "其他" to "another")

private val TIME_OPTIONS = listOf("全部" to "a", "今日" to "t", "本周" to "w", "本月" to "m")

class ExploreScreenState {
    var tab by mutableIntStateOf(0)

    var categoryPage by mutableStateOf<CategoryPage?>(null)
        internal set
    var categoriesError by mutableStateOf<String?>(null)
        internal set
    var categoriesLoading by mutableStateOf(false)
        internal set
    private var categoriesLoaded = false
    private var categoriesBusy = false

    /** 0 = 分类汇总（热词/主题），1..n = 第 n 个分类。 */
    var categoryTab by mutableIntStateOf(0)
    var selectedSubCategory by mutableStateOf("")
    var sort by mutableStateOf("mr")
    /** 时间范围：a=全部、t=今日、w=本周、m=本月（o=排序_时间）。 */
    var timeOption by mutableStateOf("a")
    internal var gridKey by mutableIntStateOf(0)

    /**
     * /categories/filter 的 c 参数是**分类 slug**（桌面端 GetSlug：大类 slug，
     * 选子分类时为 "大类slug_子类slug"），不是数字 CID。传 CID 会被服务端忽略，
     * 结果就总是返回默认最新列表。
     */
    fun currentFilterSlug(): String {
        val page = categoryPage ?: return "0"
        if (categoryTab <= 0) return "0"
        val category = page.categories.getOrNull(categoryTab - 1) ?: return "0"
        val base = category.slug.ifBlank { category.id }
        val sub = category.subCategories.firstOrNull { it.id == selectedSubCategory }
        return when {
            sub == null -> base
            sub.slug.isNotBlank() -> "${base}_${sub.slug}"
            else -> base
        }
    }

    val grid = PagedLoader<Book> { page ->
        val settings = AppGraph.settings.current()
        val category = currentFilterSlug()
        val items = AppGraph.catalog.categoryFilter(category, sort, page, timeOption).books
            .absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
        PageSlice(items, items.isNotEmpty() && page < 999)
    }

    var hotTags by mutableStateOf<List<String>>(emptyList())
        internal set
    private var hotLoaded = false
    private var hotBusy = false

    suspend fun ensureHotTags() {
        if (hotLoaded || hotBusy) return
        hotBusy = true
        try {
            hotTags = runCatching { AppGraph.catalog.hotTags() }.getOrDefault(emptyList())
            hotLoaded = true
        } finally {
            hotBusy = false
        }
    }

    var weekType by mutableIntStateOf(0)
    var weekCategories by mutableStateOf<List<WeekCategory>>(emptyList())
        internal set
    var weekLoading by mutableStateOf(false)
        internal set
    var weekError by mutableStateOf<String?>(null)
        internal set
    var selectedWeek by mutableStateOf("")
        internal set
    private var weekLoaded = false
    private var weekBusy = false

    val weekBooks = PagedLoader<Book> { _ ->
        val settings = AppGraph.settings.current()
        val cats = weekCategories
        val id = selectedWeek.ifBlank { cats.firstOrNull()?.id.orEmpty() }
        val type = WEEK_TYPES[weekType.coerceIn(0, WEEK_TYPES.lastIndex)].second
        if (id.isBlank()) {
            PageSlice(emptyList(), false)
        } else {
            val items = AppGraph.catalog.weekFilter(id, type, 0)
                .absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
            PageSlice(items, false)
        }
    }

    suspend fun ensureCategories() {
        if (categoriesLoaded || categoriesBusy) return
        categoriesBusy = true
        categoriesLoading = true
        categoriesError = null
        try {
            categoryPage = AppGraph.catalog.categories()
            categoriesLoaded = true
        } catch (t: Throwable) {
            categoriesError = t.userMessage()
        } finally {
            categoriesBusy = false
            categoriesLoading = false
        }
    }

    suspend fun refreshCategories() {
        categoriesLoaded = false
        ensureCategories()
    }

    suspend fun refreshWeek() {
        weekLoaded = false
        ensureWeek()
    }

    suspend fun ensureWeek() {
        if (weekLoaded || weekBusy) return
        weekBusy = true
        weekLoading = true
        weekError = null
        try {
            weekCategories = AppGraph.catalog.weekCategories()
            if (selectedWeek.isBlank()) selectedWeek = weekCategories.firstOrNull()?.id.orEmpty()
            weekLoaded = true
        } catch (t: Throwable) {
            weekError = t.userMessage()
        } finally {
            weekBusy = false
            weekLoading = false
        }
    }
}

@Composable
fun ExploreScreen(nav: NavController, state: ExploreScreenState) {
    val settings by AppGraph.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        state.ensureCategories()
        state.ensureWeek()
    }
    val (refreshing, onRefresh) = rememberRefreshAction {
        if (state.tab == 0) {
            state.refreshCategories()
            state.grid.refresh()
        } else {
            state.refreshWeek()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            ScrollableTabRow(
                selectedTabIndex = state.tab,
                edgePadding = 12.dp,
                divider = {},
                modifier = Modifier.weight(1f),
            ) {
                listOf("分类与排行", "每周必看").forEachIndexed { index, title ->
                    Tab(selected = state.tab == index, onClick = { state.tab = index }, text = { Text(title) })
                }
            }
            TextButton(onClick = {
                scope.launch {
                    val books = runCatching { AppGraph.catalog.randomRecommend() }.getOrDefault(emptyList())
                    val book = books.randomOrNull()
                    if (book != null) {
                        nav.navigate(Routes.book(book.id))
                    }
                }
            }) { Text("随机") }
        }
        RefreshableBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            if (state.tab == 0) {
                CategoryTab(nav, state, settings)
            } else {
                WeekTab(nav, state, settings)
            }
        }
    }
}

@Composable
private fun CategoryTab(
    nav: NavController,
    state: ExploreScreenState,
    settings: com.jmcomic.android.data.settings.AppSettings,
) {
    val scope = rememberCoroutineScope()
    val page = state.categoryPage
    val categories = page?.categories.orEmpty()
    LaunchedEffect(state.categoryTab, state.selectedSubCategory, state.sort, state.timeOption) {
        val key = state.currentFilterSlug() + "|" + state.selectedSubCategory + "|" + state.sort + "|" + state.timeOption
        if (state.gridKey != key.hashCode()) {
            state.gridKey = key.hashCode()
            state.grid.refresh()
        }
    }
    Column(Modifier.fillMaxSize()) {
        when {
            state.categoriesLoading && page == null -> LoadingView(text = "加载分类…")
            state.categoriesError != null && page == null -> ErrorView(state.categoriesError!!) {
                scope.launch { state.ensureCategories() }
            }
            page != null -> {
                ScrollableTabRow(
                    selectedTabIndex = state.categoryTab.coerceIn(0, categories.size),
                    edgePadding = 12.dp,
                    divider = {},
                ) {
                    Tab(
                        selected = state.categoryTab == 0,
                        onClick = { state.categoryTab = 0 },
                        text = { Text("分类") },
                    )
                    categories.forEachIndexed { index, category ->
                        Tab(
                            selected = state.categoryTab == index + 1,
                            onClick = {
                                state.categoryTab = index + 1
                                state.selectedSubCategory = ""
                            },
                            text = { Text(category.name, maxLines = 1) },
                        )
                    }
                }
                if (state.categoryTab == 0) {
                    CategorySummary(
                        state = state,
                        onKeyword = { word ->
                            com.jmcomic.android.ui.search.SearchLauncher.pending = word
                        },
                    )
                } else {
                    val current = categories.getOrNull(state.categoryTab - 1)
                    val subs = current?.subCategories.orEmpty()
                    if (subs.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                        ) {
                            FilterChip(
                                selected = state.selectedSubCategory.isBlank(),
                                onClick = { state.selectedSubCategory = "" },
                                label = { Text("全部") },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            subs.forEach { sub ->
                                FilterChip(
                                    selected = state.selectedSubCategory == sub.id,
                                    onClick = { state.selectedSubCategory = sub.id },
                                    label = { Text(sub.name) },
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        TIME_OPTIONS.forEach { (label, value) ->
                            FilterChip(
                                selected = state.timeOption == value,
                                onClick = { state.timeOption = value },
                                label = { Text(label) },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        SORTS.forEach { (label, value) ->
                            FilterChip(
                                selected = state.sort == value,
                                onClick = { state.sort = value },
                                label = { Text(label) },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                    }
                    val loader = state.grid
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
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySummary(
    state: ExploreScreenState,
    onKeyword: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { state.ensureHotTags() }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "热词",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.hotTags.forEach { tag ->
                    AssistChip(onClick = { onKeyword(tag) }, label = { Text(tag) })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        state.categoryPage?.blocks?.forEach { (title, words) ->
            item {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    words.forEach { word ->
                        AssistChip(onClick = { onKeyword(word) }, label = { Text(word) })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun WeekTab(
    nav: NavController,
    state: ExploreScreenState,
    settings: com.jmcomic.android.data.settings.AppSettings,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.weekType, state.selectedWeek, state.weekCategories) {
        if (state.weekCategories.isNotEmpty() && state.selectedWeek.isBlank()) {
            state.selectedWeek = state.weekCategories.first().id
        }
        state.weekBooks.refresh()
    }
    Column(Modifier.fillMaxSize()) {
        when {
            state.weekLoading && state.weekCategories.isEmpty() -> LoadingView(text = "加载每周必看…")
            state.weekError != null && state.weekCategories.isEmpty() -> ErrorView(state.weekError!!) {
                scope.launch { state.ensureWeek() }
            }
            else -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    WEEK_TYPES.forEachIndexed { index, (label, _) ->
                        FilterChip(
                            selected = state.weekType == index,
                            onClick = { state.weekType = index },
                            label = { Text(label) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                ) {
                    state.weekCategories.forEach { category ->
                        FilterChip(
                            selected = state.selectedWeek == category.id,
                            onClick = { state.selectedWeek = category.id },
                            label = { Text(category.time) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }
        }
        val loader = state.weekBooks
        Box(Modifier.fillMaxSize()) {
            when {
                loader.isLoading && loader.items.isEmpty() -> LoadingView()
                loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                loader.items.isEmpty() && loader.loadedOnce -> EmptyView()
                loader.items.isNotEmpty() -> BookGrid(
                    books = loader.items,
                    coverSizePercent = settings.CoverSize,
                    titleLine = settings.TitleLine,
                    showCategory = settings.NotCategoryShow != 0,
                    onBookClick = { nav.navigate(Routes.book(it.id)) },
                )
            }
        }
    }
}
