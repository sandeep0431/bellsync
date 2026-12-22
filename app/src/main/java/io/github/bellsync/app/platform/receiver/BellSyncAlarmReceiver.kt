package io.github.bellsync.app.platform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.bellsync.app.BellSyncApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BellSyncAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val classId = intent.getLongExtra(EXTRA_CLASS_ID, -1L)
        val occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE).orEmpty()
        val followUpCount = intent.getIntExtra(EXTRA_FOLLOW_UP_COUNT, 0)
        if (classId <= 0L || occurrenceDate.isBlank()) return

        val app = context.applicationContext as BellSyncApplication
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = app.container.preferences.preferencesFlow.first()
                if (!prefs.remindersEnabled) return@launch

                val classItem = app.container.repository.getTimetableClassById(classId)
                if (classItem == null || !classItem.enabled) {
                    app.container.alarmScheduler.cancelClassAlarm(classId)
                    return@launch
                }

                if (occurrenceDate in prefs.holidayDates) {
                    if (followUpCount == 0) {
                        app.container.alarmScheduler.scheduleClassAlarm(classItem)
                    }
                    return@launch
                }

                if (followUpCount > 0) {
                    // Stop re-prompting once the user has recorded Present or Absent.
                    val stillPending = app.container.repository.isAttendancePending(classId, occurrenceDate)
                    if (!stillPending) return@launch
                } else {
                    app.container.repository.ensurePendingAttendanceRecord(classId, occurrenceDate)
                    app.container.alarmScheduler.scheduleClassAlarm(classItem)
                }

                app.container.notificationHelper.postAttendanceReminder(
                    classItem = classItem,
                    occurrenceDate = occurrenceDate,
                    useFullScreenPrompt = prefs.fullScreenPromptEnabled
                )

                // Launch the attendance screen directly in full screen when permitted
                // (foreground OR Display over other apps granted for unlocked background launch).
                val canLaunchDirect = app.container.isMainActivityResumed ||
                    app.container.notificationHelper.canDrawOverlays()
                if (prefs.fullScreenPromptEnabled && canLaunchDirect) {
                    val promptIntent = app.container.notificationHelper.buildPromptIntent(
                        classItem = classItem,
                        occurrenceDate = occurrenceDate
                    )
                    runCatching { app.startActivity(promptIntent) }
                }

                if (followUpCount < MAX_FOLLOW_UPS) {
                    app.container.alarmScheduler.scheduleFollowUpReminder(
                        classId = classId,
                        occurrenceDate = occurrenceDate,
                        followUpCount = followUpCount + 1
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_CLASS_ID = "extra_class_id"
        private const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"
        private const val EXTRA_FOLLOW_UP_COUNT = "extra_follow_up_count"
        private const val MAX_FOLLOW_UPS = 3

        fun createIntent(
            context: Context,
            timetableClassId: Long,
            occurrenceDate: String,
            followUpCount: Int = 0
        ): Intent = Intent(context, BellSyncAlarmReceiver::class.java).apply {
            putExtra(EXTRA_CLASS_ID, timetableClassId)
            putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate)
            putExtra(EXTRA_FOLLOW_UP_COUNT, followUpCount)
        }
    }
}
