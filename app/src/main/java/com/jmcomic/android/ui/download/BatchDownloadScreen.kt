package com.jmcomic.android.ui.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.userMessage
import kotlinx.coroutines.launch

private class BatchItem(val id: String) {
    var book: Book? = null
    var error: String = ""
    var selected: Boolean = true
}

private fun parseIds(text: String): List<String> {
    val regex = Regex("(?i)(?:jm)?(\\d{3,9})")
    return regex.findAll(text)
        .map { it.groupValues[1] }
        .distinct()
        .toList()
}

@Composable
fun BatchDownloadScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<BatchItem>() }
    var loading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf("") }

    fun loadInfos() {
        val ids = parseIds(input)
        if (ids.isEmpty()) {
            scope.launch { snackbar.showSnackbar("请输入 JM 号（每行一个或用逗号分隔）") }
            return
        }
        scope.launch {
            loading = true
            items.clear()
            ids.forEach { id -> items.add(BatchItem(id)) }
            items.forEachIndexed { index, item ->
                status = "获取信息 ${index + 1}/${items.size}"
                progress = (index + 1f) / items.size
                val detail = runCatching { AppGraph.book.detail(item.id) }.getOrNull()
                if (detail != null) {
                    item.book = detail.book
                    AppGraph.bookCache[detail.book.id] = detail.book
                } else {
                    item.error = "获取失败"
                }
            }
            status = ""
            loading = false
        }
    }

    fun downloadSelected(allChapters: Boolean) {
        val selected = items.filter { it.selected && it.book != null }
        if (selected.isEmpty()) {
            scope.launch { snackbar.showSnackbar("请先获取信息并选择书籍") }
            return
        }
        scope.launch {
            loading = true
            selected.forEachIndexed { index, item ->
                val book = item.book ?: return@forEachIndexed
                status = "加入队列 ${index + 1}/${selected.size}"
                progress = (index + 1f) / selected.size
                val indexes = if (allChapters) book.eps.indices.toList() else listOf(0)
                AppGraph.downloads.enqueue(book, indexes)
            }
            status = ""
            loading = false
            snackbar.showSnackbar("已加入 ${selected.size} 本")
        }
    }

    Scaffold(
        topBar = { JmTopBar("批量下载", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("输入 JM 号 / 链接（支持多行）") },
                placeholder = { Text("JM123456\nhttps://18comic.vip/album/123456/") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !loading, onClick = { loadInfos() }) { Text("获取信息") }
                OutlinedButton(onClick = { items.clear(); input = "" }) { Text("清空") }
                OutlinedButton(onClick = {
                    val ids = items.filter { it.selected }.map { it.id }
                    clipboard.setText(AnnotatedString(ids.joinToString("\r\n") { "JM$it" }))
                    scope.launch { snackbar.showSnackbar("已导出 ${ids.size} 个 JM 号") }
                }) { Text("导出 JM 号") }
            }
            if (loading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(status, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { items.forEach { it.selected = true } }) { Text("全选") }
                TextButton(onClick = { items.forEach { it.selected = false } }) { Text("全不选") }
                Spacer(Modifier.weight(1f))
                Text("${items.count { it.selected && it.book != null }}/${items.size}", style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn(Modifier.weight(1f)) {
                items(items, key = { it.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = item.selected,
                            onCheckedChange = { item.selected = it },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.book?.title ?: "JM${item.id}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when {
                                    item.error.isNotBlank() -> item.error
                                    item.book != null -> "JM${item.book!!.id} · ${item.book!!.eps.size} 章"
                                    else -> "JM${item.id} · 待获取"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item.book?.let { book ->
                            TextButton(onClick = { nav.navigate(com.jmcomic.android.ui.navigation.Routes.book(book.id)) }) {
                                Text("详情")
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(enabled = !loading, onClick = { downloadSelected(true) }) { Text("下载全本") }
                OutlinedButton(enabled = !loading, onClick = { downloadSelected(false) }) { Text("下载首章") }
                OutlinedButton(enabled = !loading, onClick = {
                    val selected = items.filter { it.selected && it.book != null }
                    scope.launch {
                        snackbar.showSnackbar("请先到「网络存储」添加存储，再批量上传")
                    }
                }) { Text("上传 NAS") }
            }
        }
    }
}
