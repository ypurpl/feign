package purpl.feign.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic (user-configured N-day) auto-backup of bookmarks to the chosen SAF folder.
 * Delegates the actual write to [BackupManager].
 */
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backupManager: BackupManager,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        if (backupManager.backupNow() == null) Result.success() else Result.retry()
}
