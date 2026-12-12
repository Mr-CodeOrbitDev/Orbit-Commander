package dev.codeorbit.commander

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.Gson
import dev.codeorbit.commander.core.*
import java.util.concurrent.TimeUnit

object Watch {
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("watch", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("watch")
    }
}

/** Checks every linked project and notifies when a deploy or CI run reaches a final state. */
class WatchWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = ctx.getSharedPreferences("projects", Context.MODE_PRIVATE)
        val seen = ctx.getSharedPreferences("watch", Context.MODE_PRIVATE)
        val list = try {
            Gson().fromJson(prefs.getString("list", "[]"), Array<LinkedProject>::class.java).toList()
        } catch (e: Exception) {
            return Result.success()
        }
        if (list.isEmpty()) return Result.success()

        val store = SecureTokenStore(ctx)
        val vercel = buildApi(store, "https://api.vercel.com/", Service.VERCEL, GoLiveVercel::class.java)
        val github = buildApi(
            store, "https://api.github.com/", Service.GITHUB, GitHubApi::class.java,
            mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
        )

        for (p in list) {
            try {
                val d = vercel.deployments(p.vercelId).deployments?.firstOrNull()
                if (d != null) {
                    val text = when (d.state?.lowercase()) {
                        "ready" -> "Deploy is live"
                        "error" -> "Deploy failed"
                        else -> null
                    }
                    observe(seen, "${p.id}:v", "${d.uid}:${d.state}", p.name, text)
                }
            } catch (e: Exception) { }
            try {
                val (o, r) = p.repo.split("/")
                val run = github.runs(o, r, 1).runs?.firstOrNull()
                if (run != null) {
                    val text = when (run.conclusion?.lowercase()) {
                        "success" -> "CI passed"
                        "failure" -> "CI failed"
                        else -> null
                    }
                    observe(seen, "${p.id}:g", "${run.id}:${run.conclusion ?: run.status}", p.name, text)
                }
            } catch (e: Exception) { }
        }
        return Result.success()
    }

    /** Notify only when a known value changed into a final state; the first sighting is just stored. */
    private fun observe(seen: android.content.SharedPreferences, key: String, value: String, title: String, text: String?) {
        val old = seen.getString(key, null)
        seen.edit().putString(key, value).apply()
        if (old != null && old != value && text != null) notify(key.hashCode(), title, text)
    }

    private fun notify(id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("deploys", "Deploy and CI alerts", NotificationManager.IMPORTANCE_DEFAULT))
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pi = launch?.let { PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val n = Notification.Builder(ctx, "deploys")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)
    }
}
