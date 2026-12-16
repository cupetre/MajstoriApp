package mk.rapportino.app.recording

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import mk.rapportino.app.data.Api
import mk.rapportino.app.data.ApiRejected
import mk.rapportino.app.data.SessionStore
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Sends the outbox to the server when there is signal, even if the app is closed.
 * A file is deleted from the phone only after the server has it.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val session = SessionStore(applicationContext).load() ?: return Result.success() // sent after the next log in
        val api = Api.fromBuildConfig(session) ?: return Result.success()
        val outbox = Outbox.of(applicationContext.filesDir, session.account.id)
        for (file in outbox.pending()) {
            try {
                api.upload(file)
                file.delete()
            } catch (e: ApiRejected) {
                // Logged out, or a file the server refuses: retrying won't help. The note stays on the phone.
                return Result.failure()
            } catch (e: IOException) {
                return Result.retry()
            }
        }
        return Result.success()
    }

    companion object {
        const val NAME = "upload-voice-notes"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // Append: a note saved while an upload runs still gets its turn.
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
