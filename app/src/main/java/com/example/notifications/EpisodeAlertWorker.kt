package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.RecentEpisodeItem
import com.example.data.remote.AniListClient
import com.example.data.repository.LocalDataRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class EpisodeAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferences(applicationContext)
        val isManualCheck = inputData.getBoolean(KEY_MANUAL_CHECK, false)
        if (!isManualCheck && !prefs.getAlertsEnabledNow()) {
            return Result.success()
        }

        return try {
            val bundle = AniListClient.fetchHomeBundle()
            val recent = bundle.recentEpisodes
            prefs.setLastEpisodeSyncMs(System.currentTimeMillis())

            if (recent.isEmpty()) {
                return Result.success()
            }

            val localRepo = LocalDataRepository(applicationContext)
            val watchlistIds = localRepo.observeWatchlist().first().map { it.malId }.toSet()
            val alreadyNotified = prefs.getNotifiedEpisodeIdsNow()

            val candidates = recent.filter { ep ->
                val uniqueId = episodeKey(ep)
                isManualCheck || uniqueId !in alreadyNotified
            }

            val watchlistMatches = candidates.filter { it.anime.malId in watchlistIds }
            val toNotify = when {
                watchlistMatches.isNotEmpty() -> watchlistMatches.take(2)
                isManualCheck -> candidates.take(2)
                else -> candidates.take(1)
            }

            if (toNotify.isNotEmpty()) {
                ensureNotificationChannel(applicationContext)
                if (hasNotificationPermission(applicationContext)) {
                    toNotify.forEachIndexed { idx, ep ->
                        postEpisodeNotification(
                            context = applicationContext,
                            ep = ep,
                            isWatchlistMatch = ep.anime.malId in watchlistIds,
                            notificationId = NOTIFICATION_BASE_ID + idx + (ep.anime.malId % 500)
                        )
                    }
                    prefs.addNotifiedEpisodeIds(toNotify.map(::episodeKey))
                } else {
                    Log.d(TAG, "POST_NOTIFICATIONS not granted; skipped notification post.")
                }
            }

            Result.success(workDataOf(KEY_FOUND_COUNT to recent.size))
        } catch (e: Exception) {
            Log.w(TAG, "Episode alert check failed", e)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private fun episodeKey(ep: RecentEpisodeItem): String = "${ep.anime.malId}_ep${ep.episode}"

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "New Anime Episodes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when newly aired episodes arrive for your watchlist and trending anime."
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postEpisodeNotification(
        context: Context,
        ep: RecentEpisodeItem,
        isWatchlistMatch: Boolean,
        notificationId: Int
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_MAL_ID, ep.anime.malId)
            putExtra(EXTRA_OPEN_TITLE, ep.anime.bestTitle)
            putExtra(EXTRA_OPEN_IMAGE, ep.anime.imageUrl)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val labelPrefix = if (isWatchlistMatch) "Watchlist Update" else "Just Aired"
        val streamSite = ep.anime.streamingLinks.firstOrNull()?.site
        val contentText = buildString {
            append("$labelPrefix • Episode ${ep.episode}")
            if (!streamSite.isNullOrBlank()) {
                append(" • Watch on $streamSite")
            } else {
                append(" • Tap to open free official sources")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(ep.anime.bestTitle)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }.onFailure { err ->
            Log.w(TAG, "Unable to display notification", err)
        }
    }

    companion object {
        const val CHANNEL_ID = "dabba_tv_new_episodes"
        const val EXTRA_OPEN_MAL_ID = "open_mal_id"
        const val EXTRA_OPEN_TITLE = "open_title"
        const val EXTRA_OPEN_IMAGE = "open_image"
        private const val TAG = "EpisodeAlertWorker"
        private const val PERIODIC_WORK_NAME = "dabba_tv_episode_alert_periodic"
        private const val MANUAL_WORK_NAME = "dabba_tv_episode_alert_manual"
        private const val KEY_MANUAL_CHECK = "manual_check"
        private const val KEY_FOUND_COUNT = "found_count"
        private const val NOTIFICATION_BASE_ID = 4100

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<EpisodeAlertWorker>(
                repeatInterval = 4,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun runCheckNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<EpisodeAlertWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_MANUAL_CHECK to true))
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                MANUAL_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
