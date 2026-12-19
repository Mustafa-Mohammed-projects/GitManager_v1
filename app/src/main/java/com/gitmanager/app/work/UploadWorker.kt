package com.gitmanager.app.work

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gitmanager.app.data.local.UploadJobStore
import com.gitmanager.app.data.repository.GitHubRepository
import com.gitmanager.app.domain.Change
import com.gitmanager.app.domain.toAppMessage
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted private val appCtx: Context,
    @Assisted params: WorkerParameters,
    private val repo: GitHubRepository,
    private val jobs: UploadJobStore
) : CoroutineWorker(appCtx, params) {

    companion object {
        const val CHANNEL = "uploads"
        const val KEY_JOB = "job"
    }

    private val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun notif(text: String, pct: Int, ongoing: Boolean): Notification =
        NotificationCompat.Builder(appCtx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("GitManager")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .apply { if (ongoing) setProgress(100, pct, pct == 0) }
            .build()

    private fun info(nid: Int, text: String, pct: Int): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= 29)
            ForegroundInfo(nid, notif(text, pct, true), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(nid, notif(text, pct, true))

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_JOB) ?: return Result.failure()
        val job = jobs.load(id) ?: return Result.failure(workDataOf("error" to "بيانات الرفع غير موجودة"))
        val nid = id.hashCode()
        try { setForeground(info(nid, "جارٍ التحضير…", 0)) } catch (_: Exception) { }

        return try {
            repo.ensureBranch(job.owner, job.repo, job.branch, job.createFrom)
            val changes = ArrayList<Change>()
            val total = job.files.size
            job.files.forEachIndexed { i, f ->
                var last = 0L
                val sha = repo.uploadBlob(job.owner, job.repo, Uri.parse(f.uri)) { bytes ->
                    val now = System.currentTimeMillis()
                    if (now - last > 400) {
                        last = now
                        val pct = if (f.size > 0) (bytes * 100 / f.size).toInt().coerceIn(0, 100) else 0
                        setProgressAsync(workDataOf("file" to f.name, "pct" to pct, "done" to i, "total" to total))
                        nm.notify(nid, notif("(${i + 1}/$total) ${f.name} — $pct%", pct, true))
                    }
                }
                changes += Change(f.repoPath, sha)
            }
            setProgress(workDataOf("file" to "", "pct" to 100, "done" to total, "total" to total))
            repo.commitChanges(job.owner, job.repo, job.branch, changes, job.message)
            jobs.delete(id)
            nm.notify(nid, notif("تم رفع $total ملف بنجاح ✓", 100, false))
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.toAppMessage()
            val permanent = e is HttpException && e.code() in intArrayOf(401, 403, 404, 422)
            if (!permanent && runAttemptCount < 6) {
                nm.notify(nid, notif("انقطع الرفع، ستُعاد المحاولة تلقائياً…", 0, true))
                Result.retry()
            } else {
                jobs.delete(id)
                nm.notify(nid, notif("فشل الرفع: $msg", 0, false))
                Result.failure(workDataOf("error" to msg))
            }
        }
    }
}
