package io.github.bellsync.app.ui.timetable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.OverlapDetector
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.ClassRow
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens
import java.time.LocalDate

@Composable
fun TimetableScreen(
    timetableClasses: List<TimetableClassItem>,
    onAddClass: (Int) -> Unit,
    onEditClass: (Long) -> Unit,
    onDuplicateClass: (TimetableClassItem) -> Unit,
    onToggleEnabled: (Long, Boolean) -> Unit,
    onDeleteClass: (Long) -> Unit,
    onDeleteAllData: (() -> Unit) -> Unit = {},
    onScanTimetable: () -> Unit
) {
    val todayDayOfWeek = remember { LocalDate.now().dayOfWeek.value }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayDayOfWeek) }
    var menuForClassId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteClass by remember { mutableStateOf<TimetableClassItem?>(null) }
    var deleteAllStep by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val dayClasses = remember(timetableClasses, selectedDay) {
        timetableClasses
            .filter { it.dayOfWeek == selectedDay }
            .sortedBy { it.startMinutesOfDay }
    }

    val dayOverlaps = remember(dayClasses) {
        dayClasses.flatMap { item ->
            OverlapDetector.findOverlaps(
                existingClasses = dayClasses,
                dayOfWeek = selectedDay,
                startMinutes = item.startMinutesOfDay,
                endMinutes = item.endMinutesOfDay,
                excludeClassId = item.id
            )
        }.distinctBy { it.existingClass.id }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            BellSyncTopBar(
                title = "Timetable",
                actions = {
                    if (timetableClasses.isNotEmpty()) {
                        IconButton(onClick = { deleteAllStep = 1 }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete local data",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = onScanTimetable) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = "Import timetable image"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAddClass(selectedDay) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 1.dp,
                    pressedElevation = 2.dp
                ),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Add class", style = MaterialTheme.typography.labelLarge) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(
                    horizontal = BellSyncDimens.ScreenHorizontalPadding,
                    vertical = 6.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items((1..7).toList()) { day ->
                    val isSelected = selectedDay == day
                    val isToday = day == todayDayOfWeek
                    WeekdayPill(
                        label = TimeFormatters.dayShortName(day),
                        selected = isSelected,
                        isToday = isToday,
                        onClick = { selectedDay = day }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (dayOverlaps.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Schedule overlap on ${TimeFormatters.dayFullName(selectedDay)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${dayOverlaps.size} class${if (dayOverlaps.size == 1) "" else "es"} overlap in time.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (dayClasses.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 16.dp)
                ) {
                    EmptyState(
                        title = "No classes on ${TimeFormatters.dayFullName(selectedDay)}",
                        description = "Add a class manually or import your weekly timetable from an image.",
                        actionLabel = "Add class",
                        onAction = { onAddClass(selectedDay) }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = BellSyncDimens.ScreenHorizontalPadding,
                        end = BellSyncDimens.ScreenHorizontalPadding,
                        top = 8.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(dayClasses, key = { it.id }) { item ->
                        ClassRow(
                            item = item,
                            onClick = { onEditClass(item.id) },
                            onOverflowClick = { menuForClassId = item.id },
                            overflowContent = {
                                DropdownMenu(
                                    expanded = menuForClassId == item.id,
                                    onDismissRequest = { menuForClassId = null }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Edit") },
                                        onClick = {
                                            menuForClassId = null
                                            onEditClass(item.id)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Duplicate") },
                                        onClick = {
                                            menuForClassId = null
                                            onDuplicateClass(item)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (item.enabled) "Disable reminder" else "Enable reminder") },
                                        onClick = {
                                            menuForClassId = null
                                            onToggleEnabled(item.id, !item.enabled)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Delete",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            menuForClassId = null
                                            pendingDeleteClass = item
                                        }
                                    )
                                }
                            }
                        )
                    }

                    if (timetableClasses.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { deleteAllStep = 1 },
                                modifier = Modifier.fillMaxWidth(),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Delete local data",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteClass?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteClass = null },
            title = { Text("Delete class?") },
            text = {
                Text(
                    "Remove ${target.subjectName} (${TimeFormatters.formatTimeRange(target.startMinutesOfDay, target.endMinutesOfDay)}) from ${TimeFormatters.dayFullName(target.dayOfWeek)}? Past attendance records will be kept."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteClass(target.id)
                        pendingDeleteClass = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteClass = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteAllStep == 1) {
        AlertDialog(
            onDismissRequest = { deleteAllStep = 0 },
            title = { Text("Delete all local data?") },
            text = {
                Text("This will remove all subjects, timetable classes, and attendance history from this device.")
            },
            confirmButton = {
                TextButton(onClick = { deleteAllStep = 2 }) {
                    Text("Continue", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteAllStep = 0 }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteAllStep == 2) {
        AlertDialog(
            onDismissRequest = { deleteAllStep = 0 },
            title = { Text("Are you sure you want to delete?") },
            text = {
                Text("This action cannot be undone. All local data and scheduled alarms will be permanently deleted.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteAllStep = 0
                        onDeleteAllData {
                            scope.launch {
                                snackbarHostState.showSnackbar("All local data deleted")
                            }
                        }
                    }
                ) {
                    Text("Yes, delete all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteAllStep = 0 }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WeekdayPill(
    label: String,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.onBackground
        isToday -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        null
    } else {
        BorderStroke(
            width = 1.dp,
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
            if (isToday) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}
