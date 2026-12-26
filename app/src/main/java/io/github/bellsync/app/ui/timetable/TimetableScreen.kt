package io.github.bellsync.app.ui.timetable

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.data.backup.XlsxWorkbookReader
import io.github.bellsync.app.data.backup.XlsxWorkbookWriter
import io.github.bellsync.app.data.repository.TimetableImportResult
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.timetable.OverlapDetector
import io.github.bellsync.app.domain.timetable.SpreadsheetImportParser
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.platform.preset.TimetablePreset
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.ClassRow
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens
import kotlinx.coroutines.launch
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
    onScanTimetable: () -> Unit,
    onImportImageUri: (Uri) -> Unit = {},
    onImportFileBytes: (ByteArray, (Result<TimetableImportResult>) -> Unit) -> Unit = { _, _ -> },
    onFetchPresets: ((Result<List<TimetablePreset>>) -> Unit) -> Unit = {},
    onImportPreset: (TimetablePreset, (Result<TimetableImportResult>) -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val todayDayOfWeek = remember { LocalDate.now().dayOfWeek.value }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayDayOfWeek) }
    var menuForClassId by remember { mutableStateOf<Long?>(null) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var isLoadingPresets by remember { mutableStateOf(false) }
    var presetError by remember { mutableStateOf<String?>(null) }
    var loadedPresets by remember { mutableStateOf<List<TimetablePreset>>(emptyList()) }
    var importErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingDeleteClass by remember { mutableStateOf<TimetableClassItem?>(null) }
    var deleteAllStep by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = runCatching {
                    XlsxWorkbookWriter.write(SpreadsheetImportParser.buildSampleTemplateSheets())
                }.getOrNull()
                if (bytes != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
                    snackbarHostState.showSnackbar("Sample Excel template saved")
                } else {
                    snackbarHostState.showSnackbar("Could not create sample template")
                }
            }
        }
    }

    val smartImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("image/")) {
                snackbarHostState.showSnackbar("Image detected — analyzing timetable…")
                onImportImageUri(uri)
                return@launch
            }
            val readResult = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    XlsxWorkbookReader.readBoundedBytes(stream, XlsxWorkbookReader.MAX_RAW_BYTES)
                }
            }
            readResult.fold(
                onSuccess = { bytes ->
                    if (bytes == null || bytes.isEmpty()) {
                        snackbarHostState.showSnackbar("Selected file is empty")
                        return@fold
                    }
                    if (isImageMagicBytes(bytes)) {
                        snackbarHostState.showSnackbar("Image detected — analyzing timetable…")
                        onImportImageUri(uri)
                        return@fold
                    }
                    onImportFileBytes(bytes) { result ->
                        scope.launch {
                            result.fold(
                                onSuccess = { summary ->
                                    snackbarHostState.showSnackbar(formatImportSummary(summary))
                                },
                                onFailure = { err ->
                                    importErrorMessage = err.localizedMessage
                                        ?: "Unsupported or invalid file format."
                                }
                            )
                        }
                    }
                },
                onFailure = { err ->
                    snackbarHostState.showSnackbar(
                        err.localizedMessage ?: "File is too large or unreadable"
                    )
                }
            )
        }
    }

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
                    Box {
                        IconButton(onClick = { showImportMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = "Import timetable or data"
                            )
                        }
                        DropdownMenu(
                            expanded = showImportMenu,
                            onDismissRequest = { showImportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Load shared preset") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showImportMenu = false
                                    showPresetDialog = true
                                    isLoadingPresets = true
                                    presetError = null
                                    onFetchPresets { result ->
                                        isLoadingPresets = false
                                        result.fold(
                                            onSuccess = { loadedPresets = it },
                                            onFailure = {
                                                presetError = it.localizedMessage ?: "Could not load presets"
                                            }
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Scan photo (OCR)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DocumentScanner,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showImportMenu = false
                                    onScanTimetable()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import backup / Excel / CSV") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showImportMenu = false
                                    smartImportLauncher.launch(arrayOf("*/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save sample Excel template") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showImportMenu = false
                                    saveTemplateLauncher.launch("classping-template.xlsx")
                                }
                            )
                        }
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
                        description = "Add a class or tap the Import icon above to upload an image, Excel (.xlsx), JSON, or CSV file.",
                        actionLabel = "Import file",
                        onAction = { showImportMenu = true }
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

    importErrorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { importErrorMessage = null },
            title = { Text("Couldn't read that file") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Expected columns:\n• Timetable: Subject, Day, Start, End\n• Attendance: Subject, Date, Status\n• Summary: Subject, Attended, Total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        importErrorMessage = null
                        saveTemplateLauncher.launch("classping-template.xlsx")
                    }
                ) {
                    Text("Save sample Excel")
                }
            },
            dismissButton = {
                TextButton(onClick = { importErrorMessage = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (showPresetDialog) {
        AlertDialog(
            onDismissRequest = { showPresetDialog = false },
            title = { Text("Shared GitHub presets") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        isLoadingPresets -> {
                            Text(
                                text = "Fetching preset list…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        presetError != null -> {
                            Text(
                                text = presetError!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        loadedPresets.isEmpty() -> {
                            Text(
                                text = "No presets available yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            loadedPresets.forEach { preset ->
                                Surface(
                                    onClick = {
                                        showPresetDialog = false
                                        onImportPreset(preset) { result ->
                                            scope.launch {
                                                result.fold(
                                                    onSuccess = { summary ->
                                                        snackbarHostState.showSnackbar(
                                                            "${preset.name}: ${formatImportSummary(summary)}"
                                                        )
                                                    },
                                                    onFailure = { err ->
                                                        snackbarHostState.showSnackbar(
                                                            err.localizedMessage ?: "Failed to load preset"
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (preset.description.isNotBlank()) {
                                            Text(
                                                text = preset.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetDialog = false }) {
                    Text("Close")
                }
            }
        )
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

private fun formatImportSummary(summary: TimetableImportResult): String {
    val parts = buildList {
        if (summary.added > 0) add("${summary.added} classes")
        if (summary.attendanceAdded > 0) add("${summary.attendanceAdded} attendance")
    }
    val addedText = if (parts.isNotEmpty()) parts.joinToString(" & ") else "0 new items"
    val totalDup = summary.skippedDuplicates + summary.attendanceDuplicates
    val dupText = if (totalDup > 0) " ($totalDup duplicate skipped)" else ""
    return "${summary.detectedFormat}: added $addedText$dupText"
}

private fun isImageMagicBytes(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    // JPEG: FF D8 FF
    val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    // PNG: 89 50 4E 47
    val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
    // WEBP: RIFF....WEBP
    val isWebp = bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
    return isJpeg || isPng || isWebp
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
