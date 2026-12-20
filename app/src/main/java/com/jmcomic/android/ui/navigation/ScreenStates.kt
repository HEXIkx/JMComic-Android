package com.jmcomic.android.ui.navigation

import com.jmcomic.android.ui.download.DownloadScreenState
import com.jmcomic.android.ui.explore.ExploreScreenState
import com.jmcomic.android.ui.home.HomeScreenState
import com.jmcomic.android.ui.favorite.RemoteFavoriteState
import com.jmcomic.android.ui.search.SearchScreenState
import com.jmcomic.android.ui.common.PageSlice
import com.jmcomic.android.ui.common.PagedLoader
import com.jmcomic.android.ui.common.absoluteCovers
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.util.forbidFiltered
import com.jmcomic.android.di.AppGraph

/**
 * 底部 Tab 页面状态单例：导航到详情页再返回时 RootScreen 会重建，
 * 放在这里可以让列表数据/搜索关键字保留下来，避免每次返回都重新请求。
 */
object ScreenStates {
    val home: HomeScreenState by lazy { HomeScreenState() }
    val explore: ExploreScreenState by lazy { ExploreScreenState() }
    val search: SearchScreenState by lazy { SearchScreenState() }
    val download: DownloadScreenState by lazy { DownloadScreenState() }

    val remoteFavorites: RemoteFavoriteState by lazy { RemoteFavoriteState() }

    /** 观看记录列表状态：返回详情时保留已加载的分页，不重新请求。 */
    val remoteHistory: PagedLoader<Book> by lazy {
        PagedLoader { page ->
            val settings = AppGraph.settings.current()
            val data = AppGraph.remoteHistory.page(page)
            val items = data.books.absoluteCovers(settings, AppGraph.config).forbidFiltered(settings)
            val maxPage = if (data.total > 0) (data.total - 1) / 20 + 1 else page
            PageSlice(items, items.isNotEmpty() && page < maxPage)
        }
    }
}
