package io.github.bellsync.app.platform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.bellsync.app.BellSyncApplication
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AttendanceActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val classId = intent.getLongExtra(EXTRA_CLASS_ID, -1L)
        val occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE).orEmpty()
        val statusName = intent.getStringExtra(EXTRA_STATUS).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        val status = runCatching { AttendanceStatus.valueOf(statusName) }.getOrNull() ?: return
        if (classId <= 0L || occurrenceDate.isBlank()) return

        val app = context.applicationContext as BellSyncApplication
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.repository.recordPromptAttendance(
                    timetableClassId = classId,
                    occurrenceDate = occurrenceDate,
                    status = status
                )
                app.container.alarmScheduler.cancelFollowUpReminder(classId)
                app.container.notificationHelper.cancelNotification(notificationId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_CLASS_ID = "extra_class_id"
        private const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"
        private const val EXTRA_STATUS = "extra_status"
        private const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun createIntent(
            context: Context,
            timetableClassId: Long,
            occurrenceDate: String,
            status: AttendanceStatus,
            notificationId: Int
        ): Intent = Intent(context, AttendanceActionReceiver::class.java).apply {
            putExtra(EXTRA_CLASS_ID, timetableClassId)
            putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate)
            putExtra(EXTRA_STATUS, status.name)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }
}
