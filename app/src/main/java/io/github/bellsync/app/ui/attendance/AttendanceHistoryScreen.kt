package io.github.bellsync.app.ui.attendance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens

@Composable
fun AttendanceHistoryScreen(
    records: List<AttendanceRecordItem>,
    onEditRecord: (Long, AttendanceStatus) -> Unit,
    onNavigateBack: () -> Unit
) {
    var selectedStatus by remember { mutableStateOf<AttendanceStatus?>(null) }
    var editingRecord by remember { mutableStateOf<AttendanceRecordItem?>(null) }

    val filtered = remember(records, selectedStatus) {
        if (selectedStatus == null) records else records.filter { it.status == selectedStatus }
    }

    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = "Attendance history",
                onNavigateBack = onNavigateBack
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
                        description = "Attendance records will appear here after your scheduled classes."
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
}
