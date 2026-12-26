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
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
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
import io.github.bellsync.app.BuildConfig
import io.github.bellsync.app.data.preferences.ThemeMode
import io.github.bellsync.app.data.preferences.UserPreferences
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.platform.alarm.AlarmScheduler
import io.github.bellsync.app.platform.notification.NotificationHelper
import io.github.bellsync.app.platform.update.AvailableUpdate
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.DeveloperFooter
import io.github.bellsync.app.ui.components.PermissionState
import io.github.bellsync.app.ui.components.PermissionStatusRow
import io.github.bellsync.app.ui.theme.BellSyncDimens
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    onExportExcel: suspend () -> ByteArray,
    onCheckForUpdate: ((Result<AvailableUpdate?>) -> Unit) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var refreshTick by remember { mutableIntStateOf(0) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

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

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Backup JSON exported")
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
                snackbarHostState.showSnackbar("Excel workbook exported")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsSection(
                    title = "Reminders",
                    icon = Icons.Outlined.NotificationsNone
                ) {
                    SettingSwitchRow(
                        title = "Class reminders",
                        subtitle = "Prompt for enabled classes",
                        checked = preferences.remindersEnabled,
                        onCheckedChange = onSetRemindersEnabled
                    )
                    SettingSwitchRow(
                        title = "Silent mode",
                        subtitle = "No sound or vibration",
                        checked = preferences.silentMode,
                        onCheckedChange = onSetSilentMode
                    )
                    SettingSwitchRow(
                        title = "Full-screen prompt",
                        subtitle = "Pop up automatically when permitted",
                        checked = preferences.fullScreenPromptEnabled,
                        onCheckedChange = onSetFullScreenPrompt
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Default timing",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TimeFormatters.REMINDER_OFFSET_OPTIONS.forEach { offset ->
                                FilterChip(
                                    selected = preferences.defaultReminderOffsetMinutes == offset,
                                    onClick = { onSetDefaultOffset(offset) },
                                    shape = CircleShape,
                                    label = { Text(TimeFormatters.formatReminderOffset(offset)) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSection(
                    title = "Permissions",
                    icon = Icons.Outlined.Security
                ) {
                    PermissionStatusRow(
                        title = "Notifications",
                        description = "Show silent reminder notifications.",
                        state = if (hasNotif) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Grant",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                    PermissionStatusRow(
                        title = "Exact alarms",
                        description = "Fire reminders precisely on time.",
                        state = if (hasExactAlarm) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Allow",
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
                        description = "Open attendance screen directly.",
                        state = if (hasOverlay) PermissionState.GRANTED else PermissionState.NEEDED,
                        actionLabel = "Allow",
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
                        title = "Full-screen lock screen",
                        description = "Optional OS-gated lock-screen prompt.",
                        state = if (hasFullScreen) PermissionState.GRANTED else PermissionState.RESTRICTED,
                        actionLabel = "Settings",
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
                }
            }

            item {
                SettingsSection(
                    title = "Attendance & theme",
                    icon = Icons.Outlined.Tune
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Target percentage",
                            style = MaterialTheme.typography.bodyLarge
                        )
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Appearance",
                            style = MaterialTheme.typography.bodyLarge
                        )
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
            }

            item {
                val todayIso = remember { LocalDate.now().toString() }
                val sortedHolidays = remember(preferences.holidayDates) {
                    preferences.holidayDates.sorted()
                }
                SettingsSection(
                    title = "Holidays",
                    icon = Icons.Outlined.CalendarMonth
                ) {
                    SettingSwitchRow(
                        title = "Today is a holiday",
                        subtitle = "Skip all prompts for today",
                        checked = todayIso in preferences.holidayDates,
                        onCheckedChange = { onSetHolidayForDate(todayIso, it) }
                    )
                    OutlinedButton(
                        onClick = {
                            val now = LocalDate.now()
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val picked = LocalDate.of(year, month + 1, dayOfMonth).toString()
                                    onSetHolidayForDate(picked, true)
                                },
                                now.year,
                                now.monthValue - 1,
                                now.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp),
                        shape = CircleShape
                    ) {
                        Text("Add holiday date")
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
                    title = "Backup & export",
                    icon = Icons.Outlined.Storage
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportExcelLauncher.launch("classping-data.xlsx") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp),
                            shape = CircleShape
                        ) {
                            Text("Export Excel")
                        }
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("classping-backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp),
                            shape = CircleShape
                        ) {
                            Text("Export JSON")
                        }
                    }
                    Text(
                        text = "To import an image, Excel (.xlsx), JSON, or CSV file, use the Import icon in Timetable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            .padding(16.dp),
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
                                text = "Offline-first design & permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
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
                                                "You're on the latest version (v${BuildConfig.VERSION_NAME})"
                                            )
                                        } else {
                                            snackbarHostState.showSnackbar("Update v${update.latestVersion} available")
                                            onDownloadUpdate(update.downloadUrl)
                                        }
                                    },
                                    onFailure = { err ->
                                        snackbarHostState.showSnackbar(
                                            err.localizedMessage ?: "Could not check for updates"
                                        )
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 42.dp),
                    shape = CircleShape
                ) {
                    Text(
                        if (isCheckingUpdate) "Checking for updates…"
                        else "Check for updates (v${BuildConfig.VERSION_NAME})"
                    )
                }
            }

            item {
                DeveloperFooter()
            }
        }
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
