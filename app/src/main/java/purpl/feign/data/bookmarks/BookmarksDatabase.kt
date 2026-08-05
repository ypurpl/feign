package purpl.feign.data.bookmarks

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Database(entities = [Bookmark::class], version = 1, exportSchema = false)
abstract class BookmarksDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        fun build(context: Context): BookmarksDatabase =
            Room.databaseBuilder(context, BookmarksDatabase::class.java, "feign_bookmarks.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
