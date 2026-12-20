package com.jmcomic.android.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jmcomic.android.ui.account.LoginScreen
import com.jmcomic.android.ui.account.NotificationsScreen
import com.jmcomic.android.ui.account.TagFavoritesScreen
import com.jmcomic.android.ui.account.TaskCenterScreen
import com.jmcomic.android.ui.account.TrackingScreen
import com.jmcomic.android.ui.book.BookDetailScreen
import com.jmcomic.android.ui.comment.CommentListScreen
import com.jmcomic.android.ui.download.BatchDownloadScreen
import com.jmcomic.android.ui.download.DownloadDetailScreen
import com.jmcomic.android.ui.download.DownloadFormatScreen
import com.jmcomic.android.ui.favorite.LocalFavoritesScreen
import com.jmcomic.android.ui.favorite.RemoteFavoritesScreen
import com.jmcomic.android.ui.history.HistoryScreen
import com.jmcomic.android.ui.history.RemoteHistoryScreen
import com.jmcomic.android.ui.local.LocalLibraryScreen
import com.jmcomic.android.ui.misc.AboutScreen
import com.jmcomic.android.ui.misc.BackupScreen
import com.jmcomic.android.ui.misc.ForbidWordsScreen
import com.jmcomic.android.ui.misc.HelpScreen
import com.jmcomic.android.ui.misc.LogsScreen
import com.jmcomic.android.ui.misc.ProxyScreen
import com.jmcomic.android.ui.misc.SignScreen
import com.jmcomic.android.ui.misc.UserToolsScreen
import com.jmcomic.android.ui.nas.NasEditScreen
import com.jmcomic.android.ui.nas.NasScreen
import com.jmcomic.android.ui.reader.ReaderScreen
import com.jmcomic.android.ui.settings.SettingsScreen

@Composable
fun AppNav() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.ROOT) {
        composable(Routes.ROOT) { RootScreen(nav) }
        composable(
            route = Routes.BOOK,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            BookDetailScreen(nav, entry.arguments?.getString("bookId") ?: "")
        }
        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("epsIndex") { type = NavType.IntType },
                navArgument("page") { type = NavType.IntType },
            ),
        ) { entry ->
            ReaderScreen(
                nav = nav,
                bookId = entry.arguments?.getString("bookId") ?: "",
                initialEpsIndex = entry.arguments?.getInt("epsIndex") ?: 0,
                initialPage = entry.arguments?.getInt("page") ?: -1,
            )
        }
        composable(
            route = Routes.READER_LOCAL,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("epsIndex") { type = NavType.IntType },
                navArgument("page") { type = NavType.IntType },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("bookId") ?: ""
            ReaderScreen(
                nav = nav,
                bookId = id,
                initialEpsIndex = entry.arguments?.getInt("epsIndex") ?: 0,
                initialPage = entry.arguments?.getInt("page") ?: -1,
                localBookId = id,
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
        composable(Routes.NOTIFICATIONS) { NotificationsScreen(nav) }
        composable(Routes.TRACKING) { TrackingScreen(nav) }
        composable(Routes.TAG_FAVORITES) { TagFavoritesScreen(nav) }
        composable(Routes.TASKS) { TaskCenterScreen(nav) }
        composable(Routes.LOGIN) { LoginScreen(nav) }
        composable(
            route = Routes.COMMENTS,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            CommentListScreen(
                nav = nav,
                title = "评论",
                bookId = entry.arguments?.getString("bookId"),
            )
        }
        composable(Routes.ALL_COMMENTS) { CommentListScreen(nav, "全部评论", bookId = null) }
        composable(Routes.MY_COMMENTS) { CommentListScreen(nav, "我的评论", bookId = null, mine = true) }
        composable(Routes.FAVORITES) { RemoteFavoritesScreen(nav) }
        composable(Routes.LOCAL_FAVORITES) { LocalFavoritesScreen(nav) }
        composable(Routes.HISTORY) { HistoryScreen(nav) }
        composable(Routes.REMOTE_HISTORY) { RemoteHistoryScreen(nav) }
        composable(Routes.LOCAL_LIBRARY) { LocalLibraryScreen(nav) }
        composable(Routes.NAS) { NasScreen(nav) }
        composable(
            route = Routes.NAS_EDIT,
            arguments = listOf(navArgument("nasId") { type = NavType.LongType }),
        ) { entry ->
            NasEditScreen(nav, entry.arguments?.getLong("nasId") ?: 0L)
        }
        composable(Routes.FORBID) { ForbidWordsScreen(nav) }
        composable(Routes.BACKUP) { BackupScreen(nav) }
        composable(Routes.HELP) { HelpScreen(nav) }
        composable(Routes.ABOUT) { AboutScreen(nav) }
        composable(Routes.SIGN) { SignScreen(nav) }
        composable(
            route = Routes.DOWNLOAD_DETAIL,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            DownloadDetailScreen(nav, entry.arguments?.getString("bookId") ?: "")
        }
        composable(Routes.BATCH_DOWNLOAD) { BatchDownloadScreen(nav) }
        composable(Routes.PROXY) { ProxyScreen(nav) }
        composable(Routes.USER_TOOLS) { UserToolsScreen(nav) }
        composable(Routes.DOWNLOAD_FORMAT) { DownloadFormatScreen(nav) }
        composable(Routes.LOGS) { LogsScreen(nav) }
        composable(Routes.LOCAL_BOOK) { PlaceholderScreen("本地漫画") { nav.popBackStack() } }
        composable(
            route = Routes.PLACEHOLDER,
            arguments = listOf(navArgument("title") { type = NavType.StringType }),
        ) { entry ->
            PlaceholderScreen(entry.arguments?.getString("title") ?: "功能") { nav.popBackStack() }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String, onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            androidx.compose.material3.TextButton(onClick = onBack) { Text("返回") }
        }
    }
}
