package purpl.feign.data.backup

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import purpl.feign.data.settings.AppSettings
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val workManager get() = WorkManager.getInstance(context)

    /** Immediate one-off backup ("Backup now"). */
    fun backupNow() {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build())
            .build()
        workManager.enqueueUniqueWork(UNIQUE_NAME_NOW, ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun ensureScheduled(settings: Flow<AppSettings>) = reschedule(settings)

    suspend fun reschedule(settings: Flow<AppSettings>) {
        val prefs = settings.first()
        val enabled = prefs.backupIntervalDays > 0 && prefs.backupFolderUri != null
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val interval = Duration.ofDays(prefs.backupIntervalDays.toLong())
        val request = PeriodicWorkRequestBuilder<BackupWorker>(interval)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build()
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    companion object {
        private const val UNIQUE_NAME = "bookmarks_auto_backup"
        private const val UNIQUE_NAME_NOW = "bookmarks_backup_now"
    }
}
