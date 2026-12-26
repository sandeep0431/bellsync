package io.github.bellsync.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.data.preferences.ThemeMode
import io.github.bellsync.app.domain.attendance.AttendanceCounts
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.ui.components.AttendanceStatusChip
import io.github.bellsync.app.ui.components.AttendanceSummary
import io.github.bellsync.app.ui.components.ClassRow
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.components.PrimaryButton
import io.github.bellsync.app.ui.theme.BellSyncDimens
import io.github.bellsync.app.ui.theme.BellSyncTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    timetableClasses: List<TimetableClassItem>,
    todayAttendanceRecords: List<AttendanceRecordItem>,
    overallCounts: AttendanceCounts,
    targetPercent: Int,
    remindersEnabled: Boolean,
    isTodayHoliday: Boolean = false,
    showHolidayPrompt: Boolean = false,
    availableUpdate: io.github.bellsync.app.platform.update.AvailableUpdate? = null,
    onDownloadUpdate: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onMarkTodayHoliday: (Boolean) -> Unit = {},
    onConfirmRegularDay: () -> Unit = {},
    onMarkAttendance: (TimetableClassItem, AttendanceStatus) -> Unit = { _, _ -> },
    onScanTimetable: () -> Unit,
    onAddClass: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var today by remember { mutableStateOf(LocalDate.now()) }
    var nowTime by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalTime.now()
            val millisUntilNextMinute = (60_000L - (now.second * 1000L) - (now.nano / 1_000_000L))
                .coerceIn(1_000L, 60_000L)
            delay(millisUntilNextMinute)
            today = LocalDate.now()
            nowTime = LocalTime.now()
        }
    }
    val todayIso = remember(today) { today.toString() }
    val nowMinutes = nowTime.hour * 60 + nowTime.minute
    val todayDayOfWeek = today.dayOfWeek.value

    val greeting = remember(nowTime) {
        when (nowTime.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val todayClasses = remember(timetableClasses, todayDayOfWeek) {
        timetableClasses
            .filter { it.dayOfWeek == todayDayOfWeek }
            .sortedBy { it.startMinutesOfDay }
    }

    val todayStatusByClassId = remember(todayAttendanceRecords, todayIso) {
        todayAttendanceRecords
            .filter { it.occurrenceDate == todayIso && it.timetableClassId != null }
            .associate { it.timetableClassId!! to it.status }
    }

    val nextClass = remember(todayClasses, nowMinutes) {
        todayClasses.firstOrNull { it.enabled && it.endMinutesOfDay > nowMinutes }
    }

    val dateLabel = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = BellSyncDimens.ScreenHorizontalPadding,
            vertical = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(BellSyncDimens.SectionSpacing)
    ) {
        // A. Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (remindersEnabled) {
                                    Icons.Outlined.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsOff
                                },
                                contentDescription = null,
                                tint = if (remindersEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (remindersEnabled) "Silent on" else "Paused",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                }
            }
        }

        // B. Main heading
        item {
            Text(
                text = buildAnnotatedString {
                    append("Your classes,\n")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append("right on time.")
                    }
                },
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // B1. GitHub release update banner
        if (availableUpdate != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "New version available: v${availableUpdate.latestVersion}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (availableUpdate.releaseNotes.isNotBlank()) {
                            Text(
                                text = availableUpdate.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 3
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrimaryButton(
                                text = "Download",
                                onClick = { onDownloadUpdate(availableUpdate.downloadUrl) },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onDismissUpdate,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = BellSyncDimens.ButtonHeight),
                                shape = CircleShape
                            ) {
                                Text("Later")
                            }
                        }
                    }
                }
            }
        }

        // B2. Holiday check / status
        if (isTodayHoliday) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Holiday today",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "No class reminders or prompts will appear today.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        OutlinedButton(
                            onClick = { onMarkTodayHoliday(false) },
                            shape = CircleShape
                        ) {
                            Text("Undo")
                        }
                    }
                }
            }
        } else if (showHolidayPrompt && todayClasses.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Is today a holiday?",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Mark today as a holiday to skip all class flashes and reminders, or continue with regular classes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onMarkTodayHoliday(true) },
                                modifier = Modifier.weight(1f),
                                shape = CircleShape
                            ) {
                                Text("Yes, holiday")
                            }
                            OutlinedButton(
                                onClick = onConfirmRegularDay,
                                modifier = Modifier.weight(1f),
                                shape = CircleShape
                            ) {
                                Text("No, regular")
                            }
                        }
                    }
                }
            }
        }

        // C. Next class section
        if (timetableClasses.isEmpty()) {
            item {
                EmptyState(
                    title = "No timetable set up yet",
                    description = "Import an image of your weekly timetable or add your classes manually to start receiving silent attendance prompts.",
                    actionLabel = "Scan timetable",
                    onAction = onScanTimetable
                )
            }
        } else {
            item {
                val nextStatus = nextClass?.let { todayStatusByClassId[it.id] }
                NextClassCard(
                    nextClass = nextClass,
                    nowMinutes = nowMinutes,
                    remindersEnabled = remindersEnabled,
                    recordedStatus = nextStatus,
                    onMarkAttendance = { status ->
                        if (nextClass != null) onMarkAttendance(nextClass, status)
                    },
                    onViewTimetable = onOpenTimetable
                )
            }
        }

        // D. Today's schedule
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's schedule",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (todayClasses.isNotEmpty()) {
                    Text(
                        text = "${todayClasses.size} class${if (todayClasses.size == 1) "" else "es"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (todayClasses.isEmpty() && timetableClasses.isNotEmpty()) {
            item {
                EmptyState(
                    title = "No classes scheduled today",
                    description = "Enjoy your day off, or open the weekly timetable to manage classes.",
                    actionLabel = "Open timetable",
                    onAction = onOpenTimetable
                )
            }
        } else {
            items(todayClasses, key = { it.id }) { item ->
                val recordedStatus = todayStatusByClassId[item.id]
                ClassRow(
                    item = item,
                    onClick = onOpenTimetable,
                    trailingBadge = {
                        TodayClassBadge(
                            status = recordedStatus,
                            isInProgress = nowMinutes in item.startMinutesOfDay until item.endMinutesOfDay,
                            isUpcoming = item.startMinutesOfDay > nowMinutes
                        )
                    }
                )
            }
        }

        // E. Attendance overview
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Attendance overview",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    onClick = onOpenAttendance,
                    color = MaterialTheme.colorScheme.background
                ) {
                    AttendanceSummary(
                        presentCount = overallCounts.present,
                        absentCount = overallCounts.absent,
                        percentage = overallCounts.percentage,
                        targetPercent = targetPercent
                    )
                }
            }
        }

        // F. Quick actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    text = "Scan timetable",
                    onClick = onScanTimetable
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddClass,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add class", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onOpenAttendance,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View attendance", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            io.github.bellsync.app.ui.components.DeveloperFooter()
        }
    }
}

@Composable
private fun TodayClassBadge(
    status: AttendanceStatus?,
    isInProgress: Boolean,
    isUpcoming: Boolean
) {
    if (status != null) {
        AttendanceStatusChip(status = status)
    } else if (isInProgress) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = "In progress",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    } else if (isUpcoming) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Upcoming",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        AttendanceStatusChip(status = AttendanceStatus.PENDING)
    }
}

@Composable
private fun NextClassCard(
    nextClass: TimetableClassItem?,
    nowMinutes: Int,
    remindersEnabled: Boolean,
    recordedStatus: AttendanceStatus?,
    onMarkAttendance: (AttendanceStatus) -> Unit,
    onViewTimetable: () -> Unit
) {
    Surface(
        onClick = onViewTimetable,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NEXT CLASS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (nextClass != null) {
                    val minutesUntilStart = nextClass.startMinutesOfDay - nowMinutes
                    val countdown = when {
                        minutesUntilStart <= 0 -> "In progress"
                        minutesUntilStart < 60 -> "In ${minutesUntilStart}m"
                        else -> "In ${minutesUntilStart / 60}h ${minutesUntilStart % 60}m"
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (nextClass == null) {
                Text(
                    text = "All done for today",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "No remaining scheduled classes for today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = nextClass.subjectName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = TimeFormatters.formatTimeRange(
                        nextClass.startMinutesOfDay,
                        nextClass.endMinutesOfDay
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val meta = listOfNotNull(
                    nextClass.room?.takeIf { it.isNotBlank() },
                    nextClass.faculty?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = meta.ifBlank { "No room or faculty added" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (remindersEnabled && nextClass.enabled) {
                            val triggerMin = (nextClass.startMinutesOfDay - nextClass.reminderOffsetMinutes).coerceIn(0, 23 * 60 + 59)
                            "Reminder at ${TimeFormatters.formatMinutesOfDay(triggerMin)}"
                        } else {
                            "Reminder off"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val isInProgress = nowMinutes in nextClass.startMinutesOfDay until nextClass.endMinutesOfDay
                val needsAnswer = recordedStatus == null || recordedStatus == AttendanceStatus.PENDING
                if (isInProgress && needsAnswer) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrimaryButton(
                            text = "Present",
                            onClick = { onMarkAttendance(AttendanceStatus.PRESENT) },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onMarkAttendance(AttendanceStatus.ABSENT) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = BellSyncDimens.ButtonHeight),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        ) {
                            Text(
                                text = "Absent",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun HomeScreenPreview() {
    val todayDow = LocalDate.now().dayOfWeek.value
    val todayIso = LocalDate.now().toString()
    val sampleClasses = listOf(
        TimetableClassItem(1L, 1L, "Data Structures", todayDow, 9 * 60, 10 * 60, "Room 301", "Dr. Sharma", 10, true, null),
        TimetableClassItem(2L, 2L, "Operating Systems", todayDow, 11 * 60, 12 * 60, "Lab 2", "Prof. Verma", 10, true, null),
        TimetableClassItem(3L, 3L, "Computer Networks", todayDow, 14 * 60, 15 * 60, "Room 105", "Dr. Rao", 10, true, null)
    )
    val sampleRecords = listOf(
        AttendanceRecordItem(1L, 1L, 1L, "Data Structures", "09:00 - 10:00", todayIso, AttendanceStatus.PRESENT, null, false)
    )
    val sampleCounts = AttendanceCounts(
        present = 18,
        absent = 2,
        pending = 1,
        cancelled = 0,
        conducted = 20,
        percentage = 90.0
    )

    BellSyncTheme(themeMode = ThemeMode.LIGHT) {
        HomeScreen(
            timetableClasses = sampleClasses,
            todayAttendanceRecords = sampleRecords,
            overallCounts = sampleCounts,
            targetPercent = 75,
            remindersEnabled = true,
            onScanTimetable = {},
            onAddClass = {},
            onOpenTimetable = {},
            onOpenAttendance = {},
            onOpenSettings = {}
        )
    }
}
