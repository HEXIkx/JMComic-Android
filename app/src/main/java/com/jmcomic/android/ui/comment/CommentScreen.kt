package com.jmcomic.android.ui.comment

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.jmcomic.android.core.model.Comment
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.AutoPagerFooter
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.RefreshableBox
import com.jmcomic.android.ui.common.SkeletonRows
import com.jmcomic.android.ui.common.rememberRefreshAction
import com.jmcomic.android.ui.common.PageSlice
import com.jmcomic.android.ui.common.PagedLoader
import com.jmcomic.android.ui.common.userMessage
import kotlinx.coroutines.launch

private val COMMENT_MODES = listOf(
    "全部" to "all",
    "漫画" to "manhua",
    "聊天" to "chat",
)

class CommentListState(
    private val bookId: String?,
    private val mine: Boolean,
) {
    var mode by mutableStateOf("manhua")
        internal set
    val loader = PagedLoader<Comment> { page ->
        val pageData = if (mine) {
            AppGraph.comment.myComments(page)
        } else {
            AppGraph.comment.bookComments(bookId.orEmpty(), mode, page)
        }
        val hasMore = pageData.comments.isNotEmpty() && (pageData.total <= 0 || page * 20 < pageData.total)
        PageSlice(pageData.comments, hasMore)
    }
}

@Composable
fun CommentListScreen(
    nav: NavController,
    title: String,
    bookId: String?,
    mine: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val state = remember(bookId, mine) { CommentListState(bookId, mine) }
    val session by AppGraph.auth.state.collectAsState()
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    var sending by remember { mutableStateOf(false) }

    // 只用一个 effect：两个 LaunchedEffect 同时 refresh 会让旧请求占住 isLoading，
    // 表现为一直“加载中…”。
    LaunchedEffect(state.mode) { state.loader.refresh() }
    val (refreshing, onRefresh) = rememberRefreshAction { state.loader.refresh() }

    Scaffold(
        topBar = { JmTopBar(title, onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!mine) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    COMMENT_MODES.forEach { (label, value) ->
                        FilterChip(
                            selected = state.mode == value,
                            onClick = { state.mode = value },
                            label = { Text(label) },
                        )
                    }
                }
            }
            val loader = state.loader
            RefreshableBox(
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                when {
                    loader.isLoading && loader.items.isEmpty() -> SkeletonRows()
                    loader.error != null && loader.items.isEmpty() -> ErrorView(loader.error!!) { }
                    loader.items.isEmpty() && loader.loadedOnce -> EmptyView("暂无评论")
                    loader.items.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                        items(loader.items, key = { it.id.ifBlank { it.hashCode().toString() } }) { comment ->
                            CommentCard(
                                comment = comment,
                                onReply = if (bookId != null) {
                                    { replyTo = comment }
                                } else {
                                    null
                                },
                            )
                            HorizontalDivider(Modifier.padding(start = 56.dp))
                        }
                        item { AutoPagerFooter(loader) { } }
                    }
                }
            }
            if (bookId != null && !mine) {
                replyTo?.let { reply ->
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "回复 ${reply.name}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { replyTo = null }) { Text("取消") }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("发一条评论…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 4,
                    )
                    IconButton(
                        enabled = !sending && text.isNotBlank(),
                        onClick = {
                            if (session == null) {
                                scope.launch { snackbar.showSnackbar("请先登录") }
                                nav.navigate(com.jmcomic.android.ui.navigation.Routes.LOGIN)
                                return@IconButton
                            }
                            scope.launch {
                                sending = true
                                try {
                                    val msg = AppGraph.comment.sendComment(
                                        bookId = bookId,
                                        content = text,
                                        commentId = replyTo?.id.orEmpty(),
                                    )
                                    text = ""
                                    replyTo = null
                                    snackbar.showSnackbar(msg.ifBlank { "发送成功" })
                                    state.loader.refresh()
                                } catch (t: Throwable) {
                                    snackbar.showSnackbar("发送失败：${t.userMessage()}")
                                } finally {
                                    sending = false
                                }
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentCard(comment: Comment, onReply: (() -> Unit)?) {
    val settings by AppGraph.settings.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val avatar = if (comment.headUrl.isNotBlank()) {
                JmImageUrls.image(comment.headUrl, settings, AppGraph.config)
            } else {
                ""
            }
            if (avatar.isNotBlank()) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(CircleShape),
                )
            } else {
                Box(
                    Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(comment.name.take(1)) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(comment.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${comment.levelName} ${comment.date}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onReply != null) {
                TextButton(onClick = onReply) { Text("回复") }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(comment.content, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "❤ ${comment.likes}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (comment.linkBookName.isNotBlank() && comment.linkBookId.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "来自 ${comment.linkBookName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
        if (comment.subComments.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(8.dp),
            ) {
                val shown = if (expanded) comment.subComments else comment.subComments.take(3)
                shown.forEach { sub ->
                    Text(
                        "${sub.name}：${sub.content}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                if (comment.subComments.size > 3) {
                    Text(
                        if (expanded) "收起" else "展开 ${comment.subComments.size} 条回复",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { expanded = !expanded },
                    )
                }
            }
        }
    }
}
