package io.github.bellsync.app.popup

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.BellSyncApplication
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.data.preferences.UserPreferences
import io.github.bellsync.app.ui.theme.BellSyncDimens
import io.github.bellsync.app.ui.theme.BellSyncTheme
import io.github.bellsync.app.ui.theme.StatusError
import io.github.bellsync.app.ui.theme.StatusErrorDark
import io.github.bellsync.app.ui.theme.StatusSuccess
import io.github.bellsync.app.ui.theme.StatusSuccessDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AttendancePromptActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        val app = application as BellSyncApplication
        val timetableClassId = intent.getLongExtra(EXTRA_CLASS_ID, -1L)
        val occurrenceDate = intent.getStringExtra(EXTRA_OCCURRENCE_DATE).orEmpty()
        val subjectName = intent.getStringExtra(EXTRA_SUBJECT_NAME).orEmpty().ifBlank { "Class" }
        val timeRange = intent.getStringExtra(EXTRA_TIME_RANGE).orEmpty()
        val room = intent.getStringExtra(EXTRA_ROOM)
        val faculty = intent.getStringExtra(EXTRA_FACULTY)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        setContent {
            val prefs by app.container.preferences.preferencesFlow.collectAsState(
                initial = UserPreferences()
            )
            val scope = rememberCoroutineScope()
            var isSaving by remember { mutableStateOf(false) }
            var savedMessage by remember { mutableStateOf<String?>(null) }

            BellSyncTheme(themeMode = prefs.themeMode) {
                AttendancePromptScreen(
                    subjectName = subjectName,
                    timeRange = timeRange,
                    room = room,
                    faculty = faculty,
                    isSaving = isSaving,
                    savedMessage = savedMessage,
                    onRespond = { status ->
                        if (isSaving || occurrenceDate.isBlank()) {
                            return@AttendancePromptScreen
                        }
                        if (timetableClassId == TEST_CLASS_ID) {
                            isSaving = true
                            scope.launch {
                                app.container.notificationHelper.cancelNotification(notificationId)
                                savedMessage = if (status == AttendanceStatus.PRESENT) {
                                    "Test ok — Present"
                                } else {
                                    "Test ok — Absent"
                                }
                                delay(450)
                                finish()
                            }
                            return@AttendancePromptScreen
                        }
                        if (timetableClassId <= 0L) return@AttendancePromptScreen
                        isSaving = true
                        scope.launch {
                            app.container.repository.recordPromptAttendance(
                                timetableClassId = timetableClassId,
                                occurrenceDate = occurrenceDate,
                                status = status
                            )
                            app.container.alarmScheduler.cancelFollowUpReminder(timetableClassId)
                            app.container.notificationHelper.cancelNotification(notificationId)
                            savedMessage = if (status == AttendanceStatus.PRESENT) {
                                "Recorded as Present"
                            } else {
                                "Recorded as Absent"
                            }
                            delay(450)
                            finish()
                        }
                    },
                    onDismiss = {
                        app.container.alarmScheduler.cancelFollowUpReminder(timetableClassId)
                        app.container.notificationHelper.cancelNotification(notificationId)
                        finish()
                    },
                    onMarkHolidayToday = {
                        if (isSaving) return@AttendancePromptScreen
                        if (timetableClassId == TEST_CLASS_ID) {
                            isSaving = true
                            scope.launch {
                                app.container.notificationHelper.cancelNotification(notificationId)
                                savedMessage = "Test ok — Holiday"
                                delay(450)
                                finish()
                            }
                            return@AttendancePromptScreen
                        }
                        isSaving = true
                        scope.launch {
                            app.container.preferences.setHolidayForDate(occurrenceDate, true)
                            app.container.repository.recordPromptAttendance(
                                timetableClassId = timetableClassId,
                                occurrenceDate = occurrenceDate,
                                status = AttendanceStatus.CANCELLED
                            )
                            app.container.alarmScheduler.cancelAllFollowUps()
                            app.container.alarmScheduler.reconcileAllAlarms()
                            app.container.notificationHelper.cancelNotification(notificationId)
                            savedMessage = "Marked today as holiday"
                            delay(450)
                            finish()
                        }
                    }
                )
            }
        }
    }

    companion object {
        const val TEST_CLASS_ID = -99L
        private const val EXTRA_CLASS_ID = "extra_class_id"
        private const val EXTRA_OCCURRENCE_DATE = "extra_occurrence_date"
        private const val EXTRA_SUBJECT_NAME = "extra_subject_name"
        private const val EXTRA_TIME_RANGE = "extra_time_range"
        private const val EXTRA_ROOM = "extra_room"
        private const val EXTRA_FACULTY = "extra_faculty"
        private const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun createIntent(
            context: Context,
            timetableClassId: Long,
            occurrenceDate: String,
            subjectName: String,
            timeRange: String,
            room: String?,
            faculty: String?,
            notificationId: Int
        ): Intent = Intent(context, AttendancePromptActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CLASS_ID, timetableClassId)
            putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate)
            putExtra(EXTRA_SUBJECT_NAME, subjectName)
            putExtra(EXTRA_TIME_RANGE, timeRange)
            putExtra(EXTRA_ROOM, room)
            putExtra(EXTRA_FACULTY, faculty)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }
}

@Composable
private fun AttendancePromptScreen(
    subjectName: String,
    timeRange: String,
    room: String?,
    faculty: String?,
    isSaving: Boolean,
    savedMessage: String?,
    onRespond: (AttendanceStatus) -> Unit,
    onDismiss: () -> Unit,
    onMarkHolidayToday: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val presentColor = if (isDark) StatusSuccessDark else StatusSuccess
    val absentColor = if (isDark) StatusErrorDark else StatusError
    val metadata = listOfNotNull(
        room?.takeIf { it.isNotBlank() },
        faculty?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "ClassPing",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "Silent reminder",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = subjectName,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (timeRange.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = timeRange,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (metadata.isNotBlank()) {
                        Text(
                            text = metadata,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline
                    )

                    Text(
                        text = savedMessage ?: "Are you attending this class?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (savedMessage != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Button(
                        onClick = { onRespond(AttendanceStatus.PRESENT) },
                        enabled = !isSaving && savedMessage == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = presentColor,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "PRESENT",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onRespond(AttendanceStatus.ABSENT) },
                        enabled = !isSaving && savedMessage == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, absentColor)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Cancel,
                                contentDescription = null,
                                tint = absentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ABSENT",
                                style = MaterialTheme.typography.labelLarge,
                                color = absentColor
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.defaultMinSize(minHeight = BellSyncDimens.ButtonHeight)
                ) {
                    Text(
                        text = "Dismiss (leave pending)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onMarkHolidayToday,
                    enabled = !isSaving,
                    modifier = Modifier.defaultMinSize(minHeight = BellSyncDimens.ButtonHeight)
                ) {
                    Text(
                        text = "Today is a holiday (skip all today)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
