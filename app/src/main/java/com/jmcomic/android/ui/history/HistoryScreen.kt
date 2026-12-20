package com.jmcomic.android.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.data.db.HistoryEntity
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.AutoPagerFooter
import com.jmcomic.android.ui.common.BookGrid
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
import com.jmcomic.android.core.util.forbidFiltered
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val items by AppGraph.history.observe().collectAsState(initial = emptyList())
    var confirmClear by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<HistoryEntity?>(null) }

    Scaffold(
        topBar = {
            JmTopBar(
                title = "历史（${items.size}）",
                onBack = { nav.popBackStack() },
                actions = {
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "清空")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) { EmptyView("还没有阅读记录") }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(items, key = { it.bookId }) { item ->
                    HistoryRow(item) { nav.navigate(Routes.book(item.bookId)) }
                    HorizontalDivider(Modifier.padding(start = 96.dp))
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空历史") },
            text = { Text("只会删除阅读记录，不会删除已下载的漫画文件。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        AppGraph.history.clear()
                        snackbar.showSnackbar("已清空")
                        confirmClear = false
                    }
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(item.name.ifBlank { item.bookId }) },
            text = { Text("删除这条阅读记录？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        AppGraph.history.delete(item.bookId)
                        deleteTarget = null
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun HistoryRow(item: HistoryEntity, onClick: () -> Unit) {
    val settings by AppGraph.settings.state.collectAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = JmImageUrls.image(item.url.ifBlank { "/media/albums/${item.bookId}_3x4.jpg" }, settings, AppGraph.config),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 64.dp, height = 86.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name.ifBlank { "JM${item.bookId}" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "第 ${item.epsId} 话 · 第 ${item.picIndex + 1} 页",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatTime(item.tick),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatTime(tick: Long): String {
    if (tick <= 0) return ""
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(tick * 1000))
}

@Composable
fun RemoteHistoryScreen(nav: NavController) {
    val settings by AppGraph.settings.state.collectAsState()
    val session by AppGraph.auth.state.collectAsState()
    val loader = com.jmcomic.android.ui.navigation.ScreenStates.remoteHistory
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (session != null && loader.page == 0) loader.refresh()
    }
    val (refreshing, onRefresh) = rememberRefreshAction {
        if (session != null) loader.refresh()
    }
    Scaffold(topBar = { JmTopBar("观看记录", onBack = { nav.popBackStack() }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (session == null) {
                EmptyView("请先登录后查看观看记录")
            } else {
                RefreshableBox(
                    refreshing = refreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        loader.isLoading && loader.items.isEmpty() -> SkeletonBookGrid()
                        loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                        loader.items.isEmpty() && loader.loadedOnce -> EmptyView("暂无观看记录")
                        loader.items.isNotEmpty() -> BookGrid(
                            books = loader.items,
                            coverSizePercent = settings.CoverSize,
                            titleLine = settings.TitleLine,
                            showCategory = false,
                            onBookClick = { nav.navigate(Routes.book(it.id)) },
                            footer = { AutoPagerFooter(loader) { } },
                        )
                    }
                }
            }
        }
    }
}
