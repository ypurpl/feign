package purpl.feign.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.settings.SettingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Periodic (user-configured N-day) auto-backup of bookmarks to a user-chosen SAF
 * folder. Fully offline; no storage permission (persistable tree URI instead).
 */
class BackupWorker @AssistedInject constructor(
    @ApplicationContext private val context: Context,
    @Assisted params: WorkerParameters,
    private val bookmarks: BookmarksRepository,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = settings.settings.first()
        val treeUri = prefs.backupFolderUri?.let(Uri::parse) ?: return Result.failure()
        val json = bookmarks.toJson(bookmarks.getAll())

        val stamped = STAMP.format(Date()) + ".json"
        val created = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                treeUri,
                "application/json",
                "feign-backup-$stamped",
            )
        }.getOrNull()
        if (created == null) return Result.retry()

        val ok = runCatching {
            context.contentResolver.openOutputStream(created)?.use { it.write(json.toByteArray()) }
        }.isSuccess
        if (!ok) return Result.retry()

        prune(treeUri, keep = 10)
        settings.setLastBackupAt(System.currentTimeMillis())
        return Result.success()
    }

    private fun prune(treeUri: Uri, keep: Int) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        val list = context.contentResolver.query(children, null, null, null, null) ?: return
        val docs = mutableListOf<Pair<String, Long>>()
        list.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                val name = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
                val mime = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE))
                if (!name.startsWith("feign-backup-")) continue
                val last = c.getLong(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED))
                docs += (id to last)
            }
        }
        docs.sortedByDescending { it.second }.drop(keep).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, id)) }
        }
    }

    companion object {
        private val STAMP = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    }
}
