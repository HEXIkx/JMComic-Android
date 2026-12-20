package com.jmcomic.android.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** 列表页统一下拉刷新容器：刷新期间保留旧内容，完成后由调用方自行替换数据。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        content = content,
    )
}

/** 便捷封装：内部维护 refreshing 状态与协程作用域。 */
@Composable
fun rememberRefreshAction(refresh: suspend () -> Unit): Pair<Boolean, () -> Unit> {
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val trigger: () -> Unit = {
        if (!refreshing) {
            refreshing = true
            scope.launch {
                try {
                    refresh()
                } finally {
                    refreshing = false
                }
            }
        }
    }
    return refreshing to trigger
}
