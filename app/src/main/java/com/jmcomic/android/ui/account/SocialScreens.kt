package com.jmcomic.android.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.JmNotification
import com.jmcomic.android.core.model.TagFavorite
import com.jmcomic.android.core.model.TrackingItem
import com.jmcomic.android.core.util.HtmlText
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.RefreshableBox
import com.jmcomic.android.ui.common.rememberRefreshAction
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

@Composable
fun NotificationsScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<JmNotification>>(emptyList()) }

    suspend fun reload() {
        loading = true
        error = null
        try {
            items = AppGraph.social.notifications().items
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }
    val (refreshing, onRefresh) = rememberRefreshAction { reload() }

    Scaffold(
        topBar = {
            JmTopBar(
                "通知",
                onBack = { nav.popBackStack() },
                actions = {
                    TextButton(onClick = {
                        scope.launch {
                            runCatching {
                                items.filter { !it.read }.forEach {
                                    AppGraph.social.markNotification(it.id, true)
                                }
                                reload()
                            }
                        }
                    }) { Text("全部已读") }
                },
            )
        },
    ) { padding ->
        RefreshableBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                loading && items.isEmpty() -> LoadingView()
                error != null && items.isEmpty() -> ErrorView(error!!) { scope.launch { reload() } }
                items.isEmpty() -> EmptyView("暂无通知")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(items, key = { it.id + it.time }) { item ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!item.read) {
                                        scope.launch {
                                            runCatching { AppGraph.social.markNotification(item.id, true) }
                                            items = items.map { if (it.id == item.id) it.copy(read = true) else it }
                                        }
                                    }
                                }
                                .padding(16.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.title.ifBlank { "通知" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (item.read) FontWeight.Normal else FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!item.read) {
                                    Text("未读", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            val content = HtmlText.plainText(item.content)
                            if (content.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(content, style = MaterialTheme.typography.bodySmall)
                            }
                            if (item.time.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(item.time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun TrackingScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<TrackingItem>>(emptyList()) }

    suspend fun reload() {
        loading = true
        error = null
        try {
            items = AppGraph.social.trackingList().items
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }
    val (refreshing, onRefresh) = rememberRefreshAction { reload() }

    Scaffold(topBar = { JmTopBar("连载跟踪", onBack = { nav.popBackStack() }) }) { padding ->
        RefreshableBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                loading && items.isEmpty() -> LoadingView()
                error != null && items.isEmpty() -> ErrorView(error!!) { scope.launch { reload() } }
                items.isEmpty() -> EmptyView("还没有跟踪的连载")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(items, key = { it.id }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { nav.navigate(Routes.book(item.id)) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name.ifBlank { "JM${item.id}" }, style = MaterialTheme.typography.titleSmall)
                                if (item.updateAt.isNotBlank()) {
                                    Text(
                                        "更新于 ${item.updateAt}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text("查看", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun TagFavoritesScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tags by remember { mutableStateOf<List<TagFavorite>>(emptyList()) }
    var input by remember { mutableStateOf("") }

    suspend fun reload() {
        loading = true
        error = null
        try {
            tags = AppGraph.social.tagFavorites()
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    Scaffold(topBar = { JmTopBar("收藏标签", onBack = { nav.popBackStack() }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("输入标签名") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    val value = input.trim()
                    if (value.isNotBlank()) {
                        scope.launch {
                            runCatching { AppGraph.social.updateTags("add", listOf(value)) }
                                .onSuccess { input = ""; reload() }
                                .onFailure { error = it.userMessage() }
                        }
                    }
                }) { Text("添加") }
            }
            Spacer(Modifier.height(8.dp))
            when {
                loading && tags.isEmpty() -> LoadingView()
                error != null && tags.isEmpty() -> ErrorView(error!!) { scope.launch { reload() } }
                tags.isEmpty() -> EmptyView("还没有收藏标签")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(tags, key = { it.tag }) { tag ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(onClick = {
                                com.jmcomic.android.ui.search.SearchLauncher.pending = tag.tag
                                com.jmcomic.android.ui.search.SearchLauncher.pendingType = "tag"
                                nav.popBackStack(Routes.ROOT, false)
                            }, label = { Text(tag.tag) })
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { AppGraph.social.updateTags("remove", listOf(tag.tag)) }
                                    reload()
                                }
                            }) { Text("删除") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
