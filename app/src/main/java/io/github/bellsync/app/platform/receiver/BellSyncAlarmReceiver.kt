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

                app.container.repository.ensurePendingAttendanceRecord(classId, occurrenceDate)
                app.container.notificationHelper.postAttendanceReminder(
                    classItem = classItem,
                    occurrenceDate = occurrenceDate,
                    useFullScreenPrompt = prefs.fullScreenPromptEnabled
                )
                app.container.alarmScheduler.scheduleClassAlarm(classItem)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_CLASS_ID = "extra_class_id"
        private const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"

        fun createIntent(
            context: Context,
            timetableClassId: Long,
            occurrenceDate: String
        ): Intent = Intent(context, BellSyncAlarmReceiver::class.java).apply {
            putExtra(EXTRA_CLASS_ID, timetableClassId)
            putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate)
        }
    }
}
