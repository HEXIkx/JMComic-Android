package com.jmcomic.android.ui.download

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.data.db.DownloadTaskEntity
import com.jmcomic.android.data.repo.DownloadStatus
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

class DownloadScreenState

internal fun statusText(raw: String): String = when (DownloadStatus.from(raw)) {
    DownloadStatus.Waiting -> "等待中"
    DownloadStatus.Reading -> "读取详情"
    DownloadStatus.ReadingEps -> "读取章节"
    DownloadStatus.ReadingPicture -> "解析图片"
    DownloadStatus.Downloading -> "下载中"
    DownloadStatus.Success -> "已完成"
    DownloadStatus.Pause -> "已暂停"
    DownloadStatus.Error -> "出错"
}

private fun isFinished(raw: String): Boolean = DownloadStatus.from(raw) == DownloadStatus.Success

@Composable
fun DownloadScreen(nav: NavController, state: DownloadScreenState) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val tasks by AppGraph.downloads.tasks.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var actionTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }

    val filtered = tasks.filter { task ->
        val matchFilter = when (filter) {
            1 -> !isFinished(task.status)
            2 -> isFinished(task.status)
            else -> true
        }
        val text = "${task.bookId} ${task.title}".lowercase()
        matchFilter && (query.isBlank() || text.contains(query.lowercase()))
    }

    Scaffold(
        topBar = {
            JmTopBar(
                title = "下载（${tasks.size}）",
                actions = {
                    IconButton(onClick = { nav.navigate(Routes.BATCH_DOWNLOAD) }) {
                        Icon(Icons.Filled.PlaylistAdd, contentDescription = "批量下载")
                    }
                    IconButton(onClick = { nav.navigate(Routes.DOWNLOAD_FORMAT) }) {
                        Icon(Icons.Filled.Tune, contentDescription = "格式转换")
                    }
                    IconButton(onClick = { AppGraph.downloads.resumeAll() }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "全部开始")
                    }
                    IconButton(onClick = { AppGraph.downloads.pauseAll() }) {
                        Icon(Icons.Filled.Pause, contentDescription = "全部暂停")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("全部", "未完成", "已完成").forEachIndexed { index, label ->
                    FilterChip(
                        selected = filter == index,
                        onClick = { filter = index },
                        label = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索标题或 JM 号…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
            if (filtered.isEmpty()) {
                EmptyView(if (tasks.isEmpty()) "还没有下载任务" else "没有匹配的下载任务")
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.bookId }) { task ->
                        DownloadTaskRow(
                            task = task,
                            onClick = { nav.navigate(Routes.downloadDetail(task.bookId)) },
                            onLongClick = { actionTask = task },
                        )
                        HorizontalDivider(Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }

    actionTask?.let { task ->
        AlertDialog(
            onDismissRequest = { actionTask = null },
            title = { Text(task.title.ifBlank { "JM${task.bookId}" }) },
            text = {
                Column {
                    val status = DownloadStatus.from(task.status)
                    if (status == DownloadStatus.Pause || status == DownloadStatus.Error) {
                        TextButton(onClick = {
                            scope.launch { AppGraph.downloads.resume(task.bookId) }
                            actionTask = null
                        }) { Text("开始下载") }
                    } else {
                        TextButton(onClick = {
                            scope.launch { AppGraph.downloads.pause(task.bookId) }
                            actionTask = null
                        }) { Text("暂停下载") }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            AppGraph.downloads.deleteRecord(task.bookId, deleteFiles = false)
                            scope.launch { snackbar.showSnackbar("已删除记录（文件保留）") }
                        }
                        actionTask = null
                    }) { Text("删除记录（保留文件）") }
                    TextButton(onClick = {
                        scope.launch {
                            AppGraph.downloads.deleteRecord(task.bookId, deleteFiles = true)
                            scope.launch { snackbar.showSnackbar("已删除记录和文件") }
                        }
                        actionTask = null
                    }) { Text("删除记录和文件") }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString("JM${task.bookId}"))
                        scope.launch { snackbar.showSnackbar("已复制 JM 号") }
                        actionTask = null
                    }) { Text("复制 JM 号") }
                }
            },
            confirmButton = { TextButton(onClick = { actionTask = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun DownloadTaskRow(task: DownloadTaskEntity, onClick: () -> Unit, onLongClick: () -> Unit) {
    val progress = if (task.totalPics > 0) {
        (task.donePics.toFloat() / task.totalPics).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    task.title.ifBlank { "JM${task.bookId}" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "JM${task.bookId} · ${statusText(task.status)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${task.doneEps}/${task.totalEps} 章",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(4.dp),
        )
        Text(
            "${task.donePics}/${task.totalPics} 张" + if (task.message.isNotBlank()) " · ${task.message}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
