package purpl.feign.data.bookmarks

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks ORDER BY sort_order ASC, updated_at DESC")
    fun observeAll(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY sort_order ASC, updated_at DESC")
    suspend fun getAll(): List<Bookmark>

    @Query("SELECT * FROM bookmarks WHERE id = :id")
    suspend fun getById(id: Long): Bookmark?

    @Insert
    suspend fun insert(bookmark: Bookmark): Long

    @Update
    suspend fun update(bookmark: Bookmark)

    @Delete
    suspend fun delete(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM bookmarks")
    suspend fun nextOrder(): Int

    @Query("UPDATE bookmarks SET sort_order = :order WHERE id = :id")
    suspend fun updateOrder(id: Long, order: Int)

    @Query("SELECT 1 FROM bookmarks WHERE lat = :lat AND lng = :lng LIMIT 1")
    suspend fun existsAt(lat: Double, lng: Double): Boolean

    @Query("SELECT * FROM bookmarks ORDER BY label ASC")
    fun observeByName(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY last_used_at DESC")
    fun observeByLastUsed(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY created_at DESC")
    fun observeByDateAdded(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY sort_order ASC, updated_at DESC")
    fun observeByCustomOrder(): Flow<List<Bookmark>>
}