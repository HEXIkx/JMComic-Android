package com.jmcomic.android.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadEpsEntity::class,
        FavoriteEntity::class,
        FavoriteFolderEntity::class,
        FavoriteFidEntity::class,
        HistoryEntity::class,
        LocalBookEntity::class,
        LocalCategoryEntity::class,
        NasProfileEntity::class,
        NasUploadEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class JmDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun localDao(): LocalDao
    abstract fun nasDao(): NasDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        @Volatile
        private var instance: JmDatabase? = null

        fun get(context: Context): JmDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context, JmDatabase::class.java, "jm.db")
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
