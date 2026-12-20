package com.jmcomic.android.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.download.DownloadScreen
import com.jmcomic.android.ui.download.DownloadScreenState
import com.jmcomic.android.ui.explore.ExploreScreen
import com.jmcomic.android.ui.explore.ExploreScreenState
import com.jmcomic.android.ui.home.HomeScreen
import com.jmcomic.android.ui.home.HomeScreenState
import com.jmcomic.android.ui.mine.MineScreen
import com.jmcomic.android.ui.search.SearchScreen
import com.jmcomic.android.ui.search.SearchScreenState

private data class RootTab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    RootTab("首页", Icons.Filled.Home),
    RootTab("探索", Icons.Filled.Explore),
    RootTab("搜索", Icons.Filled.Search),
    RootTab("下载", Icons.Filled.Download),
    RootTab("我的", Icons.Filled.Person),
)

@Composable
fun RootScreen(nav: NavController) {
    val settings by AppGraph.settings.state.collectAsState()
    val context = LocalContext.current
    var showExitDialog by remember { mutableStateOf(false) }
    // 标签跳转时会新建一个 ROOT 页面，这里直接以搜索 Tab 作为初始页，避免先闪一下首页。
    var tab by rememberSaveable {
        mutableIntStateOf(
            if (com.jmcomic.android.ui.search.SearchLauncher.pending != null) 2 else 0
        )
    }
    // 返回规则：栈里还有上一页（如标签跳搜索前的详情页）先正常返回；
    // 其余 Tab 返回首页；只有首页再按返回才询问是否退出应用。
    BackHandler {
        when {
            nav.previousBackStackEntry != null -> nav.popBackStack()
            tab != 0 -> tab = 0
            else -> showExitDialog = true
        }
    }
    val homeState = ScreenStates.home
    val exploreState = ScreenStates.explore
    val searchState = ScreenStates.search
    val downloadState = ScreenStates.download
    // 分类页关键词点击 -> 切到搜索页并立即搜索。
    // 用稳定 key + snapshotFlow：搜索请求不能被 key 变化取消（否则会抛 CancellationException）。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { com.jmcomic.android.ui.search.SearchLauncher.pending }
            .collect { word ->
                if (!word.isNullOrBlank()) {
                    val pendingType = com.jmcomic.android.ui.search.SearchLauncher.pendingType
                    com.jmcomic.android.ui.search.SearchLauncher.pending = null
                    com.jmcomic.android.ui.search.SearchLauncher.pendingType = null
                    tab = 2
                    searchState.query = word
                    searchState.searchType = pendingType
                    searchState.search()
                }
            }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = {
                            // 从其他底栏页面切回搜索页时回到默认搜索页；详情返回与标签跳转不走这里。
                            if (index == 2 && tab != 2) searchState.clearForTabSwitch()
                            tab = index
                        },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HomeScreen(nav, homeState)
                1 -> ExploreScreen(nav, exploreState)
                2 -> SearchScreen(nav, searchState)
                3 -> DownloadScreen(nav, downloadState)
                else -> MineScreen(nav)
            }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("提示") },
            text = { Text("是否退出应用？") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    (context as? android.app.Activity)?.finish()
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("取消") }
            },
        )
    }
}
