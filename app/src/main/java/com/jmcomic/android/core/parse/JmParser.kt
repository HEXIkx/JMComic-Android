package com.jmcomic.android.core.parse

import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.model.BookDetailResult
import com.jmcomic.android.core.model.BookEps
import com.jmcomic.android.core.model.Category
import com.jmcomic.android.core.model.CategoryPage
import com.jmcomic.android.core.model.Comment
import com.jmcomic.android.core.model.CommentPage
import com.jmcomic.android.core.model.DailyInfo
import com.jmcomic.android.core.model.EpsPage
import com.jmcomic.android.core.model.FavoritePage
import com.jmcomic.android.core.model.Folder
import com.jmcomic.android.core.model.HistoryItem
import com.jmcomic.android.core.model.HomeBlock
import com.jmcomic.android.core.model.JmNotification
import com.jmcomic.android.core.model.JmTaskItem
import com.jmcomic.android.core.model.NotificationPage
import com.jmcomic.android.core.model.PageRef
import com.jmcomic.android.core.model.TagFavorite
import com.jmcomic.android.core.model.TaskList
import com.jmcomic.android.core.model.TrackingItem
import com.jmcomic.android.core.model.TrackingPage
import com.jmcomic.android.core.model.UserProfile
import com.jmcomic.android.core.model.SearchResult
import com.jmcomic.android.core.model.UserInfo
import com.jmcomic.android.core.model.WeekCategory
import com.jmcomic.android.core.util.AppLog
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * 响应解析。逐字段对齐桌面端 `tools/tool.py` 的 Parse* 函数；
 * 所有字段容错，缺字段返回空值而不是异常。
 */
object JmParser {

    fun parseBook(el: JsonElement): Book {
        val o = el as? JsonObject ?: return Book(id = "")
        val id = o.textOrNull("id") ?: o.textOrNull("AID") ?: ""
        val authors = o["author"].nameList()
        val category = (o.objOf("category"))?.textOrNull("title") ?: ""
        val subCategory = (o.objOf("category_sub"))?.textOrNull("title") ?: ""
        val updateAt = o["update_at"].longOr(0L)
        val addTime = if (updateAt > 0) updateAt else o["addtime"].longOr(0L)
        return Book(
            id = id,
            title = o.textOrNull("name") ?: "",
            authors = authors,
            coverUrl = "/media/albums/${id}_3x4.jpg",
            category = category,
            subCategory = subCategory,
            tags = o["tags"].stringList(),
            works = o["works"].nameList(),
            actors = o["actors"].nameList(),
            likes = o.textOrNull("likes") ?: "",
            liked = o["liked"].boolOr(false),
            views = o.textOrNull("total_views") ?: "",
            updateDate = o.textOrNull("update_date") ?: "",
            addTime = addTime,
            seriesId = o.textOrNull("series_id") ?: "",
            price = o["price"].intOr(0),
            purchased = o["purchased"].boolOr(false),
            description = com.jmcomic.android.core.util.HtmlText.plainText(o.textOrNull("description") ?: ""),
            commentTotal = o["comment_total"].intOr(0),
            isFavorite = o["is_favorite"].boolOr(false),
        )
    }

    /** 兼容 ["名字"] 与 [[id, "名字"]] 两种返回结构。 */
    private fun JsonElement?.nameList(): List<String> {
        val self = this ?: return emptyList()
        if (self is JsonPrimitive) {
            return self.textOrNull()?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
        }
        val arr = self as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.textOrNull().takeIf { !it.isNullOrBlank() }
                is JsonArray -> item.lastOrNull()?.textOrNull()?.takeIf { it.isNotBlank() }
                    ?: item.firstOrNull()?.textOrNull()?.takeIf { it.isNotBlank() }
                else -> null
            }
        }
    }

    fun parseBookList(el: JsonElement?): List<Book> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { parseBook(it) }.getOrNull() }.filter { it.id.isNotBlank() }
    }

    fun parseHomeBlocks(el: JsonElement?): List<HomeBlock> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            HomeBlock(
                id = o.textOrNull("id") ?: "",
                title = o.textOrNull("title") ?: "",
                type = o.textOrNull("type") ?: "",
                slug = o.textOrNull("slug") ?: "",
                filterValue = o["filter_val"].textOrNull() ?: "",
                books = parseBookList(o["content"]),
            )
        }
    }

    fun parseLatest(el: JsonElement?): List<Book> = parseBookList(el)

    /** 搜索结果：{total, content[]} */
    fun parseSearch(el: JsonElement?): SearchResult {
        val o = el as? JsonObject ?: return SearchResult()
        return SearchResult(
            total = o["total"].intOr(0),
            books = parseBookList(o["content"] ?: o["list"]),
        )
    }

    fun parseCategories(el: JsonElement?): CategoryPage {
        val o = el as? JsonObject ?: return CategoryPage()
        val categories = (o["categories"] as? JsonArray).orEmpty().mapNotNull { item ->
            val c = item as? JsonObject ?: return@mapNotNull null
            Category(
                id = c.textOrNull("id") ?: c.textOrNull("CID") ?: "",
                name = c.textOrNull("name") ?: "",
                slug = c.textOrNull("slug") ?: "",
                type = c.textOrNull("type") ?: "",
                total = c["total_albums"].intOr(0),
                subCategories = (c["sub_categories"] as? JsonArray).orEmpty().mapNotNull { sub ->
                    val s = sub as? JsonObject ?: return@mapNotNull null
                    Category(
                        id = s.textOrNull("CID") ?: s.textOrNull("id") ?: "",
                        name = s.textOrNull("name") ?: "",
                        slug = s.textOrNull("slug") ?: "",
                        type = s.textOrNull("type") ?: "",
                    )
                },
            )
        }
        val blocks = (o["blocks"] as? JsonArray).orEmpty().mapNotNull { item ->
            val b = item as? JsonObject ?: return@mapNotNull null
            val title = b.textOrNull("title") ?: return@mapNotNull null
            val words = b["content"].stringList()
            if (words.isEmpty()) null else title to words
        }
        return CategoryPage(categories = categories, blocks = blocks)
    }

    fun parseWeekCategories(el: JsonElement?): List<WeekCategory> {
        val o = el as? JsonObject ?: return emptyList()
        return (o["categories"] as? JsonArray).orEmpty().mapNotNull { item ->
            val c = item as? JsonObject ?: return@mapNotNull null
            WeekCategory(
                id = c.textOrNull("id") ?: "",
                time = c.textOrNull("time") ?: "",
            )
        }
    }

    fun parseSerialization(el: JsonElement?): SearchResult {
        val o = el as? JsonObject ?: return SearchResult()
        return SearchResult(
            total = o["total"].intOr(0),
            books = parseBookList(o["list"]),
        )
    }

    fun parseFavorite(el: JsonElement?): FavoritePage {
        val o = el as? JsonObject ?: return FavoritePage()
        val folders = (o["folder_list"] as? JsonArray).orEmpty().mapNotNull { item ->
            val f = item as? JsonObject ?: return@mapNotNull null
            Folder(name = f.textOrNull("name") ?: "", fid = f.textOrNull("FID") ?: "")
        }
        return FavoritePage(
            total = o["total"].intOr(0),
            count = o["count"].intOr(0),
            books = parseBookList(o["list"] ?: o["content"]),
            folders = folders,
        )
    }

    fun parseComments(el: JsonElement?): CommentPage {
        val o = el as? JsonObject ?: return CommentPage()
        val list = (o["list"] as? JsonArray).orEmpty().mapNotNull { parseComment(it as? JsonObject) }
        return CommentPage(total = o["total"].intOr(0), comments = list)
    }

    private fun parseComment(o: JsonObject?): Comment? {
        o ?: return null
        val exp = o.objOf("expinfo")
        val head = o.textOrNull("photo") ?: ""
        val headUrl = if (head.isNotEmpty() && head != "nopic-Male.gif" && head != "nopic-Female.gif") {
            "/media/users/$head"
        } else {
            ""
        }
        val sub = (o["replys"] as? JsonArray).orEmpty().mapNotNull { parseComment(it as? JsonObject) }
        return Comment(
            id = o.textOrNull("CID") ?: "",
            uid = o.textOrNull("UID") ?: "",
            name = o.textOrNull("username") ?: "",
            level = exp?.textOrNull("level") ?: "",
            levelName = exp?.textOrNull("level_name") ?: "",
            content = com.jmcomic.android.core.util.HtmlText.plainText(o.textOrNull("content") ?: ""),
            headUrl = headUrl,
            likes = o["likes"].intOr(0),
            date = o.textOrNull("addtime") ?: "",
            linkBookId = o.textOrNull("AID") ?: "",
            linkBookName = o.textOrNull("name") ?: "",
            subComments = sub,
        )
    }

    fun parseHistory(el: JsonElement?): SearchResult {
        val o = el as? JsonObject ?: return SearchResult()
        return SearchResult(
            total = o["total"].intOr(0),
            books = parseBookList(o["list"]),
        )
    }

    fun parseUser(el: JsonElement?): UserInfo {
        val o = el as? JsonObject ?: return UserInfo()
        return UserInfo(
            uid = o.textOrNull("uid") ?: "",
            name = o.textOrNull("username") ?: "",
            level = o.textOrNull("level") ?: "",
            levelName = o.textOrNull("level_name") ?: "",
            coin = o["coin"].intOr(0),
            gender = o.textOrNull("gender") ?: "",
            favorites = o["album_favorites"].intOr(0),
            canFavorites = o["album_favorites_max"].intOr(0),
            exp = o["exp"].intOr(0),
            nextExp = o["nextLevelExp"].intOr(0),
            token = o.textOrNull("jwttoken") ?: "",
            photo = o.textOrNull("photo") ?: "",
        )
    }

    fun parseDaily(el: JsonElement?): DailyInfo {
        val o = el as? JsonObject ?: return DailyInfo()
        val map = mutableMapOf<Int, Boolean>()
        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)
        // 桌面端 NavigationWidget.GetSignDailyBack: 遍历 record 时用日期等于当天的那条
        // 决定 isDailySign；之前这里写死 false 导致签到后仍显示"今日未签到"。
        var todaySigned = false
        val record = o["record"]
        if (record is JsonArray) {
            for (entry in record) {
                val days = entry as? JsonArray ?: continue
                for (dayEl in days) {
                    val d = dayEl as? JsonObject ?: continue
                    val day = d.textOrNull("date")?.toIntOrNull() ?: continue
                    val signed = d["signed"].boolOr(false)
                    map[day] = signed
                    if (day == today) todaySigned = signed
                }
            }
        }
        return DailyInfo(
            dailyId = o.textOrNull("daily_id") ?: "",
            makeupLimit = o["makeup_limit"].intOr(0),
            makeupUsed = o["makeup_used"].intOr(0),
            signedToday = todaySigned,
            signMap = map,
        )
    }

    fun parseHotTags(el: JsonElement?): List<String> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull
                is JsonObject -> item.textOrNull("name") ?: item.textOrNull("tag") ?: item.textOrNull("title")
                else -> null
            }
        }.filter { it.isNotBlank() }.distinct()
    }

    /** /album 响应：详情 + 是否已收藏。 */
    fun parseBookDetail(el: JsonElement?): BookDetailResult {
        val o = el as? JsonObject ?: return BookDetailResult(Book(id = ""), false)
        val base = parseBook(el)
        AppLog.log("parse", "author=${o["author"]} works=${o["works"]} actors=${o["actors"]}")
        val eps = mutableListOf<BookEps>()
        val series = o["series"] as? JsonArray
        if (series != null && series.isNotEmpty()) {
            series.forEachIndexed { index, s ->
                val e = s as? JsonObject ?: return@forEachIndexed
                val name = e.textOrNull("name") ?: ""
                eps.add(
                    BookEps(
                        index = index,
                        epsId = e.textOrNull("id") ?: "",
                        title = if (name.isNotBlank()) "第${index + 1}话 $name" else "第${index + 1}话",
                        name = name,
                        sort = e["sort"].intOr(0),
                    )
                )
            }
        } else {
            eps.add(BookEps(index = 0, epsId = base.id, title = "第1话"))
        }
        val related = parseBookList(o["related_list"])
        return BookDetailResult(
            book = base.copy(eps = eps, related = related),
            isFavorite = o["is_favorite"].boolOr(false),
        )
    }

    /** /comic_read 响应：图片地址 + scramble_id。 */
    fun parseComicRead(el: JsonElement?, fallbackEpsId: String): EpsPage {
        val o = el as? JsonObject ?: return EpsPage(epsId = fallbackEpsId)
        val epsId = o.textOrNull("id") ?: fallbackEpsId
        val scrambleId = o["scramble_id"].longOr(0L)
        val pages = mutableListOf<PageRef>()
        val images = o["images"] as? JsonArray
        if (images != null) {
            val pairs = images.mapNotNull { item ->
                val io = item as? JsonObject ?: return@mapNotNull null
                val page = io["page"].intOr(0)
                val image = io.textOrNull("image") ?: return@mapNotNull null
                page to image
            }.sortedBy { it.first }
            pairs.forEachIndexed { index, (_, image) ->
                val marker = "media/photos/$epsId/"
                val after = image.substringAfter(marker, "")
                val name = after.substringBefore("?")
                if (name.isNotBlank()) {
                    pages.add(PageRef(index = index, path = "/media/photos/$epsId/$name", name = name))
                }
            }
        }
        return EpsPage(epsId = epsId, name = o.textOrNull("name") ?: "", scrambleId = scrambleId, pages = pages)
    }

    /** /chapter_view_template 返回 HTML，里面含 scramble_id。 */
    fun parseScrambleId(html: String): Long {
        val regex = Regex("var scramble_id = (\\w+)")
        return regex.find(html)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: 220980L
    }

    /** 网页表单（注册/找回/邮箱验证）返回 HTML，里面用 toastr 提示结果。 */
    fun parseWebMessage(html: String): Pair<Boolean, String> {
        val success = Regex("""toastr\['success'\]\(\s*["']([^"']*)["']""")
            .find(html)?.groupValues?.getOrNull(1)
        val error = Regex("""toastr\['error'\]\(\s*["']([^"']*)["']""")
            .find(html)?.groupValues?.getOrNull(1)
        if (!success.isNullOrBlank()) return true to success
        if (!error.isNullOrBlank()) return false to error
        return false to ""
    }

    /** /daily_chk 与收藏增删返回 {status, msg}。 */
    fun parseStatusMessage(el: JsonElement?): Pair<Boolean, String> {
        val o = el as? JsonObject ?: return false to ""
        val status = (o.textOrNull("status") ?: "").lowercase()
        val msg = o.textOrNull("msg") ?: o.textOrNull("message") ?: ""
        return (status == "ok") to msg
    }

    fun parseMessage(el: JsonElement?): String {
        val o = el as? JsonObject ?: return ""
        return o.textOrNull("msg") ?: o.textOrNull("message") ?: ""
    }

    fun parseHistoryItems(el: JsonElement?): List<HistoryItem> {
        val books = parseHistory(el).books
        return books.map {
            HistoryItem(
                bookId = it.id,
                title = it.title,
                coverUrl = it.coverPath,
                tick = it.addTime,
            )
        }
    }

    fun parseUserProfile(el: JsonElement?): UserProfile {
        val o = el as? JsonObject ?: return UserProfile()
        return UserProfile(
            username = o.textOrNull("username") ?: "",
            nickname = o.textOrNull("nickName") ?: o.textOrNull("nickname") ?: "",
            email = o.textOrNull("email") ?: "",
            aboutMe = o.textOrNull("aboutMe") ?: "",
            birthday = o.textOrNull("birthday") ?: "",
            city = o.textOrNull("city") ?: "",
            country = o.textOrNull("country") ?: "",
        )
    }

    fun parseNotifications(el: JsonElement?): NotificationPage {
        val items = mutableListOf<JmNotification>()
        var total = 0
        when (el) {
            is JsonArray -> el.forEach { items.add(parseNotification(it as? JsonObject)) }
            is JsonObject -> {
                total = el["total"].intOr(0)
                (el["list"] as? JsonArray)?.forEach { items.add(parseNotification(it as? JsonObject)) }
            }
            else -> Unit
        }
        return NotificationPage(total = if (total > 0) total else items.size, items = items)
    }

    private fun parseNotification(o: JsonObject?): JmNotification {
        o ?: return JmNotification()
        val content = when (val c = o["content"]) {
            is JsonArray -> c.joinToString("\n") { it.toString() }
            else -> c?.textOrNull() ?: ""
        }
        val read = when (val r = o["read"]) {
            is kotlinx.serialization.json.JsonPrimitive ->
                if (r.booleanOrNull != null) r.booleanOrNull!! else r.content.equals("true", true)
            else -> false
        }
        return JmNotification(
            id = o.textOrNull("id") ?: "",
            title = o.textOrNull("title") ?: "",
            content = content,
            time = o.textOrNull("date") ?: o.textOrNull("time") ?: "",
            read = read,
            type = o.textOrNull("type") ?: "",
        )
    }

    fun parseTracking(el: JsonElement?): TrackingPage {
        val o = el as? JsonObject ?: return TrackingPage()
        val items = (o["item"] as? JsonArray).orEmpty().mapNotNull { item ->
            val n = item as? JsonObject ?: return@mapNotNull null
            TrackingItem(
                id = n.textOrNull("id") ?: "",
                name = n.textOrNull("name") ?: "",
                image = n.textOrNull("image") ?: "",
                updateAt = n.textOrNull("update_at") ?: "",
            )
        }
        return TrackingPage(total = (o.textOrNull("totalCnt") ?: "0").toIntOrNull() ?: items.size, items = items)
    }

    fun parseTagFavorites(el: JsonElement?): List<TagFavorite> {
        val o = el as? JsonObject ?: return emptyList()
        return (o["list"] as? JsonArray).orEmpty().mapNotNull { item ->
            val n = item as? JsonObject ?: return@mapNotNull null
            TagFavorite(tag = n.textOrNull("tag") ?: "", updatedAt = n.textOrNull("updated_at") ?: "")
        }
    }

    fun parseTasks(el: JsonElement?): TaskList {
        val o = el as? JsonObject ?: return TaskList()
        val items = (o["list"] as? JsonArray).orEmpty().mapNotNull { item ->
            val n = item as? JsonObject ?: return@mapNotNull null
            JmTaskItem(
                id = n.textOrNull("id") ?: "",
                name = n.textOrNull("name") ?: "",
                type = n.textOrNull("type") ?: "",
                content = n.textOrNull("content") ?: "",
                coin = n.textOrNull("coin") ?: "0",
                rule = n.textOrNull("rule") ?: "",
                beginTime = n.textOrNull("begin_time") ?: "",
                endTime = n.textOrNull("end_time") ?: "",
                done = when (val d = n["done"]) {
                    is JsonPrimitive -> d.booleanOrNull ?: d.content.equals("true", true)
                    else -> false
                },
            )
        }
        return TaskList(
            msg = o.textOrNull("msg") ?: "",
            status = o.textOrNull("status") ?: "",
            items = items,
        )
    }
}
