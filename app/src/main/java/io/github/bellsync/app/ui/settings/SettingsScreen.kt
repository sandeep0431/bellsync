package io.github.bellsync.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.bellsync.app.data.preferences.ThemeMode
import io.github.bellsync.app.data.preferences.UserPreferences
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.platform.alarm.AlarmScheduler
import io.github.bellsync.app.platform.notification.NotificationHelper
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.PermissionState
import io.github.bellsync.app.ui.components.PermissionStatusRow
import io.github.bellsync.app.ui.theme.BellSyncDimens
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    alarmScheduler: AlarmScheduler,
    notificationHelper: NotificationHelper,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onSetSilentMode: (Boolean) -> Unit,
    onSetDefaultOffset: (Int) -> Unit,
    onSetFullScreenPrompt: (Boolean) -> Unit,
    onSetTargetPercent: (Int) -> Unit,
    onSetHolidayForDate: (String, Boolean) -> Unit,
    onExportJson: suspend () -> String,
    onExportTimetableJson: suspend () -> String,
    onExportCsv: suspend () -> String,
    onExportExcel: suspend () -> ByteArray,
    onImportJson: (String, (Result<Int>) -> Unit) -> Unit,
    onImportTimetableFileBytes: (ByteArray, (Result<io.github.bellsync.app.data.repository.TimetableImportResult>) -> Unit) -> Unit,
    onFetchPresets: ((Result<List<io.github.bellsync.app.platform.preset.TimetablePreset>>) -> Unit) -> Unit,
    onImportPreset: (io.github.bellsync.app.platform.preset.TimetablePreset, (Result<io.github.bellsync.app.data.repository.TimetableImportResult>) -> Unit) -> Unit,
    onCheckForUpdate: ((Result<io.github.bellsync.app.platform.update.AvailableUpdate?>) -> Unit) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onDeleteAllData: (() -> Unit) -> Unit,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var refreshTick by remember { mutableIntStateOf(0) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var isLoadingPresets by remember { mutableStateOf(false) }
    var presetError by remember { mutableStateOf<String?>(null) }
    var loadedPresets by remember { mutableStateOf<List<io.github.bellsync.app.platform.preset.TimetablePreset>>(emptyList()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Backup exported")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        io.github.bellsync.app.platform.preset.TimetablePresetFetcher.readBoundedUtf8(
                            stream,
                            2 * 1024 * 1024
                        )
                    }
                }
                readResult.fold(
                    onSuccess = { raw ->
                        if (raw != null) {
                            onImportJson(raw) { result ->
                                scope.launch {
                                    result.fold(
                                        onSuccess = { count ->
                                            snackbarHostState.showSnackbar("Imported $count classes")
                                        },
                                        onFailure = {
                                            snackbarHostState.showSnackbar("Invalid backup file")
                                        }
                                    )
                                }
                            }
                        }
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "File is too large or unreadable")
                    }
                )
            }
        }
    }

    val exportTimetableJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportTimetableJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Timetable JSON exported (no attendance)")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportCsv()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Timetable CSV exported for Excel/Sheets")
            }
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportExcel()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload)
                }
                snackbarHostState.showSnackbar("Excel workbook exported (Timetable + Attendance)")
            }
        }
    }

    val importTimetableFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        io.github.bellsync.app.data.backup.XlsxWorkbookReader.readBoundedBytes(
                            stream,
                            io.github.bellsync.app.data.backup.XlsxWorkbookReader.MAX_RAW_BYTES
                        )
                    }
                }
                readResult.fold(
                    onSuccess = { bytes ->
                        if (bytes != null) {
                            onImportTimetableFileBytes(bytes) { result ->
                                scope.launch {
                                    result.fold(
                                        onSuccess = { summary ->
                                            val parts = buildList {
                                                if (summary.added > 0) add("${summary.added} classes")
                                                if (summary.attendanceAdded > 0) add("${summary.attendanceAdded} attendance")
                                            }
                                            val addedText = if (parts.isNotEmpty()) parts.joinToString(" & ") else "0 new items"
                                            val totalDup = summary.skippedDuplicates + summary.attendanceDuplicates
                                            val dupText = if (totalDup > 0) " ($totalDup duplicate skipped)" else ""
                                            snackbarHostState.showSnackbar("Added $addedText$dupText")
                                        },
                                        onFailure = { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Invalid JSON/Excel/CSV file")
                                        }
                                    )
                                }
                            }
                        }
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "File is too large or unreadable")
                    }
                )
            }
        }
    }

    val hasNotif = remember(refreshTick) { notificationHelper.hasNotificationPermission() }
    val hasExactAlarm = remember(refreshTick) { alarmScheduler.canScheduleExactAlarms() }
    val hasFullScreen = remember(refreshTick) { notificationHelper.canUseFullScreenIntent() }
    val hasOverlay = remember(refreshTick) { notificationHelper.canDrawOverlays() }

    Scaffold(
        topBar = { BellSyncTopBar(title = "Settings") },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = BellSyncDimens.ScreenHorizontalPadding,
                vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SettingsSection(
                    title = "Reminders & popup",
                    icon = Icons.Outlined.NotificationsNone
                ) {
                    SettingSwitchRow(
                        title = "Class reminders",
                        subtitle = "Schedule prompts for enabled timetable classes",
                        checked = preferences.remindersEnabled,
                        onCheckedChange = onSetRemindersEnabled
                    )
                    SettingSwitchRow(
                        title = "Silent mode",
                        subtitle = "No sound or vibration on reminder notifications",
                        checked = preferences.silentMode,
                        onCheckedChange = onSetSilentMode
                    )
                    SettingSwitchRow(
                        title = "Full-screen prompt when permitted",
                        subtitle = "Falls back to notification tap when restricted by Android",
                        checked = preferences.fullScreenPromptEnabled,
                        onCheckedChange = onSetFullScreenPrompt
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default reminder timing",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TimeFormatters.REMINDER_OFFSET_OPTIONS.forEach { offset ->
                                FilterChip(
                                    selected = preferences.defaultReminderOffsetMinutes == offset,
                                    onClick = { onSetDefaultOffset(offset) },
                                    shape = CircleShape,
                                    label = {
                                        Text(TimeFormatters.formatReminderOffset(offset))
                                    }
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val now = java.time.LocalTime.now()
                            val startMin = now.hour * 60 + now.minute
                            val sample = io.github.bellsync.app.domain.model.TimetableClassItem(
                                id = -99L,
                                subjectId = -99L,
                                subjectName = "Test Reminder",
                                dayOfWeek = java.time.LocalDate.now().dayOfWeek.value,
                                startMinutesOfDay = startMin,
                                endMinutesOfDay = (startMin + 60).coerceAtMost(23 * 60 + 59),
                                room = "Demo Room",
                                faculty = null,
                                reminderOffsetMinutes = 0,
                                enabled = true,
                                notes = null
                            )
                            val todayIso = java.time.LocalDate.now().toString()
                            notificationHelper.postAttendanceReminder(
                                classItem = sample,
                                occurrenceDate = todayIso,
                                useFullScreenPrompt = preferences.fullScreenPromptEnabled
                            )
                            context.startActivity(
                                notificationHelper.buildPromptIntent(sample, todayIso)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Test silent popup now")
                    }
                    OutlinedButton(
                        onClick = {
                            alarmScheduler.scheduleTestAlarmInSeconds(10)
                            scope.launch {
                                snackbarHostState.showSnackbar("Real alarm set for 10 seconds — lock phone or switch apps!")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Test real alarm in 10 seconds")
                    }
                    val lastDiag = remember(refreshTick) {
                        io.github.bellsync.app.platform.receiver.BellSyncAlarmReceiver.getLastDiagnostic(context)
                    }
                    Text(
                        text = "Last alarm: $lastDiag",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SettingsSection(
                    title = "Permissions & system access",
                    icon = Icons.Outlined.Security
                ) {
                    PermissionStatusRow(
                        title = "Notifications",
                        description = "Required to display silent class reminder notifications.",
                        state = if (hasNotif) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Grant notification access",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                    PermissionStatusRow(
                        title = "Exact alarms",
                        description = "Allows reminders to fire at the exact class time. When unavailable, Android may delay delivery.",
                        state = if (hasExactAlarm) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Open alarm settings",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    )
                    PermissionStatusRow(
                        title = "Display over other apps",
                        description = "Opens the attendance screen full-screen directly even when unlocked in another app.",
                        state = if (hasOverlay) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Allow direct full-screen",
                        onAction = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    )
                    PermissionStatusRow(
                        title = "Full-screen prompt (lock screen)",
                        description = "Optional OS-gated capability for launching over the lock screen.",
                        state = if (hasFullScreen) PermissionState.GRANTED else PermissionState.RESTRICTED,
                        actionLabel = "Open full-screen settings",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Open App info (restricted settings / battery)")
                    }
                }
            }

            item {
                SettingsSection(
                    title = "Attendance target",
                    icon = Icons.Outlined.TrackChanges
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(70, 75, 80, 85, 90).forEach { pct ->
                            FilterChip(
                                selected = preferences.targetAttendancePercent == pct,
                                onClick = { onSetTargetPercent(pct) },
                                shape = CircleShape,
                                label = { Text("$pct%") }
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(
                    title = "Appearance",
                    icon = Icons.Outlined.Palette
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                shape = CircleShape,
                                label = {
                                    Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                                }
                            )
                        }
                    }
                }
            }

            item {
                val todayIso = remember { java.time.LocalDate.now().toString() }
                val sortedHolidays = remember(preferences.holidayDates) {
                    preferences.holidayDates.sorted()
                }
                SettingsSection(
                    title = "Holidays",
                    icon = Icons.Outlined.CalendarMonth
                ) {
                    SettingSwitchRow(
                        title = "Today is a holiday",
                        subtitle = "Skip all class reminders and prompts for today",
                        checked = todayIso in preferences.holidayDates,
                        onCheckedChange = { onSetHolidayForDate(todayIso, it) }
                    )
                    OutlinedButton(
                        onClick = {
                            val now = java.time.LocalDate.now()
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val picked = java.time.LocalDate.of(year, month + 1, dayOfMonth).toString()
                                    onSetHolidayForDate(picked, true)
                                },
                                now.year,
                                now.monthValue - 1,
                                now.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Add extra holiday date")
                    }
                    if (sortedHolidays.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sortedHolidays.forEach { date ->
                                FilterChip(
                                    selected = true,
                                    onClick = { onSetHolidayForDate(date, false) },
                                    shape = CircleShape,
                                    label = { Text(date) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove holiday $date",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSection(
                    title = "Share & import (JSON / Excel / CSV)",
                    icon = Icons.Outlined.CalendarMonth
                ) {
                    Text(
                        text = "Import or export timetables and attendance as JSON, Excel (.xlsx), or CSV — or load a preset from GitHub. Excel supports timetable rows, attendance logs (Subject, Date, Status), and summary sheets (Subject, Attended, Total).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportTimetableJsonLauncher.launch("classping-timetable.json") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp),
                            shape = CircleShape
                        ) {
                            Text("Share JSON")
                        }
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("classping-timetable.csv") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp),
                            shape = CircleShape
                        ) {
                            Text("Export CSV")
                        }
                    }
                    OutlinedButton(
                        onClick = { exportExcelLauncher.launch("classping-data.xlsx") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Export Excel workbook (.xlsx)")
                    }
                    OutlinedButton(
                        onClick = { importTimetableFileLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Import JSON, Excel (.xlsx), or CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            showPresetDialog = true
                            isLoadingPresets = true
                            presetError = null
                            onFetchPresets { result ->
                                isLoadingPresets = false
                                result.fold(
                                    onSuccess = { loadedPresets = it },
                                    onFailure = { presetError = it.localizedMessage ?: "Could not load presets (check internet)" }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text("Load shared preset from GitHub")
                    }
                }
            }

            item {
                SettingsSection(
                    title = "Local data & backup",
                    icon = Icons.Outlined.Storage
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("classping-backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp),
                            shape = CircleShape
                        ) {
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json")) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp),
                            shape = CircleShape
                        ) {
                            Text("Import JSON")
                        }
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        shape = CircleShape
                    ) {
                        Text(
                            text = "Delete all local data",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                Surface(
                    onClick = onOpenAbout,
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "About ClassPing & privacy",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Offline-first architecture, permissions, and limitations",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                var isCheckingUpdate by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = {
                        if (isCheckingUpdate) return@OutlinedButton
                        isCheckingUpdate = true
                        onCheckForUpdate { result ->
                            isCheckingUpdate = false
                            scope.launch {
                                result.fold(
                                    onSuccess = { update ->
                                        if (update == null) {
                                            snackbarHostState.showSnackbar(
                                                "You're on the latest version (v${io.github.bellsync.app.BuildConfig.VERSION_NAME})"
                                            )
                                        } else {
                                            snackbarHostState.showSnackbar("Update v${update.latestVersion} available — opening download")
                                            onDownloadUpdate(update.downloadUrl)
                                        }
                                    },
                                    onFailure = { err ->
                                        snackbarHostState.showSnackbar(
                                            err.localizedMessage ?: "Could not check for updates (check internet)"
                                        )
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp),
                    shape = CircleShape
                ) {
                    Text(
                        if (isCheckingUpdate) "Checking for updates…"
                        else "Check for updates (v${io.github.bellsync.app.BuildConfig.VERSION_NAME})"
                    )
                }
            }

            item {
                io.github.bellsync.app.ui.components.DeveloperFooter()
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete all local data?") },
            text = {
                Text("This permanently removes all subjects, timetable classes, and attendance history from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData {
                            scope.launch {
                                snackbarHostState.showSnackbar("All local data deleted")
                            }
                        }
                    }
                ) {
                    Text("Delete all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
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
                                text = "Fetching preset list from GitHub…",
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
                                text = "No presets found in timetables/index.json yet.",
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
                                                        val dupText = if (summary.skippedDuplicates > 0) {
                                                            " (${summary.skippedDuplicates} duplicate skipped)"
                                                        } else {
                                                            ""
                                                        }
                                                        snackbarHostState.showSnackbar(
                                                            "Loaded \"${preset.name}\": added ${summary.added} classes$dupText"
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
}

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
