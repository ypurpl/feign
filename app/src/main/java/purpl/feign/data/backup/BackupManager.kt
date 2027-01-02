package purpl.feign.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import purpl.feign.data.bookmarks.BookmarksRepository
import purpl.feign.data.settings.SettingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes a JSON backup of bookmarks into the user-chosen SAF folder (must have been
 * granted a persistable tree permission). Shared by the periodic BackupWorker and the
 * user-triggered "Backup now"; records the last-backup timestamp on success.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bookmarks: BookmarksRepository,
    private val settings: SettingsRepository,
) {
    /** @return null on success, otherwise an explanatory error message. */
    suspend fun backupNow(): String? {
        val treeUri = settings.settings.first().backupFolderUri?.let(Uri::parse)
            ?: return "Choose a backup folder first."
        val json = bookmarks.toJson(bookmarks.getAll())

        if (isSubFolder(treeUri)) return "Pick a top-level folder — this device can't write into sub-folders."
        val created = try {
            DocumentsContract.createDocument(
                context.contentResolver,
                folderDocument(treeUri),
                "application/json",
                "feign-backup-${STAMP.format(Date())}.json",
            )
        } catch (e: Exception) {
            android.util.Log.e("BackupManager", "createDocument failed", e)
            return "Couldn't create backup file: ${e.message ?: e.javaClass.simpleName}"
        } ?: return "Couldn't create backup file — folder may not allow writing."

        val written = runCatching {
            context.contentResolver.openOutputStream(created)?.use { it.write(json.toByteArray()) }
        }.isSuccess
        if (!written) return "Couldn't write the backup — the folder's access may have been revoked."

        prune(treeUri, keep = 10)
        settings.setLastBackupAt(System.currentTimeMillis())
        return null
    }

    /** @return true if a probe file can be created+deleted in the folder. */
    suspend fun checkWritable(treeUri: Uri): Boolean {
        if (isSubFolder(treeUri)) return false
        return try {
            val probe = DocumentsContract.createDocument(
                context.contentResolver, folderDocument(treeUri), "application/octet-stream",
                "feign-probe-${System.currentTimeMillis()}",
            ) ?: run {
                android.util.Log.e("BackupManager", "checkWritable: createDocument returned null")
                return false
            }
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, probe) }
            true
        } catch (e: Exception) {
            android.util.Log.e("BackupManager", "checkWritable failed", e)
            false
        }
    }

    /** Lists available backup files in the SAF folder. */
    suspend fun listBackups(): List<BackupInfo> {
        val treeUri = settings.settings.first().backupFolderUri?.let(Uri::parse)
            ?: return emptyList()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        val list = context.contentResolver.query(children, null, null, null, null) ?: return emptyList()
        val result = mutableListOf<BackupInfo>()
        list.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                val name = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
                if (!name.startsWith("feign-backup-")) continue
                val last = c.getLong(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED))
                result.add(BackupInfo(id, name, last))
            }
        }
        return result.sortedByDescending { it.lastModified }
    }

    /** Restores bookmarks from a specific backup file. Returns imported count or error. */
    suspend fun restoreFromBackup(backupId: String): Result<Int> {
        val treeUri = settings.settings.first().backupFolderUri?.let(Uri::parse)
            ?: return Result.failure(Exception("No backup folder configured"))
        val backupUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, backupId)
        return try {
            context.contentResolver.openInputStream(backupUri)?.use { stream ->
                val json = stream.readBytes().decodeToString()
                val count = bookmarks.importJson(json)
                Result.success(count)
            } ?: Result.failure(Exception("Could not open backup file"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** The folder's own document URI (avoids emulator tree-URI createDocument bug). */
    private fun folderDocument(treeUri: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    private fun isSubFolder(treeUri: Uri): Boolean =
        treeUri.toString().contains("%2F") || treeUri.path?.substringAfterLast('/')?.contains('/') == true

    private fun prune(treeUri: Uri, keep: Int) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        val list = context.contentResolver.query(children, null, null, null, null) ?: return
        val docs = mutableListOf<Pair<String, Long>>()
        list.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                val name = c.getString(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
                if (!name.startsWith("feign-backup-")) continue
                val last = c.getLong(c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED))
                docs += (id to last)
            }
        }
        docs.sortedByDescending { it.second }.drop(keep).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, id)) }
        }
    }

    data class BackupInfo(
        val id: String,
        val name: String,
        val lastModified: Long,
    )

    companion object {
        private val STAMP = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    }
}