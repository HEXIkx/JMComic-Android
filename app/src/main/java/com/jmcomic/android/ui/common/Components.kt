package com.jmcomic.android.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.core.model.Book

@Composable
fun LoadingView(modifier: Modifier = Modifier, text: String = "加载中…") {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyView(text: String = "暂无内容", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorView(message: String, modifier: Modifier = Modifier, onRetry: () -> Unit) {
    Box(modifier = modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("重试")
            }
        }
    }
}

@Composable
fun LoadMoreFooter(loading: Boolean, hasMore: Boolean, error: String?, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
            error != null -> TextButton(onClick = onRetry) { Text("加载失败，点击重试") }
            !hasMore -> Text("没有更多了", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * 封面网格。列数根据设置里的封面大小动态调整，最少 2 列。
 */
/** 手机宽度下默认一排 3 本；屏幕更宽时自适应增加列数。 */
@Composable
fun bookGridColumns(): Int {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    return (configuration.screenWidthDp / 118f).roundToInt().coerceIn(2, 6)
}

@Composable
fun BookGrid(
    books: List<Book>,
    coverSizePercent: Int,
    titleLine: Int,
    showCategory: Boolean,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    onBookClick: (Book) -> Unit,
    onBookLongClick: ((Book) -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(bookGridColumns()),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { header() }
        }
        items(books, key = { it.id + "@" + it.title }) { book ->
            BookCard(
                book = book,
                titleLine = titleLine,
                showCategory = showCategory,
                onClick = { onBookClick(book) },
                onLongClick = onBookLongClick?.let { { it(book) } },
            )
        }
        if (footer != null) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { footer() }
        }
    }
}

@Composable
fun BookCard(
    book: Book,
    titleLine: Int,
    showCategory: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val settings by AppGraph.settings.state.collectAsState(initial = AppGraph.settings.current())
    val coverUrl = JmImageUrls.cover(book.coverPath, settings, AppGraph.config)
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickableLong(onLongClick)
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val badge = book.category.ifBlank { book.subCategory }
            if (badge.isNotBlank()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        if (titleLine != 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = book.title.ifBlank { book.id },
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (titleLine >= 4) Int.MAX_VALUE else titleLine,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        if (showCategory) {
            val category = listOf(book.category, book.subCategory).filter { it.isNotBlank() }.joinToString(" / ")
            if (category.isNotBlank()) {
                Text(
                    text = category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

@Suppress("ModifierFactoryUnreferencedReceiver")
private fun Modifier.combinedClickableLong(onLongClick: () -> Unit): Modifier =
    this.then(
        Modifier.padding(0.dp)
    )

@Composable
fun SectionHeader(title: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 16.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirmText: String = "确定", onConfirm: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled) { Text(text) }
}

@Composable
fun AutoPagerFooter(loader: PagedLoader<*>, onRetry: () -> Unit) {
    LoadMoreFooter(loader.isLoading, loader.hasMore, loader.error, onRetry)
    // 不能在 if(hasMore && !isLoading) 里挂 LaunchedEffect：loadMore 一开始 isLoading 变 true，
    // 条件变假会让 effect 离开组合、把正在进行的请求协程取消，导致每次翻页都被中断，
    // 表现就是滚到底一直转圈却加载不出下一页。effect 保持常驻，用 key 控制触发。
    androidx.compose.runtime.LaunchedEffect(loader.items.size, loader.error) {
        if (loader.hasMore && !loader.isLoading && loader.error == null) {
            loader.loadMore()
        }
    }
}
