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
import com.example.data.remote.AniListClient
import com.example.data.remote.OfficialYouTubeEpisode
import com.example.data.remote.OfficialYouTubeFeed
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
            // 1. Refresh all 19 official free Anime & Movie channels into local device cache
            val beforeIds = OfficialYouTubeFeed.loadCachedEpisodes(applicationContext)
                .map { "yt_${it.videoId}" }
                .toSet()
            val refreshedFeed = OfficialYouTubeFeed.fetchLatestOfficialEpisodes(applicationContext)

            // 2. Also refresh AniList airing schedule for episode tracking
            runCatching { AniListClient.fetchHomeBundle() }

            prefs.setLastEpisodeSyncMs(System.currentTimeMillis())

            if (refreshedFeed.isEmpty()) {
                return Result.success()
            }

            val alreadyNotified = prefs.getNotifiedEpisodeIdsNow()
            val playable = refreshedFeed.filter { it.isFullEpisode }
                .ifEmpty { refreshedFeed }

            val newItems = playable.filter { ep ->
                val key = "yt_${ep.videoId}"
                (isManualCheck || (key !in beforeIds && key !in alreadyNotified))
            }

            val toNotify = when {
                newItems.isNotEmpty() -> newItems.take(2)
                isManualCheck -> playable.take(1)
                else -> emptyList()
            }

            if (toNotify.isNotEmpty()) {
                ensureNotificationChannel(applicationContext)
                if (hasNotificationPermission(applicationContext)) {
                    toNotify.forEachIndexed { idx, ep ->
                        postInAppMediaNotification(
                            context = applicationContext,
                            ep = ep,
                            notificationId = NOTIFICATION_BASE_ID + idx + (kotlin.math.abs(ep.videoId.hashCode()) % 500)
                        )
                    }
                    prefs.addNotifiedEpisodeIds(toNotify.map { "yt_${it.videoId}" })
                } else {
                    Log.d(TAG, "POST_NOTIFICATIONS not granted; skipped notification post.")
                }
            }

            Result.success(workDataOf(KEY_FOUND_COUNT to refreshedFeed.size))
        } catch (e: Exception) {
            Log.w(TAG, "Auto-update sync failed", e)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "New Free Anime & Movies",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when new free anime episodes or movies are added to DABBA TV."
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

    private fun postInAppMediaNotification(
        context: Context,
        ep: OfficialYouTubeEpisode,
        notificationId: Int
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_VIDEO_ID, ep.videoId)
            putExtra(EXTRA_OPEN_TITLE, ep.title)
            putExtra(EXTRA_OPEN_CHANNEL, ep.channelName)
            putExtra(EXTRA_OPEN_TAG, ep.tag)
            putExtra(EXTRA_OPEN_IMAGE, ep.thumbnailUrl)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = "New ${ep.category.label} • ${ep.tag} • Tap to play inside DABBA TV"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(ep.title)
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
        const val EXTRA_OPEN_VIDEO_ID = "open_video_id"
        const val EXTRA_OPEN_TITLE = "open_title"
        const val EXTRA_OPEN_CHANNEL = "open_channel"
        const val EXTRA_OPEN_TAG = "open_tag"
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
