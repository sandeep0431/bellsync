package io.github.bellsync.app.platform.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.bellsync.app.R
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.platform.receiver.AttendanceActionReceiver
import io.github.bellsync.app.popup.AttendancePromptActivity

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureSilentChannel() {
        val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_reminders_description)
            setSound(null, null)
            enableVibration(false)
            vibrationPattern = null
            setShowBadge(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun postAttendanceReminder(
        classItem: TimetableClassItem,
        occurrenceDate: String,
        useFullScreenPrompt: Boolean
    ) {
        if (!hasNotificationPermission()) return
        ensureSilentChannel()

        val notificationId = notificationIdFor(classItem.id, occurrenceDate)
        val timeRange = TimeFormatters.formatTimeRange(
            classItem.startMinutesOfDay,
            classItem.endMinutesOfDay
        )

        val promptIntent = AttendancePromptActivity.createIntent(
            context = context,
            timetableClassId = classItem.id,
            occurrenceDate = occurrenceDate,
            subjectName = classItem.subjectName,
            timeRange = timeRange,
            room = classItem.room,
            faculty = classItem.faculty,
            notificationId = notificationId
        )

        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            promptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val presentIntent = AttendanceActionReceiver.createIntent(
            context = context,
            timetableClassId = classItem.id,
            occurrenceDate = occurrenceDate,
            status = AttendanceStatus.PRESENT,
            notificationId = notificationId
        )
        val presentPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            presentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val absentIntent = AttendanceActionReceiver.createIntent(
            context = context,
            timetableClassId = classItem.id,
            occurrenceDate = occurrenceDate,
            status = AttendanceStatus.ABSENT,
            notificationId = notificationId
        )
        val absentPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            absentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = buildString {
            append(timeRange)
            if (!classItem.room.isNullOrBlank()) {
                append(" • ")
                append(classItem.room)
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(classItem.subjectName)
            .setContentText("Are you attending? $subtitle")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(0)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Present", presentPendingIntent)
            .addAction(0, "Absent", absentPendingIntent)

        if (useFullScreenPrompt && canUseFullScreenIntent()) {
            builder.setFullScreenIntent(contentPendingIntent, true)
        }

        notificationManager.notify(notificationId, builder.build())
    }

    fun buildPromptIntent(
        classItem: TimetableClassItem,
        occurrenceDate: String
    ): Intent {
        val notificationId = notificationIdFor(classItem.id, occurrenceDate)
        val timeRange = TimeFormatters.formatTimeRange(
            classItem.startMinutesOfDay,
            classItem.endMinutesOfDay
        )
        return AttendancePromptActivity.createIntent(
            context = context,
            timetableClassId = classItem.id,
            occurrenceDate = occurrenceDate,
            subjectName = classItem.subjectName,
            timeRange = timeRange,
            room = classItem.room,
            faculty = classItem.faculty,
            notificationId = notificationId
        )
    }

    fun cancelNotification(notificationId: Int) {
        if (notificationId != -1) {
            notificationManager.cancel(notificationId)
        }
    }

    companion object {
        const val CHANNEL_ID = "bellsync_silent_reminders"

        fun notificationIdFor(classId: Long, occurrenceDate: String): Int =
            ("${classId}_$occurrenceDate".hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)
    }
}
