package com.jmcomic.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_task ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_task ORDER BY updatedAt DESC")
    suspend fun tasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_task WHERE bookId = :bookId")
    suspend fun task(bookId: String): DownloadTaskEntity?

    @Upsert
    suspend fun upsertTask(task: DownloadTaskEntity)

    @Query("DELETE FROM download_task WHERE bookId = :bookId")
    suspend fun deleteTask(bookId: String)

    @Query("SELECT * FROM download_eps WHERE bookId = :bookId ORDER BY epsIndex")
    suspend fun epsList(bookId: String): List<DownloadEpsEntity>

    @Query("SELECT * FROM download_eps WHERE bookId = :bookId AND epsId = :epsId")
    suspend fun eps(bookId: String, epsId: String): DownloadEpsEntity?

    @Upsert
    suspend fun upsertEps(eps: DownloadEpsEntity)

    @Query("SELECT * FROM download_eps WHERE bookId = :bookId")
    fun observeEps(bookId: String): Flow<List<DownloadEpsEntity>>

    @Query("DELETE FROM download_eps WHERE bookId = :bookId")
    suspend fun deleteEps(bookId: String)

    @Query("UPDATE download_task SET donePics = :done, totalPics = :total, updatedAt = :tick WHERE bookId = :bookId")
    suspend fun updateProgress(bookId: String, done: Int, total: Int, tick: Long)

    @Query("UPDATE download_task SET status = :status, message = :message, updatedAt = :tick WHERE bookId = :bookId")
    suspend fun updateStatus(bookId: String, status: String, message: String, tick: Long)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite ORDER BY tick DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorite ORDER BY tick DESC")
    suspend fun all(): List<FavoriteEntity>

    @Query("SELECT * FROM favorite WHERE bookId = :bookId")
    suspend fun get(bookId: String): FavoriteEntity?

    @Query("SELECT bookId FROM favorite")
    suspend fun ids(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FavoriteEntity>)

    @Query("DELETE FROM favorite WHERE bookId = :bookId")
    suspend fun delete(bookId: String)

    @Query("DELETE FROM favorite WHERE bookId IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("DELETE FROM favorite")
    suspend fun clear()

    @Query("SELECT * FROM favorite_folder ORDER BY tick")
    suspend fun folders(): List<FavoriteFolderEntity>

    @Query("SELECT * FROM favorite_folder ORDER BY tick")
    fun observeFolders(): Flow<List<FavoriteFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FavoriteFolderEntity): Long

    @Query("DELETE FROM favorite_folder WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("SELECT * FROM favorite_fid")
    suspend fun folderMappings(): List<FavoriteFidEntity>

    @Query("SELECT * FROM favorite_fid WHERE fid = :fid")
    suspend fun booksInFolder(fid: Long): List<FavoriteFidEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMapping(mapping: FavoriteFidEntity)

    @Query("DELETE FROM favorite_fid WHERE fid = :fid")
    suspend fun clearFolder(fid: Long)

    @Query("DELETE FROM favorite_fid WHERE bookId IN (:ids)")
    suspend fun deleteMappings(ids: List<String>)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY tick DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE bookId = :bookId")
    suspend fun get(bookId: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HistoryEntity)

    @Query("DELETE FROM history WHERE bookId = :bookId")
    suspend fun delete(bookId: String)

    @Query("DELETE FROM history WHERE bookId IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("DELETE FROM history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM history")
    suspend fun count(): Int

    @Query("SELECT * FROM history")
    suspend fun all(): List<HistoryEntity>
}

@Dao
interface LocalDao {
    @Query("SELECT * FROM local_book ORDER BY lastReadTime DESC, addTime DESC")
    fun observeAll(): Flow<List<LocalBookEntity>>

    @Query("SELECT * FROM local_book ORDER BY lastReadTime DESC, addTime DESC")
    suspend fun all(): List<LocalBookEntity>

    @Query("SELECT * FROM local_book WHERE id = :id")
    suspend fun get(id: String): LocalBookEntity?

    @Query("SELECT * FROM local_book WHERE mainId = :mainId")
    suspend fun epsOf(mainId: String): List<LocalBookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LocalBookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LocalBookEntity>)

    @Query("DELETE FROM local_book WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM local_book WHERE id IN (:ids) OR mainId IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("UPDATE local_book SET lastIndex = :index, lastReadTime = :tick WHERE id = :id")
    suspend fun updateProgress(id: String, index: Int, tick: Long)

    @Query("SELECT * FROM local_category")
    suspend fun categories(): List<LocalCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addCategory(item: LocalCategoryEntity)

    @Query("DELETE FROM local_category WHERE category = :category")
    suspend fun deleteCategory(category: String)

    @Query("DELETE FROM local_category WHERE bookId = :bookId")
    suspend fun deleteBookCategory(bookId: String)
}

@Dao
interface NasDao {
    @Query("SELECT * FROM nas_profile ORDER BY tick")
    fun observeProfiles(): Flow<List<NasProfileEntity>>

    @Query("SELECT * FROM nas_profile ORDER BY tick")
    suspend fun profiles(): List<NasProfileEntity>

    @Query("SELECT * FROM nas_profile WHERE id = :id")
    suspend fun profile(id: Long): NasProfileEntity?

    @Upsert
    suspend fun upsertProfile(profile: NasProfileEntity): Long

    @Query("DELETE FROM nas_profile WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    @Query("SELECT * FROM nas_upload ORDER BY tick DESC")
    fun observeUploads(): Flow<List<NasUploadEntity>>

    @Query("SELECT * FROM nas_upload ORDER BY tick DESC")
    suspend fun uploads(): List<NasUploadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUpload(upload: NasUploadEntity): Long

    @Query("UPDATE nas_upload SET status = :status, message = :message, tick = :tick WHERE id = :id")
    suspend fun updateUpload(id: Long, status: String, message: String, tick: Long)

    @Query("DELETE FROM nas_upload WHERE id = :id")
    suspend fun deleteUpload(id: Long)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY tick DESC LIMIT 30")
    fun observe(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE text = :text")
    suspend fun delete(text: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()

    @Query("SELECT * FROM search_history")
    suspend fun all(): List<SearchHistoryEntity>
}
