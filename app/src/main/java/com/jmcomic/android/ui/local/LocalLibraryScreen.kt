package com.jmcomic.android.ui.local

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.jmcomic.android.data.db.LocalBookEntity
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.RefreshableBox
import com.jmcomic.android.ui.common.rememberRefreshAction
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LocalLibraryScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val allBooks by AppGraph.localLibrary.observe().collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(0) }
    var showImport by remember { mutableStateOf(false) }
    var epsParent by remember { mutableStateOf<LocalBookEntity?>(null) }
    var actionBook by remember { mutableStateOf<LocalBookEntity?>(null) }
    var categories by remember { mutableStateOf<List<Pair<String, Set<String>>>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("") }

    suspend fun reloadCategories() {
        categories = AppGraph.localLibrary.categories()
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { reloadCategories() }
    val (refreshing, onRefresh) = rememberRefreshAction { reloadCategories() }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = AppGraph.localLibrary.importSingleFolder(uri)
                snackbar.showSnackbar(if (count > 0) "已导入目录" else "目录中没有图片")
                reloadCategories()
            }
        }
    }
    val batchLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                snackbar.showSnackbar("正在扫描目录…")
                val count = AppGraph.localLibrary.importBatch(uri)
                snackbar.showSnackbar("已导入 $count 本")
                reloadCategories()
            }
        }
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val count = AppGraph.localLibrary.importZip(uri)
                snackbar.showSnackbar(if (count > 0) "已导入压缩包" else "压缩包中没有图片")
                reloadCategories()
            }
        }
    }

    val parentBooks = allBooks.filter { it.mainId == it.id }
    val filtered = parentBooks.filter { book ->
        val matchQuery = query.isBlank() ||
            book.title.contains(query, true) || book.id.contains(query, true)
        val matchCategory = selectedCategory.isBlank() ||
            categories.firstOrNull { it.first == selectedCategory }?.second?.contains(book.id) == true
        matchQuery && matchCategory
    }.sortedWith(
        when (sort) {
            1 -> compareByDescending { it.addTime }
            else -> compareByDescending { it.lastReadTime }
        }
    )

    Scaffold(
        topBar = {
            JmTopBar(
                title = "本地漫画（${parentBooks.size}）",
                onBack = { nav.popBackStack() },
                actions = {
                    IconButton(onClick = { showImport = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "导入")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索本地漫画标题…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = selectedCategory.isBlank(), onClick = { selectedCategory = "" }, label = { Text("全部") })
                categories.forEach { (name, _) ->
                    FilterChip(
                        selected = selectedCategory == name,
                        onClick = { selectedCategory = name },
                        label = { Text(name) },
                    )
                }
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = sort == 0,
                    onClick = { sort = 0 },
                    label = { Text("最近阅读") },
                )
                FilterChip(
                    selected = sort == 1,
                    onClick = { sort = 1 },
                    label = { Text("添加时间") },
                )
            }
            RefreshableBox(
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f),
            ) {
            if (filtered.isEmpty()) {
                EmptyView("还没有导入本地漫画，点击右上角 + 导入")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(com.jmcomic.android.ui.common.bookGridColumns()),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { book ->
                        LocalBookCard(
                            book = book,
                            onClick = {
                                scope.launch {
                                    val children = AppGraph.localLibrary.epsOf(book.id)
                                    if (children.isNotEmpty()) {
                                        epsParent = book
                                    } else {
                                        nav.navigate(Routes.readerLocal(book.id, 0, book.lastIndex))
                                    }
                                }
                            },
                            onLongClick = { actionBook = book },
                        )
                    }
                }
            }
            }
        }
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("导入本地漫画") },
            text = {
                Column {
                    TextButton(onClick = { showImport = false; folderLauncher.launch(null) }) {
                        Text("导入单本目录（按一本处理）")
                    }
                    TextButton(onClick = { showImport = false; batchLauncher.launch(null) }) {
                        Text("批量导入目录（每个子目录一本书）")
                    }
                    TextButton(onClick = { showImport = false; zipLauncher.launch(arrayOf("application/zip", "application/x-cbz", "*/*")) }) {
                        Text("导入 ZIP / CBZ")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showImport = false }) { Text("关闭") } },
        )
    }

    epsParent?.let { parent ->
        var eps by remember(parent.id) { mutableStateOf<List<LocalBookEntity>>(emptyList()) }
        androidx.compose.runtime.LaunchedEffect(parent.id) {
            eps = AppGraph.localLibrary.epsOf(parent.id)
        }
        AlertDialog(
            onDismissRequest = { epsParent = null },
            title = { Text(parent.title) },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    items(eps, key = { it.id }) { ep ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                epsParent = null
                                nav.navigate(Routes.readerLocal(ep.id, 0, ep.lastIndex))
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(ep.title, modifier = Modifier.weight(1f))
                            Text("${ep.picCnt} 张", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { epsParent = null }) { Text("关闭") } },
        )
    }

    actionBook?.let { book ->
        var newCategory by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { actionBook = null },
            title = { Text(book.title) },
            text = {
                Column {
                    Text(
                        "共 ${book.picCnt} 张 · 最近阅读 ${if (book.lastReadTime > 0) "是" else "否"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("分类", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TextButton(onClick = {
                            scope.launch {
                                AppGraph.localLibrary.addCategory(newCategory.ifBlank { "默认" }, book.id)
                                reloadCategories()
                                actionBook = null
                                snackbar.showSnackbar("已添加分类")
                            }
                        }) { Text("添加到：") }
                        OutlinedTextField(
                            value = newCategory,
                            onValueChange = { newCategory = it },
                            placeholder = { Text("分类名") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TextButton(onClick = {
                        scope.launch {
                            AppGraph.localLibrary.deleteBooks(listOf(book.id))
                            actionBook = null
                            snackbar.showSnackbar("已从本地库移除（不删除原文件）")
                            reloadCategories()
                        }
                    }) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Text("从本地库移除")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionBook = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun LocalBookCard(book: LocalBookEntity, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (book.cover.isNotBlank()) {
                AsyncImage(
                    model = File(book.cover),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Filled.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Text(
            book.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (book.lastReadTime > 0) {
            Text(
                "继续阅读",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
