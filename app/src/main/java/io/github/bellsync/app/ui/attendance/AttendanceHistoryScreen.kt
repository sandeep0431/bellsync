package io.github.bellsync.app.ui.attendance

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens
import java.time.LocalDate

@Composable
fun AttendanceHistoryScreen(
    records: List<AttendanceRecordItem>,
    availableSubjects: List<String> = emptyList(),
    onEditRecord: (Long, AttendanceStatus) -> Unit,
    onAddManualRecord: (String, String, AttendanceStatus) -> Unit = { _, _, _ -> },
    onNavigateBack: () -> Unit
) {
    var selectedStatus by remember { mutableStateOf<AttendanceStatus?>(null) }
    var editingRecord by remember { mutableStateOf<AttendanceRecordItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(records, selectedStatus) {
        if (selectedStatus == null) records else records.filter { it.status == selectedStatus }
    }

    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = "Attendance history",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add past attendance"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = BellSyncDimens.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedStatus == null,
                        onClick = { selectedStatus = null },
                        label = { Text("All") }
                    )
                }
                items(AttendanceStatus.entries) { status ->
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = status },
                        label = {
                            Text(status.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 16.dp)
                ) {
                    EmptyState(
                        title = "No matching records",
                        description = "Attendance records appear here after scheduled classes, or add a past class manually.",
                        actionLabel = "Add past attendance",
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = BellSyncDimens.ScreenHorizontalPadding,
                        vertical = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { record ->
                        AttendanceRecordRow(
                            record = record,
                            onClick = { editingRecord = record }
                        )
                    }
                }
            }
        }
    }

    editingRecord?.let { record ->
        EditAttendanceStatusDialog(
            record = record,
            onDismiss = { editingRecord = null },
            onSelectStatus = { newStatus ->
                onEditRecord(record.id, newStatus)
                editingRecord = null
            }
        )
    }

    if (showAddDialog) {
        AddPastAttendanceDialog(
            availableSubjects = availableSubjects,
            onDismiss = { showAddDialog = false },
            onSave = { subjectName, dateIso, status ->
                onAddManualRecord(subjectName, dateIso, status)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPastAttendanceDialog(
    availableSubjects: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, AttendanceStatus) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var subjectText by remember { mutableStateOf(availableSubjects.firstOrNull().orEmpty()) }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedStatus by remember { mutableStateOf(AttendanceStatus.PRESENT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add past attendance") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (availableSubjects.isNotEmpty()) {
                    Text(
                        text = "Subject",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSubjects.take(12).forEach { subject ->
                            FilterChip(
                                selected = subjectText.equals(subject, ignoreCase = true),
                                onClick = { subjectText = subject },
                                shape = CircleShape,
                                label = { Text(subject) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subjectText,
                    onValueChange = { subjectText = it },
                    label = { Text("Subject name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Date",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedDate == today,
                        onClick = { selectedDate = today },
                        shape = CircleShape,
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = selectedDate == today.minusDays(1),
                        onClick = { selectedDate = today.minusDays(1) },
                        shape = CircleShape,
                        label = { Text("Yesterday") }
                    )
                }
                OutlinedButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, year, month, dayOfMonth ->
                                selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
                            },
                            selectedDate.year,
                            selectedDate.monthValue - 1,
                            selectedDate.dayOfMonth
                        ).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(selectedDate.toString())
                }

                Text(
                    text = "Status",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AttendanceStatus.PRESENT,
                        AttendanceStatus.ABSENT,
                        AttendanceStatus.CANCELLED
                    ).forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            shape = CircleShape,
                            label = {
                                Text(status.name.lowercase().replaceFirstChar { it.uppercase() })
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (subjectText.isNotBlank()) {
                        onSave(subjectText.trim(), selectedDate.toString(), selectedStatus)
                    }
                },
                enabled = subjectText.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
