package purpl.feign.data.bookmarks

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookmarksRepository @Inject constructor(private val dao: BookmarkDao) {

    fun observeAll(): Flow<List<Bookmark>> = dao.observeAll()

    suspend fun getAll(): List<Bookmark> = dao.getAll()

    suspend fun getById(id: Long): Bookmark? = dao.getById(id)

    suspend fun upsert(bookmark: Bookmark): Long =
        if (bookmark.id == 0L) {
            dao.insert(bookmark.copy(sortOrder = dao.nextOrder(), createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
        } else {
            dao.update(bookmark.copy(updatedAt = System.currentTimeMillis())); bookmark.id
        }

    suspend fun delete(bookmark: Bookmark) = dao.delete(bookmark)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    /** Persists a new order for the given bookmark ids (dragged into this order). */
    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> dao.updateOrder(id, index) }
    }

    suspend fun clearAll() = dao.clearAll()

    suspend fun count(): Int = dao.count()

    // ---- JSON import/export (used by manual export, import, and auto-backup) ----

    fun toJson(bookmarks: List<Bookmark>): String {
        val arr = JSONArray()
        bookmarks.forEach { b ->
            val o = JSONObject()
                .put("label", b.label)
                .put("lat", b.lat)
                .put("lng", b.lng)
            if (b.zoom != null) o.put("zoom", b.zoom)
            arr.put(o)
        }
        return arr.toString(2)
    }

    fun fromJson(json: String): List<Bookmark> {
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val lat = o.optDouble("lat", Double.NaN)
                    val lng = o.optDouble("lng", Double.NaN)
                    if (lat.isNaN() || lng.isNaN() || o.isNull("label")) continue
                    add(
                        Bookmark(
                            label = o.optString("label", "Bookmark"),
                            lat = lat,
                            lng = lng,
                            zoom = if (o.has("zoom")) o.optDouble("zoom", Double.NaN).takeIf { !it.isNaN() } else null,
                        )
                    )
                }
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    /** Imports JSON bookmarks (skipping exact duplicates by label+coords). Returns imported count. */
    suspend fun importJson(json: String): Int {
        val incoming = fromJson(json)
        if (incoming.isEmpty()) return 0
        val existing = dao.getAll().map { it.label to (it.lat to it.lng) }.toSet()
        var count = 0
        incoming.forEach { b ->
            if (b.label to (b.lat to b.lng) !in existing) {
                dao.insert(b)
                count++
            }
        }
        return count
    }

    /** True if a bookmark already exists at the given coordinates (within ~1m). */
    suspend fun hasAt(lat: Double, lng: Double): Boolean = dao.existsAt(lat, lng)

    fun observeByName(): Flow<List<Bookmark>> = dao.observeByName()

    fun observeByLastUsed(): Flow<List<Bookmark>> = dao.observeByLastUsed()

    fun observeByDateAdded(): Flow<List<Bookmark>> = dao.observeByDateAdded()

    fun observeByCustomOrder(): Flow<List<Bookmark>> = dao.observeByCustomOrder()

    /** Updates last_used_at for a bookmark when it's selected. */
    suspend fun markUsed(id: Long) {
        dao.getById(id)?.let { b ->
            dao.update(b.copy(lastUsedAt = System.currentTimeMillis()))
        }
    }
}