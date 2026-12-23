package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [MediaItemEntity::class, BookmarkEntity::class, HistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            lateinit var db: AppDatabase
            db = Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                "telebrowse_local.db",
            )
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            db.bookmarkDao().insertAllIgnore(defaultBookmarks())
                        }
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            return db
        }

        fun defaultBookmarks(): List<BookmarkEntity> = listOf(
            BookmarkEntity(
                title = "Wikimedia Commons",
                url = "https://commons.wikimedia.org/wiki/Main_Page",
                domain = "commons.wikimedia.org",
                category = "Media",
                isPinned = true,
            ),
            BookmarkEntity(
                title = "Internet Archive",
                url = "https://archive.org/details/movies",
                domain = "archive.org",
                category = "Video",
                isPinned = true,
            ),
            BookmarkEntity(
                title = "SampleLib Video",
                url = "https://samplelib.com/sample-mp4.html",
                domain = "samplelib.com",
                category = "Test Media",
                isPinned = true,
            ),
            BookmarkEntity(
                title = "DuckDuckGo",
                url = "https://duckduckgo.com",
                domain = "duckduckgo.com",
                category = "Search",
                isPinned = true,
            ),
            BookmarkEntity(
                title = "Wikipedia",
                url = "https://en.m.wikipedia.org",
                domain = "en.m.wikipedia.org",
                category = "Reference",
                isPinned = false,
            ),
            BookmarkEntity(
                title = "SampleLib Audio",
                url = "https://samplelib.com/sample-mp3.html",
                domain = "samplelib.com",
                category = "Audio",
                isPinned = false,
            ),
        )
    }
}
