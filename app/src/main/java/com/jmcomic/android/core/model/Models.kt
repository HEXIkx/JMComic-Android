package com.jmcomic.android.core.model

/** 漫画（列表项与详情共用；详情才有 eps/related/description 等字段）。 */
data class Book(
    val id: String,
    val title: String = "",
    val authors: List<String> = emptyList(),
    val coverUrl: String = "",
    val category: String = "",
    val subCategory: String = "",
    val tags: List<String> = emptyList(),
    val works: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    val likes: String = "",
    /** 当前账号是否已评价（/album 返回的 liked 字段）。 */
    val liked: Boolean = false,
    val views: String = "",
    val updateDate: String = "",
    val addTime: Long = 0L,
    val seriesId: String = "",
    val price: Int = 0,
    val purchased: Boolean = false,
    val description: String = "",
    val commentTotal: Int = 0,
    val isFavorite: Boolean = false,
    val eps: List<BookEps> = emptyList(),
    val related: List<Book> = emptyList(),
) {
    val authorText: String get() = authors.joinToString("&")
    val jmId: String get() = "JM$id"
    val coverPath: String
        get() = coverUrl.ifBlank { "/media/albums/${id}_3x4.jpg" }
}

data class BookEps(
    val index: Int,
    val epsId: String,
    val title: String,
    val name: String = "",
    val sort: Int = 0,
    val seriesId: String = "",
)

data class PageRef(
    val index: Int,
    val path: String,
    val name: String,
)

data class EpsPage(
    val epsId: String,
    val name: String = "",
    val scrambleId: Long = 0L,
    val pages: List<PageRef> = emptyList(),
)

data class HomeBlock(
    val id: String,
    val title: String,
    val type: String = "",
    val slug: String = "",
    val filterValue: String = "",
    val books: List<Book> = emptyList(),
)

data class Category(
    val id: String,
    val name: String,
    val slug: String = "",
    val type: String = "",
    val total: Int = 0,
    val subCategories: List<Category> = emptyList(),
)

data class CategoryPage(
    val categories: List<Category> = emptyList(),
    /** 分类页「分类」汇总：分组标题 -> 关键词列表（桌面端 blocks）。 */
    val blocks: List<Pair<String, List<String>>> = emptyList(),
)

data class WeekCategory(
    val id: String,
    val time: String,
)

data class Folder(val name: String, val fid: String)

data class FavoritePage(
    val total: Int = 0,
    val count: Int = 0,
    val books: List<Book> = emptyList(),
    val folders: List<Folder> = emptyList(),
)

data class SearchResult(val total: Int = 0, val books: List<Book> = emptyList())

data class Comment(
    val id: String = "",
    val uid: String = "",
    val name: String = "",
    val level: String = "",
    val levelName: String = "",
    val content: String = "",
    val headUrl: String = "",
    val likes: Int = 0,
    val date: String = "",
    val linkBookId: String = "",
    val linkBookName: String = "",
    val subComments: List<Comment> = emptyList(),
)

data class CommentPage(val total: Int = 0, val comments: List<Comment> = emptyList())

data class HistoryItem(
    val bookId: String = "",
    val title: String = "",
    val epsName: String = "",
    val epsId: Long = 0L,
    val lastIndex: Int = 0,
    val tick: Long = 0L,
    val coverUrl: String = "",
)

data class UserInfo(
    val uid: String = "",
    val name: String = "",
    val level: String = "",
    val levelName: String = "",
    val coin: Int = 0,
    val gender: String = "",
    val favorites: Int = 0,
    val canFavorites: Int = 0,
    val exp: Int = 0,
    val nextExp: Int = 0,
    val token: String = "",
    val photo: String = "",
) {
    val avatarPath: String
        get() = when {
            photo.isBlank() || photo.contains("nopic") -> ""
            else -> "/media/users/$photo"
        }
    val levelText: String get() = "LV$level($exp/$nextExp)"
}

data class DailyInfo(
    val dailyId: String = "",
    val makeupLimit: Int = 0,
    val makeupUsed: Int = 0,
    val signedToday: Boolean = false,
    val signMap: Map<Int, Boolean> = emptyMap(),
)

data class LoginResult(val user: UserInfo, val cookies: Map<String, String> = emptyMap())

data class BookDetailResult(val book: Book, val isFavorite: Boolean)

data class SearchFilter(
    val keyword: String = "",
    val searchType: String? = null,
    val sort: String = "mr",
    val year: String? = null,
    val month: String? = null,
    val page: Int = 1,
)

/** 服务端用户资料（/useredit/{uid}）。 */
data class UserProfile(
    val username: String = "",
    val nickname: String = "",
    val email: String = "",
    val aboutMe: String = "",
    val birthday: String = "",
    val city: String = "",
    val country: String = "",
)

data class JmNotification(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    val time: String = "",
    val read: Boolean = false,
    val type: String = "",
)

data class NotificationPage(val total: Int = 0, val items: List<JmNotification> = emptyList())

data class TrackingItem(
    val id: String = "",
    val name: String = "",
    val image: String = "",
    val updateAt: String = "",
)

data class TrackingPage(val total: Int = 0, val items: List<TrackingItem> = emptyList())

data class TagFavorite(val tag: String = "", val updatedAt: String = "")

/** 任务中心条目（GET /tasks）。 */
data class JmTaskItem(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val content: String = "",
    val coin: String = "0",
    val rule: String = "",
    val beginTime: String = "",
    val endTime: String = "",
    val done: Boolean = false,
)

data class TaskList(val msg: String = "", val status: String = "", val items: List<JmTaskItem> = emptyList())
