package com.team.wellbeing.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.team.wellbeing.MainActivity
import com.team.wellbeing.R

/** Local alarms and notifications for focus-session start and completion. */
object FocusSessionNotifications {
    const val ACTION_SCHEDULED_START = "com.team.wellbeing.action.FOCUS_SCHEDULED_START"
    const val ACTION_TIMER_COMPLETE = "com.team.wellbeing.action.FOCUS_TIMER_COMPLETE"
    const val EXTRA_TASK_ID = "focus_task_id"
    const val EXTRA_TASK_TITLE = "focus_task_title"
    const val EXTRA_START_AT = "focus_start_at"
    const val EXTRA_DURATION_MINUTES = "focus_duration_minutes"
    private const val CHANNEL_ID = "focus_sessions"
    private const val MANUAL_TIMER_REQUEST_CODE = 7_001

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Focus session reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Alerts when a focus session starts or finishes."
                }
            )
        }
    }

    fun scheduleManualCompletion(context: Context, deadlineElapsedMillis: Long) {
        scheduleCompletionAlarm(context, MANUAL_TIMER_REQUEST_CODE, deadlineElapsedMillis, 0L, "Focus session")
    }

    fun scheduleTaskStart(context: Context, taskId: Long, title: String, startAtMillis: Long, durationMinutes: Int) {
        val intent = Intent(context, FocusSessionAlarmReceiver::class.java).apply {
            action = ACTION_SCHEDULED_START
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
            putExtra(EXTRA_START_AT, startAtMillis)
            putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
        }
        val pending = PendingIntent.getBroadcast(
            context, requestCode(taskId), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager(context)?.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            startAtMillis,
            pending
        )
    }

    fun scheduleTaskCompletion(context: Context, taskId: Long, title: String, deadlineElapsedMillis: Long) {
        scheduleCompletionAlarm(context, requestCode(taskId), deadlineElapsedMillis, taskId, title)
    }

    fun cancelManualCompletion(context: Context) = cancel(context, MANUAL_TIMER_REQUEST_CODE, ACTION_TIMER_COMPLETE)

    fun cancelTaskStart(context: Context, taskId: Long) = cancel(context, requestCode(taskId), ACTION_SCHEDULED_START)

    fun cancelTaskCompletion(context: Context, taskId: Long) = cancel(context, requestCode(taskId), ACTION_TIMER_COMPLETE)

    fun showStartNotification(context: Context, taskId: Long, taskTitle: String) {
        showNotification(context, notificationId(taskId, 1), "Focus session starting", taskTitle)
    }

    fun showCompletionNotification(context: Context, taskId: Long = 0L, taskTitle: String = "Focus session") {
        if (taskId > 0L) {
            showNotification(context, notificationId(taskId, 2), "Focus session complete", "$taskTitle is finished. Your habit has been saved.")
        } else {
            showNotification(context, 7_001, "Focus session complete", "Your focus timer has finished.")
        }
    }

    private fun notificationId(taskId: Long, suffix: Int): Int =
        20_000 + ((taskId % 1_000_000L).toInt() * 2) + suffix

    internal fun showNotification(context: Context, id: Int, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        createChannel(context)
        val openApp = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_focus)
            .setContentTitle(title)
            .setContentText(message)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(id, notification)
    }

    private fun scheduleCompletionAlarm(
        context: Context,
        requestCode: Int,
        deadlineElapsedMillis: Long,
        taskId: Long,
        title: String
    ) {
        val intent = Intent(context, FocusSessionAlarmReceiver::class.java).apply {
            action = ACTION_TIMER_COMPLETE
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
        }
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager(context)?.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            deadlineElapsedMillis.coerceAtLeast(SystemClock.elapsedRealtime()),
            pending
        )
    }

    private fun cancel(context: Context, requestCode: Int, action: String) {
        val pending = PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, FocusSessionAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager(context)?.cancel(pending)
        pending.cancel()
    }

    private fun alarmManager(context: Context): AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    private fun requestCode(taskId: Long): Int = (taskId % 1_000_000L).toInt() + 10_000
}

class FocusSessionAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FocusSessionNotifications.createChannel(context)
        val taskId = intent.getLongExtra(FocusSessionNotifications.EXTRA_TASK_ID, 0L)
        val title = intent.getStringExtra(FocusSessionNotifications.EXTRA_TASK_TITLE) ?: "Focus session"
        when (intent.action) {
            FocusSessionNotifications.ACTION_SCHEDULED_START -> {
                val scheduledStart = intent.getLongExtra(FocusSessionNotifications.EXTRA_START_AT, System.currentTimeMillis())
                val duration = intent.getIntExtra(
                    FocusSessionNotifications.EXTRA_DURATION_MINUTES,
                    FocusSessionTimer.DEFAULT_DURATION_MINUTES
                ).coerceIn(FocusSessionTimer.MIN_DURATION_MINUTES, FocusSessionTimer.MAX_DURATION_MINUTES)
                val taskCanStart = ResilioDatabase(context).use { database ->
                    val task = database.getFocusTasks().firstOrNull { it.id == taskId }
                    if (task == null || task.isCompleted) false else {
                        database.markFocusTaskStarted(taskId, scheduledStart)
                        true
                    }
                }
                if (!taskCanStart) return
                val remainingMillis = (scheduledStart + FocusSessionTimer.durationMillis(duration) - System.currentTimeMillis()).coerceAtLeast(0L)
                val deadlineElapsed = SystemClock.elapsedRealtime() + remainingMillis
                if (remainingMillis > 0L) {
                    FocusSessionNotifications.scheduleTaskCompletion(context, taskId, title, deadlineElapsed)
                    FocusSessionNotifications.showStartNotification(context, taskId, title)
                } else {
                    completeTask(context, taskId, title)
                }
            }
            FocusSessionNotifications.ACTION_TIMER_COMPLETE -> {
                if (taskId > 0L) completeTask(context, taskId, title)
                else FocusSessionNotifications.showCompletionNotification(context)
            }
        }
    }

    private fun completeTask(context: Context, taskId: Long, title: String) {
        ResilioDatabase(context).use { database ->
            database.markFocusTaskSessionCompleted(taskId, System.currentTimeMillis())
            database.setHabitCompleted(localDateKey(), "focused_session", true)
        }
        FocusSessionNotifications.showCompletionNotification(context, taskId, title)
    }
}
