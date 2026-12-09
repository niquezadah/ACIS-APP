package cl.acis.app.connected

import android.content.Context
import androidx.work.*
import cl.acis.app.data.local.SessionStorage
import cl.acis.app.repository.FieldStores
import cl.acis.app.repository.SyncConflict
import java.io.IOException
import retrofit2.HttpException

/** WorkManager conserva el nombre completo de esta clase en los trabajos ya encolados. */
class FieldWorker(private val ctx: Context, params: WorkerParameters) :
    CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val session = SessionStorage(ctx).load() ?: return Result.success()
        if (session.profile.id != inputData.getString("account")) return Result.success()
        return try {
            FieldStores.forSession(ctx, session, Companion::schedule).sync()
            Result.success()
        } catch (e: SyncConflict) {
            Result.failure()
        } catch (e: IOException) {
            Result.retry()
        } catch (e: HttpException) {
            if (e.code() >= 500) Result.retry() else Result.failure()
        }
    }

    companion object {
        fun schedule(ctx: Context, id: String) {
            val request =
                OneTimeWorkRequestBuilder<FieldWorker>().setInputData(workDataOf("account" to id))
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                    ).build()
            WorkManager.getInstance(ctx)
                .enqueueUniqueWork("ordenes-" + id, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
