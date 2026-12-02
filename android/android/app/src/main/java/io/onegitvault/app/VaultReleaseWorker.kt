package io.onegitvault.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.onegitvault.app.data.SecurePrefs
import io.onegitvault.app.rust.NativeRepository
import java.util.Calendar

class VaultReleaseWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SecurePrefs(applicationContext)
        val bookmarks = prefs.loadBookmarks()
        if (bookmarks.isEmpty()) return Result.success()

        val notifPrefs = applicationContext.getSharedPreferences(PREFS_WORKER, Context.MODE_PRIVATE)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return Result.success()
        ensureChannels(nm)

        val annotations = prefs.loadAnnotations()
        val watchedRepos = bookmarks.filter { annotations[it.id.toString()]?.watchReleases == true }
            .ifEmpty { bookmarks.take(5) }

        val repo = NativeRepository(prefs)
        val latestMap = repo.checkLatestReleasesBatch(watchedRepos.map { it.fullName })

        var alertedAny = false
        for (item in watchedRepos) {
            val match = latestMap[item.fullName.lowercase()] ?: continue
            val latestTag = match.first
            val key = "$KEY_LAST_ALERTED_TAG_PREFIX${item.fullName.lowercase()}"
            val prevTag = notifPrefs.getString(key, null)

            if (prevTag != null && prevTag != latestTag) {
                alertedAny = true
                postReleaseNotification(nm, item.name, item.fullName, latestTag, match.second)
            }
            notifPrefs.edit().putString(key, latestTag).apply()
        }

        if (watchedRepos.isNotEmpty()) {
            val first = watchedRepos.first()
            val firstTag = latestMap[first.fullName.lowercase()]?.first ?: first.latestRelease?.tagName.orEmpty()
            prefs.saveVaultWidgetRepo(first, firstTag, alertedAny)
            VaultReleaseWidgetProvider.notifyWidgetDataChanged(applicationContext)
        }

        maybePostSundayDigest(nm, notifPrefs, watchedRepos.size)
        return Result.success()
    }

    private fun ensureChannels(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_RELEASES,
                    "Vault Release Radar",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = "Alerts when watched GitHub repositories publish a new release or APK." },
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID_DIGEST,
                    "Weekly Open-Source Digest",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = "Weekly summary of your vaulted repositories." },
            )
        }
    }

    private fun postReleaseNotification(
        nm: NotificationManager,
        repoName: String,
        fullName: String,
        tag: String,
        hasApk: Boolean,
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("targetTab", "vault")
            putExtra("targetRepo", fullName)
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            fullName.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (hasApk) "New APK build $tag is ready to download." else "Published release $tag on GitHub."
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID_RELEASES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$repoName updated ($tag)")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(fullName.hashCode(), notif)
    }

    private fun maybePostSundayDigest(
        nm: NotificationManager,
        notifPrefs: android.content.SharedPreferences,
        count: Int,
    ) {
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY || cal.get(Calendar.HOUR_OF_DAY) < 9) return
        val weekStamp = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.WEEK_OF_YEAR)}"
        if (notifPrefs.getString(KEY_LAST_DIGEST_SUNDAY, null) == weekStamp) return

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("targetTab", "vault")
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            777,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID_DIGEST)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Weekly Open-Source Vault Digest")
            .setContentText("Release Radar is tracking $count repositories for updates & APKs.")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(777, notif)
        notifPrefs.edit().putString(KEY_LAST_DIGEST_SUNDAY, weekStamp).apply()
    }

    companion object {
        const val CHANNEL_ID_RELEASES = "vault_releases_channel"
        const val CHANNEL_ID_DIGEST = "vault_digest_channel"
        const val PREFS_WORKER = "ogv_worker_notifs"
        const val KEY_LAST_ALERTED_TAG_PREFIX = "last_alert_"
        const val KEY_LAST_DIGEST_SUNDAY = "last_digest_sunday"
    }
}
