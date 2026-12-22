package io.github.bellsync.app.ui.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.SubjectSummary
import io.github.bellsync.app.ui.components.AttendanceStatusChip
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens
import java.util.Locale

@Composable
fun SubjectDetailScreen(
    summary: SubjectSummary?,
    records: List<AttendanceRecordItem>,
    onEditRecord: (Long, AttendanceStatus) -> Unit,
    onUpdateTarget: (Long, Int?) -> Unit,
    onNavigateBack: () -> Unit
) {
    var editingRecord by remember { mutableStateOf<AttendanceRecordItem?>(null) }
    var showTargetDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = summary?.subjectName ?: "Subject details",
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        if (summary == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(BellSyncDimens.ScreenHorizontalPadding)
            ) {
                EmptyState(
                    title = "Subject not found",
                    description = "This subject may have been removed."
                )
            }
            return@Scaffold
        }

        val percentText = summary.percentage?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = BellSyncDimens.ScreenHorizontalPadding,
                vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Attendance",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = percentText,
                                    style = MaterialTheme.typography.headlineMedium
                                )
                            }
                            OutlinedButton(onClick = { showTargetDialog = true }) {
                                Text("Target: ${summary.targetPercent}%")
                            }
                        }

                        if (summary.percentage != null) {
                            LinearProgressIndicator(
                                progress = { (summary.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }

                        Text(
                            text = "${summary.presentCount} Present • ${summary.absentCount} Absent • ${summary.pendingCount} Pending • ${summary.cancelledCount} Cancelled",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = summary.projection.explanation,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Class history (tap to edit)",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (records.isEmpty()) {
                item {
                    EmptyState(
                        title = "No attendance records yet",
                        description = "Records appear here once reminders trigger or you log attendance."
                    )
                }
            } else {
                items(records, key = { it.id }) { record ->
                    AttendanceRecordRow(
                        record = record,
                        onClick = { editingRecord = record }
                    )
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

    if (showTargetDialog && summary != null) {
        var targetInput by remember { mutableStateOf(summary.targetPercent.toString()) }
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = { Text("Subject target percentage") },
            text = {
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("Target % (1–100)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = targetInput.toIntOrNull()?.coerceIn(1, 100)
                        onUpdateTarget(summary.subjectId, parsed)
                        showTargetDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AttendanceRecordRow(
    record: AttendanceRecordItem,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = record.subjectName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                val subtitle = buildString {
                    append(record.occurrenceDate)
                    if (record.timeRange.isNotBlank()) {
                        append(" • ")
                        append(record.timeRange)
                    }
                    if (record.manuallyEdited) {
                        append(" • Edited")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AttendanceStatusChip(status = record.status)
        }
    }
}

@Composable
fun EditAttendanceStatusDialog(
    record: AttendanceRecordItem,
    onDismiss: () -> Unit,
    onSelectStatus: (AttendanceStatus) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit attendance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${record.subjectName} on ${record.occurrenceDate}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AttendanceStatus.entries.forEach { status ->
                    OutlinedButton(
                        onClick = { onSelectStatus(status) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = status.name.lowercase().replaceFirstChar { it.uppercase() }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
