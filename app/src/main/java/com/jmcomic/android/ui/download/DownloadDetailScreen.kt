package com.jmcomic.android.ui.download

import androidx.compose.foundation.clickable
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
import com.jmcomic.android.ui.nas.nasProtocolName
import com.jmcomic.android.ui.download.statusText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.data.repo.DownloadStatus
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.ConfirmDialog
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

@Composable
fun DownloadDetailScreen(nav: NavController, bookId: String) {
    val scope = rememberCoroutineScope()
    val tasks by AppGraph.downloads.tasks.collectAsState()
    val task = tasks.firstOrNull { it.bookId == bookId }
    val epsFlow = remember(bookId) { AppGraph.db.downloadDao().observeEps(bookId) }
    val eps by epsFlow.collectAsState(initial = emptyList())
    var confirmDelete by remember { mutableStateOf(false) }
    var uploadProfile by remember { mutableStateOf<com.jmcomic.android.data.db.NasProfileEntity?>(null) }
    var showUploadPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            JmTopBar(
                title = task?.title?.ifBlank { "JM$bookId" } ?: "JM$bookId",
                onBack = { nav.popBackStack() },
                actions = {
                    val status = task?.let { DownloadStatus.from(it.status) }
                    if (status == DownloadStatus.Pause || status == DownloadStatus.Error) {
                        IconButton(onClick = { scope.launch { AppGraph.downloads.resume(bookId) } }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "开始")
                        }
                    } else {
                        IconButton(onClick = { scope.launch { AppGraph.downloads.pause(bookId) } }) {
                            Icon(Icons.Filled.Pause, contentDescription = "暂停")
                        }
                    }
                    IconButton(onClick = { showUploadPicker = true }) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = "上传到 NAS")
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除")
                    }
                },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (task == null) {
                EmptyView("下载记录不存在")
            } else {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    val progress = if (task.totalPics > 0) {
                        task.donePics.toFloat() / task.totalPics
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "章节 ${task.doneEps}/${task.totalEps} · 图片 ${task.donePics}/${task.totalPics}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (task.message.isNotBlank()) {
                        Text(task.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        "保存目录：${task.saveRoot.ifBlank { AppGraph.storage.rootPathLabel() }}/commies/${task.bookDirName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
                LazyColumn(Modifier.fillMaxSize()) {
                    items(eps, key = { it.epsId }) { epsItem ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    nav.navigate(Routes.reader(bookId, epsItem.epsIndex, 0))
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(epsItem.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${epsItem.doneCount}/${epsItem.picCount} 张 · ${statusText(epsItem.status)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (epsItem.status == DownloadStatus.Success.name) {
                                Text("已下载", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 14.dp))
                    }
                }
            }
        }
    }

    if (showUploadPicker) {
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
                                uploadProfile = profile
                            }) {
                                Text("${profile.name}（${nasProtocolName(profile.protocol)}）")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUploadPicker = false }) { Text("关闭") } },
        )
    }
    uploadProfile?.let { profile ->
        androidx.compose.runtime.LaunchedEffect(profile.id, bookId) {
            val epsIds = eps.filter { it.status == DownloadStatus.Success.name }.map { it.epsId }
            if (epsIds.isEmpty()) {
                uploadProfile = null
                return@LaunchedEffect
            }
            val book = AppGraph.bookCache[bookId] ?: runCatching { AppGraph.book.detail(bookId).book }.getOrNull()
            if (book != null) {
                val useCbz = profile.optionsJson.contains("\"package\":\"cbz\"")
                val result = AppGraph.nas.uploadBook(profile, book, epsIds, useCbz) { text ->
                    // 进度通过状态提示，简单场景下直接忽略
                }
                uploadProfile = null
            } else {
                uploadProfile = null
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "删除下载",
            text = "删除记录和已下载文件？此操作不可恢复。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    AppGraph.downloads.deleteRecord(bookId, deleteFiles = true)
                    confirmDelete = false
                    nav.popBackStack()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
