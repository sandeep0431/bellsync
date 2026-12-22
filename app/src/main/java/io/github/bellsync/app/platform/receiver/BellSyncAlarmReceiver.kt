package io.github.bellsync.app.platform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.bellsync.app.BellSyncApplication
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.popup.AttendancePromptActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class BellSyncAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val classId = intent.getLongExtra(EXTRA_CLASS_ID, -1L)
        val occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE).orEmpty()
        val followUpCount = intent.getIntExtra(EXTRA_FOLLOW_UP_COUNT, 0)
        if (classId == -1L || occurrenceDate.isBlank()) return

        val app = context.applicationContext as BellSyncApplication
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "bellsync:alarm_prompt"
        ).apply { acquire(10_000L) }

        val pendingResult = goAsync()
        val timeNow = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = app.container.preferences.preferencesFlow.first()

                if (classId == AttendancePromptActivity.TEST_CLASS_ID) {
                    val now = LocalTime.now()
                    val startMin = now.hour * 60 + now.minute
                    val sample = TimetableClassItem(
                        id = AttendancePromptActivity.TEST_CLASS_ID,
                        subjectId = AttendancePromptActivity.TEST_CLASS_ID,
                        subjectName = "Test Alarm (10s)",
                        dayOfWeek = LocalDate.now().dayOfWeek.value,
                        startMinutesOfDay = startMin,
                        endMinutesOfDay = (startMin + 60).coerceAtMost(23 * 60 + 59),
                        room = "Alarm test",
                        faculty = null,
                        reminderOffsetMinutes = 0,
                        enabled = true,
                        notes = null
                    )
                    app.container.notificationHelper.postAttendanceReminder(
                        classItem = sample,
                        occurrenceDate = occurrenceDate,
                        useFullScreenPrompt = prefs.fullScreenPromptEnabled
                    )
                    val launched = launchDirectPromptIfAllowed(app, sample, occurrenceDate, prefs.fullScreenPromptEnabled)
                    recordDiagnostic(context, "$timeNow — Test alarm fired (direct=$launched)")
                    return@launch
                }

                if (classId <= 0L) return@launch

                if (!prefs.remindersEnabled) {
                    recordDiagnostic(context, "$timeNow — Skipped (reminders off)")
                    return@launch
                }

                val classItem = app.container.repository.getTimetableClassById(classId)
                if (classItem == null || !classItem.enabled) {
                    app.container.alarmScheduler.cancelClassAlarm(classId)
                    recordDiagnostic(context, "$timeNow — Skipped (class deleted/disabled)")
                    return@launch
                }

                if (occurrenceDate in prefs.holidayDates) {
                    if (followUpCount == 0) {
                        app.container.alarmScheduler.scheduleClassAlarm(classItem)
                    }
                    recordDiagnostic(context, "$timeNow — Skipped ($occurrenceDate is holiday)")
                    return@launch
                }

                if (followUpCount > 0) {
                    val stillPending = app.container.repository.isAttendancePending(classId, occurrenceDate)
                    if (!stillPending) {
                        recordDiagnostic(context, "$timeNow — Follow-up skipped (already answered)")
                        return@launch
                    }
                } else {
                    app.container.repository.ensurePendingAttendanceRecord(classId, occurrenceDate)
                    app.container.alarmScheduler.scheduleClassAlarm(classItem)
                }

                app.container.notificationHelper.postAttendanceReminder(
                    classItem = classItem,
                    occurrenceDate = occurrenceDate,
                    useFullScreenPrompt = prefs.fullScreenPromptEnabled
                )

                val launched = launchDirectPromptIfAllowed(app, classItem, occurrenceDate, prefs.fullScreenPromptEnabled)
                recordDiagnostic(
                    context,
                    "$timeNow — ${classItem.subjectName} fired (followUp=$followUpCount, direct=$launched)"
                )

                if (followUpCount < MAX_FOLLOW_UPS) {
                    app.container.alarmScheduler.scheduleFollowUpReminder(
                        classId = classId,
                        occurrenceDate = occurrenceDate,
                        followUpCount = followUpCount + 1
                    )
                }
            } catch (t: Throwable) {
                recordDiagnostic(context, "$timeNow — Error: ${t.javaClass.simpleName}: ${t.message}")
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
                pendingResult.finish()
            }
        }
    }

    private suspend fun launchDirectPromptIfAllowed(
        app: BellSyncApplication,
        classItem: TimetableClassItem,
        occurrenceDate: String,
        fullScreenEnabled: Boolean
    ): Boolean {
        val canLaunchDirect = app.container.isMainActivityResumed ||
            app.container.notificationHelper.canDrawOverlays()
        if (!fullScreenEnabled || !canLaunchDirect) return false
        return withContext(Dispatchers.Main) {
            runCatching {
                val promptIntent = app.container.notificationHelper.buildPromptIntent(
                    classItem = classItem,
                    occurrenceDate = occurrenceDate
                )
                app.startActivity(promptIntent)
            }.isSuccess
        }
    }

    companion object {
        private const val EXTRA_CLASS_ID = "extra_class_id"
        private const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"
        private const val EXTRA_FOLLOW_UP_COUNT = "extra_follow_up_count"
        private const val MAX_FOLLOW_UPS = 3
        private const val PREFS_DIAG = "bellsync_diagnostics"
        private const val KEY_LAST_ALARM = "last_alarm_status"

        fun recordDiagnostic(context: Context, status: String) {
            context.getSharedPreferences(PREFS_DIAG, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_ALARM, status)
                .apply()
        }

        fun getLastDiagnostic(context: Context): String =
            context.getSharedPreferences(PREFS_DIAG, Context.MODE_PRIVATE)
                .getString(KEY_LAST_ALARM, "No alarm received yet")
                ?: "No alarm received yet"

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
