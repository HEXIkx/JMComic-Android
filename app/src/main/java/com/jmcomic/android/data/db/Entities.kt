package com.jmcomic.android.data.db

import androidx.room.Entity
import kotlinx.serialization.Serializable
import androidx.room.PrimaryKey

@Serializable
@Entity(tableName = "download_task")
data class DownloadTaskEntity(
    @PrimaryKey val bookId: String,
    val title: String = "",
    val author: String = "",
    val epsIdsJson: String = "[]",
    val curEpsId: String = "",
    val status: String = "Pause",
    val message: String = "",
    val saveRoot: String = "",
    val bookDirName: String = "",
    val totalEps: Int = 0,
    val doneEps: Int = 0,
    val totalPics: Int = 0,
    val donePics: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val convertFormat: String = "",
)

@Serializable
@Entity(tableName = "download_eps", primaryKeys = ["bookId", "epsId"])
data class DownloadEpsEntity(
    val bookId: String,
    val epsId: String,
    val epsIndex: Int = 0,
    val title: String = "",
    val picCount: Int = 0,
    val doneCount: Int = 0,
    val status: String = "Pause",
)

@Serializable
@Entity(tableName = "favorite")
data class FavoriteEntity(
    @PrimaryKey val bookId: String,
    val title: String = "",
    val author: String = "",
    val coverUrl: String = "",
    val category: String = "",
    val tagsJson: String = "[]",
    val description: String = "",
    val tick: Long = 0L,
    val maxEpsNum: Int = 0,
    val lastUpTick: Long = 0L,
)

@Serializable
@Entity(tableName = "favorite_folder")
data class FavoriteFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val tick: Long = 0L,
)

@Serializable
@Entity(tableName = "favorite_fid")
data class FavoriteFidEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fid: Long = 0L,
    val bookId: String = "",
)

@Serializable
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val bookId: String,
    val name: String = "",
    val epsId: Long = 0L,
    val picIndex: Int = 0,
    val url: String = "",
    val path: String = "",
    val tick: Long = 0L,
)

@Serializable
@Entity(tableName = "local_book")
data class LocalBookEntity(
    @PrimaryKey val id: String,
    val title: String = "",
    val file: String = "",
    val path: String = "",
    val cover: String = "",
    val category: String = "",
    val epsId: Int = 0,
    val isZipFile: Boolean = false,
    val lastIndex: Int = 0,
    val lastEpsId: Long = 0L,
    val addTime: Long = 0L,
    val lastReadTime: Long = 0L,
    val picCnt: Int = 0,
    val picJson: String = "[]",
    val mainId: String = "",
)

@Serializable
@Entity(tableName = "local_category", primaryKeys = ["category", "bookId"])
data class LocalCategoryEntity(
    val category: String,
    val bookId: String,
)

@Serializable
@Entity(tableName = "nas_profile")
data class NasProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val protocol: Int = 0,
    val host: String = "",
    val port: Int = 0,
    val user: String = "",
    val passwordEnc: String = "",
    val path: String = "",
    val optionsJson: String = "{}",
    val tick: Long = 0L,
)

@Serializable
@Entity(tableName = "nas_upload")
data class NasUploadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val nasId: Long = 0L,
    val bookId: String = "",
    val title: String = "",
    val epsIdsJson: String = "[]",
    val status: String = "Waiting",
    val message: String = "",
    val tick: Long = 0L,
)

@Serializable
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val text: String,
    val tick: Long = 0L,
)
