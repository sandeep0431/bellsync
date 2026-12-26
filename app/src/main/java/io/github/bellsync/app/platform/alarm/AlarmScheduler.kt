package io.github.bellsync.app.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import io.github.bellsync.app.data.preferences.AppPreferences
import io.github.bellsync.app.data.repository.BellSyncRepository
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.scheduling.ScheduleCalculator
import io.github.bellsync.app.platform.receiver.BellSyncAlarmReceiver
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime

class AlarmScheduler(
    private val context: Context,
    private val repository: BellSyncRepository,
    private val preferences: AppPreferences
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    suspend fun scheduleClassAlarm(
        item: TimetableClassItem,
        remindersEnabledOverride: Boolean? = null,
        holidayDatesOverride: Set<String>? = null
    ) {
        val prefs = if (remindersEnabledOverride == null || holidayDatesOverride == null) {
            preferences.preferencesFlow.first()
        } else {
            null
        }
        val remindersEnabled = remindersEnabledOverride ?: prefs!!.remindersEnabled
        val holidayDates = holidayDatesOverride ?: prefs!!.holidayDates
        if (!remindersEnabled || !item.enabled) {
            cancelClassAlarm(item.id)
            return
        }

        val occurrence = ScheduleCalculator.nextOccurrence(item, ZonedDateTime.now(), holidayDates)
        val triggerMillis = occurrence.triggerTime.toInstant().toEpochMilli()
        val intent = BellSyncAlarmReceiver.createIntent(
            context = context,
            timetableClassId = item.id,
            occurrenceDate = occurrence.occurrenceDate.toString()
        )
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ScheduleCalculator.stableRequestCode(item.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleAlarmAt(triggerMillis, pendingIntent)
    }

    fun scheduleFollowUpReminder(
        classId: Long,
        occurrenceDate: String,
        followUpCount: Int,
        delayMinutes: Long = FOLLOW_UP_DELAY_MINUTES
    ) {
        val triggerMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        val intent = BellSyncAlarmReceiver.createIntent(
            context = context,
            timetableClassId = classId,
            occurrenceDate = occurrenceDate,
            followUpCount = followUpCount
        )
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ScheduleCalculator.followUpRequestCode(classId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleAlarmAt(triggerMillis, pendingIntent)
    }

    fun cancelFollowUpReminder(classId: Long) {
        val intent = BellSyncAlarmReceiver.createIntent(
            context = context,
            timetableClassId = classId,
            occurrenceDate = ""
        )
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ScheduleCalculator.followUpRequestCode(classId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleAlarmAt(triggerMillis: Long, pendingIntent: PendingIntent) {
        if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                0,
                android.content.Intent(context, io.github.bellsync.app.MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerMillis, showIntent)
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
        }
    }

    fun scheduleTestAlarmInSeconds(seconds: Int = 10) {
        val triggerMillis = System.currentTimeMillis() + seconds * 1000L
        val todayIso = java.time.LocalDate.now().toString()
        val intent = BellSyncAlarmReceiver.createIntent(
            context = context,
            timetableClassId = io.github.bellsync.app.popup.AttendancePromptActivity.TEST_CLASS_ID,
            occurrenceDate = todayIso,
            followUpCount = 0
        )
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmAt(triggerMillis, pendingIntent)
    }

    fun cancelClassAlarm(classId: Long) {
        cancelFollowUpReminder(classId)
        val intent = BellSyncAlarmReceiver.createIntent(
            context = context,
            timetableClassId = classId,
            occurrenceDate = ""
        )
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ScheduleCalculator.stableRequestCode(classId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        const val FOLLOW_UP_DELAY_MINUTES = 5L
        private const val TEST_ALARM_REQUEST_CODE = 999_999
    }

    suspend fun reconcileAllAlarms() {
        val prefs = preferences.preferencesFlow.first()
        val classes = repository.getEnabledTimetableClasses()
        if (!prefs.remindersEnabled) {
            classes.forEach { cancelClassAlarm(it.id) }
            return
        }
        classes.forEach {
            scheduleClassAlarm(
                item = it,
                remindersEnabledOverride = true,
                holidayDatesOverride = prefs.holidayDates
            )
        }
    }

    suspend fun cancelAllFollowUps() {
        repository.getEnabledTimetableClasses().forEach { cancelFollowUpReminder(it.id) }
    }
}
