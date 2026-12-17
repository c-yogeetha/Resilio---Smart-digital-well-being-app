package com.team.wellbeing.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.team.wellbeing.MainActivity
import com.team.wellbeing.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar

/** One app's foreground use during the previous completed late-night window. */
data class LateNightAppUsage(
    val dateKey: String,
    val packageName: String,
    val appLabel: String,
    val foregroundMillis: Long,
    val activity: String? = null,
    val activityDetail: String? = null,
    val intentional: Boolean? = null,
    val productive: Boolean? = null
) {
    val isReviewed: Boolean get() = productive != null
    val shouldFlag: Boolean get() = productive == false
}

enum class LateNightActivity(val label: String) {
    STUDY("Studying or coursework"), WORK("Work or responsibilities"),
    MESSAGING("Messaging or socialising"), SOCIAL_MEDIA("Social media"),
    VIDEO("Videos or entertainment"), GAMING("Gaming"), BROWSING("General browsing"), OTHER("Something else");

    companion object {
        fun from(value: String?): LateNightActivity? = entries.firstOrNull { it.name == value }
    }
}

internal data class LateNightUsageEvent(val time: Long, val type: Int, val packageName: String, val className: String)

/**
 * Keeps foreground attribution focused on user-facing apps. The default launcher,
 * Android System UI, Resilio itself and non-launchable system components are not
 * meaningful intentional app-use rows for a user's overnight review.
 */
internal fun shouldIncludeLateNightPackage(
    packageName: String,
    ownPackageName: String,
    defaultHomePackageName: String?,
    hasLaunchIntent: Boolean,
    systemUiPackageName: String = "com.android.systemui"
): Boolean = packageName.isNotBlank() &&
    packageName != ownPackageName &&
    packageName != defaultHomePackageName &&
    packageName != systemUiPackageName &&
    hasLaunchIntent

/** Attributes each foreground interval to the most recently resumed app, avoiding multi-window double counting. */
internal fun aggregateLateNightUsage(
    events: List<LateNightUsageEvent>, startMillis: Long, endMillis: Long, excludedPackage: String
): Map<String, Long> {
    if (endMillis <= startMillis) return emptyMap()
    val active = linkedMapOf<String, String>()
    val totals = linkedMapOf<String, Long>()
    var foregroundPackage: String? = null
    var lastTimestamp = startMillis
    fun accrue(until: Long) {
        val owner = foregroundPackage
        if (owner != null && owner != excludedPackage) {
            totals[owner] = (totals[owner] ?: 0L) + (until - lastTimestamp).coerceAtLeast(0L)
        }
        lastTimestamp = until
    }
    events.asSequence().filter { it.time < endMillis }.sortedBy { it.time }.forEach { event ->
        val time = event.time.coerceAtLeast(startMillis)
        if (time > lastTimestamp) accrue(time)
        val key = "${event.packageName}/${event.className}"
        when (event.type) {
            UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                if (event.packageName.isNotBlank() && event.packageName != excludedPackage) {
                    active[key] = event.packageName
                    foregroundPackage = event.packageName
                }
            }
            UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED, UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                active.remove(key)
                if (foregroundPackage == event.packageName) foregroundPackage = active.values.lastOrNull()
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> {
                active.clear(); foregroundPackage = null
            }
        }
    }
    if (lastTimestamp < endMillis) accrue(endMillis)
    return totals.filterValues { it > 0L }
}

object LateNightUsageRepository {
    const val WINDOW_START_HOUR = 22
    const val WINDOW_START_MINUTE = 30
    const val WINDOW_END_HOUR = 5
    const val REVIEW_HOUR = 8

    fun previousNightWindow(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Triple<String, Long, Long> {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val endDate = if (now.toLocalTime().isBefore(LocalTime.of(REVIEW_HOUR, 0))) now.toLocalDate().minusDays(1) else now.toLocalDate()
        val startDate = endDate.minusDays(1)
        val start = startDate.atTime(WINDOW_START_HOUR, WINDOW_START_MINUTE).atZone(zone).toInstant().toEpochMilli()
        val end = endDate.atTime(WINDOW_END_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
        return Triple(endDate.toString(), start, end)
    }

    fun collectPreviousNight(context: Context, nowMillis: Long = System.currentTimeMillis()): List<LateNightAppUsage>? {
        if (!UsageStatsRepository.hasUsageAccess(context)) return null
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val (dateKey, start, end) = previousNightWindow(nowMillis)
        val queried = try {
            manager.queryEvents((start - 24L * 60L * 60L * 1000L).coerceAtLeast(0L), end)
        } catch (_: SecurityException) { return null } ?: return null
        val defaultHomeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        val defaultHomePackage = context.packageManager
            .resolveActivity(defaultHomeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        val events = mutableListOf<LateNightUsageEvent>()
        val event = UsageEvents.Event()
        while (queried.hasNextEvent()) {
            queried.getNextEvent(event)
            events += LateNightUsageEvent(event.timeStamp, event.eventType, event.packageName.orEmpty(), event.className.orEmpty())
        }
        val durations = aggregateLateNightUsage(events, start, end, context.packageName)
        return durations.mapNotNull { (packageName, duration) ->
            val launchable = try {
                context.packageManager.getLaunchIntentForPackage(packageName) != null
            } catch (_: RuntimeException) {
                false
            }
            if (!shouldIncludeLateNightPackage(
                    packageName = packageName,
                    ownPackageName = context.packageName,
                    defaultHomePackageName = defaultHomePackage,
                    hasLaunchIntent = launchable
                )) return@mapNotNull null
            val label = try {
                val info = if (Build.VERSION.SDK_INT >= 33) context.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
                    else @Suppress("DEPRECATION") context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(info).toString()
            } catch (_: PackageManager.NameNotFoundException) { null }
            label?.takeIf { duration >= 60_000L }?.let {
                val normalized = (it + " " + packageName).lowercase()
                val knownUnproductive = listOf("netflix", "prime video", "disney+", "hotstar", "youtube music", "twitch", "mx player").any(normalized::contains)
                LateNightAppUsage(dateKey, packageName, it, duration, productive = if (knownUnproductive) false else null)
            }
        }.sortedByDescending { it.foregroundMillis }
    }
}

object LateNightReviewScheduler {
    const val ACTION_REVIEW = "com.team.wellbeing.action.LATE_NIGHT_REVIEW"
    private const val REQUEST_CODE = 8_105
    private const val CHANNEL_ID = "late_night_review"

    fun scheduleNext(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val zone = ZoneId.systemDefault()
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var next = now.toLocalDate().atTime(LateNightUsageRepository.REVIEW_HOUR, 0).atZone(zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val intent = Intent(context, LateNightReviewReceiver::class.java).setAction(ACTION_REVIEW)
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }

    fun notifyReviewAvailable(context: Context, count: Int) {
        if (count <= 0) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Late-night usage review", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Review how you used your phone during the late-night window."
            }
        )
        val open = PendingIntent.getActivity(context, REQUEST_CODE, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(REQUEST_CODE, Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_focus)
            .setContentTitle("Your late-night usage is ready to review")
            .setContentText("Review the apps and time spent during your late-night window.")
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

class LateNightReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != LateNightReviewScheduler.ACTION_REVIEW) return
        val pending = goAsync()
        Thread {
            try {
                ResilioDatabase(context).use { db ->
                    if (UsageStatsRepository.hasUsageAccess(context)) {
                        val now = System.currentTimeMillis()
                        val rows = LateNightUsageRepository.collectPreviousNight(context, now)
                        if (rows != null) {
                            val dateKey = LateNightUsageRepository.previousNightWindow(now).first
                            db.replaceLateNightUsage(dateKey, rows)
                            db.markLateNightWindowCollected(dateKey, now)
                            val count = db.getLateNightUsage(dateKey).count { !it.isReviewed }
                            LateNightReviewScheduler.notifyReviewAvailable(context, count)
                        }
                    }
                }
            } catch (exception: Exception) {
                Log.e("ResilioLateNight", "Unable to collect or notify the late-night usage review.", exception)
            } finally {
                LateNightReviewScheduler.scheduleNext(context)
                pending.finish()
            }
        }.start()
    }
}

class LateNightBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) LateNightReviewScheduler.scheduleNext(context)
    }
}
