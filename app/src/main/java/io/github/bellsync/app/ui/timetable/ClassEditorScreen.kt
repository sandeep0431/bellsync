package io.github.bellsync.app.ui.timetable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.OverlapDetector
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.PrimaryButton
import io.github.bellsync.app.ui.theme.BellSyncDimens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClassEditorScreen(
    editingClass: TimetableClassItem?,
    initialDayOfWeek: Int,
    defaultReminderOffset: Int,
    existingClasses: List<TimetableClassItem>,
    onNavigateBack: () -> Unit,
    onSave: (
        editingClassId: Long?,
        subjectName: String,
        daysOfWeek: List<Int>,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        room: String?,
        faculty: String?,
        reminderOffsetMinutes: Int,
        enabled: Boolean,
        notes: String?
    ) -> Unit
) {
    var subjectName by remember { mutableStateOf(editingClass?.subjectName.orEmpty()) }
    var selectedDays by remember {
        mutableStateOf(
            setOf(editingClass?.dayOfWeek ?: initialDayOfWeek.coerceIn(1, 7))
        )
    }
    var startMinutes by remember { mutableIntStateOf(editingClass?.startMinutesOfDay ?: 9 * 60) }
    var endMinutes by remember { mutableIntStateOf(editingClass?.endMinutesOfDay ?: 10 * 60) }
    var room by remember { mutableStateOf(editingClass?.room.orEmpty()) }
    var faculty by remember { mutableStateOf(editingClass?.faculty.orEmpty()) }
    var reminderOffset by remember {
        mutableIntStateOf(editingClass?.reminderOffsetMinutes ?: defaultReminderOffset)
    }
    var enabled by remember { mutableStateOf(editingClass?.enabled ?: true) }
    var notes by remember { mutableStateOf(editingClass?.notes.orEmpty()) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var subjectError by remember { mutableStateOf<String?>(null) }
    var daysError by remember { mutableStateOf<String?>(null) }
    var timeError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(editingClass?.id) {
        if (editingClass != null) {
            subjectName = editingClass.subjectName
            selectedDays = setOf(editingClass.dayOfWeek)
            startMinutes = editingClass.startMinutesOfDay
            endMinutes = editingClass.endMinutesOfDay
            room = editingClass.room.orEmpty()
            faculty = editingClass.faculty.orEmpty()
            reminderOffset = editingClass.reminderOffsetMinutes
            enabled = editingClass.enabled
            notes = editingClass.notes.orEmpty()
        }
    }

    val overlaps = remember(existingClasses, selectedDays, startMinutes, endMinutes, editingClass?.id) {
        selectedDays.sorted().flatMap { day ->
            OverlapDetector.findOverlaps(
                existingClasses = existingClasses,
                dayOfWeek = day,
                startMinutes = startMinutes,
                endMinutes = endMinutes,
                excludeClassId = editingClass?.id
            )
        }
    }

    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = if (editingClass == null) "Add class" else "Edit class",
                onNavigateBack = onNavigateBack
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 12.dp)
                ) {
                    PrimaryButton(
                        text = if (editingClass == null) "Save class" else "Save changes",
                        onClick = {
                            subjectError = if (subjectName.isBlank()) "Subject name is required" else null
                            daysError = if (selectedDays.isEmpty()) "Select at least one weekday" else null
                            timeError = if (startMinutes >= endMinutes) {
                                "End time must be after start time"
                            } else {
                                null
                            }

                            if (subjectError == null && daysError == null && timeError == null) {
                                onSave(
                                    editingClass?.id,
                                    subjectName,
                                    selectedDays.sorted(),
                                    startMinutes,
                                    endMinutes,
                                    room,
                                    faculty,
                                    reminderOffset,
                                    enabled,
                                    notes
                                )
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = subjectName,
                onValueChange = {
                    subjectName = it
                    if (subjectError != null) subjectError = null
                },
                label = { Text("Subject name *") },
                placeholder = { Text("e.g., Data Structures") },
                isError = subjectError != null,
                supportingText = subjectError?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Weekday(s) *",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..7).forEach { day ->
                        val isSelected = day in selectedDays
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedDays = if (isSelected) {
                                    selectedDays - day
                                } else {
                                    selectedDays + day
                                }
                                daysError = null
                            },
                            label = { Text(TimeFormatters.dayShortName(day)) }
                        )
                    }
                }
                if (daysError != null) {
                    Text(
                        text = daysError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Class time *",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showStartPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = BellSyncDimens.ButtonHeight),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Start: ${TimeFormatters.formatMinutesOfDay(startMinutes)}")
                    }
                    OutlinedButton(
                        onClick = { showEndPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = BellSyncDimens.ButtonHeight),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("End: ${TimeFormatters.formatMinutesOfDay(endMinutes)}")
                    }
                }
                if (timeError != null) {
                    Text(
                        text = timeError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (overlaps.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Time overlap detected",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        overlaps.forEach { overlap ->
                            Text(
                                text = "• ${overlap.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "You can still save if this overlap is intentional.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedTextField(
                value = room,
                onValueChange = { room = it },
                label = { Text("Room / Lab (optional)") },
                placeholder = { Text("e.g., Room 204") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = faculty,
                onValueChange = { faculty = it },
                label = { Text("Faculty (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Silent reminder timing",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TimeFormatters.REMINDER_OFFSET_OPTIONS.forEach { offset ->
                        FilterChip(
                            selected = reminderOffset == offset,
                            onClick = { reminderOffset = offset },
                            label = {
                                Text(TimeFormatters.formatReminderOffset(offset))
                            }
                        )
                    }
                }
                val previewTrigger = remember(selectedDays, startMinutes, endMinutes, reminderOffset, enabled) {
                    if (!enabled || selectedDays.isEmpty() || startMinutes >= endMinutes) {
                        null
                    } else {
                        val now = java.time.ZonedDateTime.now()
                        selectedDays.map { day ->
                            val temp = TimetableClassItem(
                                id = -1L,
                                subjectId = -1L,
                                subjectName = subjectName.ifBlank { "Class" },
                                dayOfWeek = day,
                                startMinutesOfDay = startMinutes,
                                endMinutesOfDay = endMinutes,
                                room = null,
                                faculty = null,
                                reminderOffsetMinutes = reminderOffset,
                                enabled = true,
                                notes = null
                            )
                            io.github.bellsync.app.domain.scheduling.ScheduleCalculator.nextOccurrence(temp, now)
                        }.minByOrNull { it.triggerTime }
                    }
                }
                if (previewTrigger != null) {
                    val isToday = previewTrigger.occurrenceDate == java.time.LocalDate.now()
                    val dayLabel = if (isToday) "Today" else previewTrigger.occurrenceDate.format(
                        java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d")
                    )
                    val timeLabel = previewTrigger.triggerTime.format(
                        java.time.format.DateTimeFormatter.ofPattern("h:mm a")
                    )
                    Text(
                        text = "Next alarm: $dayLabel at $timeLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reminder enabled",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Schedule weekly silent prompt for this class",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showStartPicker) {
        TimePickerDialog(
            initialMinutes = startMinutes,
            title = "Select start time",
            onDismiss = { showStartPicker = false },
            onConfirm = { picked ->
                startMinutes = picked
                timeError = null
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        TimePickerDialog(
            initialMinutes = endMinutes,
            title = "Select end time",
            onDismiss = { showEndPicker = false },
            onConfirm = { picked ->
                endMinutes = picked
                timeError = null
                showEndPicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    initialMinutes: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
