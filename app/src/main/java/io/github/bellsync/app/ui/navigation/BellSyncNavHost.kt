package io.github.bellsync.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.bellsync.app.ui.BellSyncViewModel
import io.github.bellsync.app.ui.attendance.AttendanceHistoryScreen
import io.github.bellsync.app.ui.attendance.AttendanceScreen
import io.github.bellsync.app.ui.attendance.SubjectDetailScreen
import io.github.bellsync.app.ui.home.HomeScreen
import io.github.bellsync.app.ui.onboarding.OnboardingScreen
import io.github.bellsync.app.ui.scanner.OcrImportScreen
import io.github.bellsync.app.ui.scanner.OcrReviewScreen
import io.github.bellsync.app.ui.settings.AboutPrivacyScreen
import io.github.bellsync.app.ui.settings.SettingsScreen
import io.github.bellsync.app.ui.timetable.ClassEditorScreen
import io.github.bellsync.app.ui.timetable.TimetableScreen
import java.time.LocalDate

private data class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomDestinations = listOf(
    BottomNavDestination(BellSyncRoutes.HOME, "Home", Icons.Outlined.Home),
    BottomNavDestination(BellSyncRoutes.TIMETABLE, "Timetable", Icons.Outlined.CalendarMonth),
    BottomNavDestination(BellSyncRoutes.ATTENDANCE, "Attendance", Icons.Outlined.CheckCircleOutline),
    BottomNavDestination(BellSyncRoutes.SETTINGS, "Settings", Icons.Outlined.Settings)
)

@Composable
fun BellSyncAppScaffold(
    viewModel: BellSyncViewModel,
    requestedRoute: String? = null,
    onRequestedRouteHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val timetableClasses by viewModel.timetableClasses.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val overallCounts by viewModel.overallCounts.collectAsStateWithLifecycle()
    val subjectSummaries by viewModel.subjectSummaries.collectAsStateWithLifecycle()
    val ocrState by viewModel.ocrState.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    val openSafeUpdateUrl: (String) -> Unit = { url ->
        if (io.github.bellsync.app.platform.update.AppUpdateChecker.isAllowedDownloadUrl(url) ||
            io.github.bellsync.app.platform.update.AppUpdateChecker.isAllowedReleasePageUrl(url)
        ) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                )
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route in bottomDestinations.map { it.route }

    val startDestination = if (preferences.onboardingCompleted) {
        BellSyncRoutes.HOME
    } else {
        BellSyncRoutes.ONBOARDING
    }

    val navigateToTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(BellSyncRoutes.HOME) {
                saveState = route != BellSyncRoutes.HOME
                inclusive = false
            }
            launchSingleTop = true
            restoreState = route != BellSyncRoutes.HOME
        }
    }

    LaunchedEffect(requestedRoute) {
        if (requestedRoute == BellSyncRoutes.ATTENDANCE) {
            navigateToTopLevel(BellSyncRoutes.ATTENDANCE)
            onRequestedRouteHandled()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        bottomDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopLevel(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BellSyncRoutes.ONBOARDING) {
                OnboardingScreen(
                    alarmScheduler = viewModel.alarmScheduler,
                    notificationHelper = viewModel.notificationHelper,
                    onScanTimetable = {
                        viewModel.completeOnboarding()
                        navController.navigate(BellSyncRoutes.OCR_IMPORT) {
                            popUpTo(BellSyncRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onAddManually = {
                        viewModel.completeOnboarding()
                        navController.navigate(BellSyncRoutes.classEditor()) {
                            popUpTo(BellSyncRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onSkip = {
                        viewModel.completeOnboarding()
                        navController.navigate(BellSyncRoutes.HOME) {
                            popUpTo(BellSyncRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(BellSyncRoutes.HOME) {
                val todayIso = LocalDate.now().toString()
                val isTodayHoliday = todayIso in preferences.holidayDates
                val showHolidayPrompt = !isTodayHoliday && preferences.lastHolidayPromptDate != todayIso
                HomeScreen(
                    timetableClasses = timetableClasses,
                    todayAttendanceRecords = attendanceRecords,
                    overallCounts = overallCounts,
                    targetPercent = preferences.targetAttendancePercent,
                    remindersEnabled = preferences.remindersEnabled,
                    isTodayHoliday = isTodayHoliday,
                    showHolidayPrompt = showHolidayPrompt,
                    availableUpdate = availableUpdate,
                    onDownloadUpdate = openSafeUpdateUrl,
                    onDismissUpdate = viewModel::dismissAvailableUpdate,
                    onMarkTodayHoliday = { isHoliday ->
                        viewModel.setHolidayForDate(todayIso, isHoliday)
                    },
                    onConfirmRegularDay = {
                        viewModel.confirmRegularClassesToday(todayIso)
                    },
                    onMarkAttendance = viewModel::recordTodayAttendance,
                    onScanTimetable = { navController.navigate(BellSyncRoutes.OCR_IMPORT) },
                    onAddClass = { navController.navigate(BellSyncRoutes.classEditor()) },
                    onOpenTimetable = { navigateToTopLevel(BellSyncRoutes.TIMETABLE) },
                    onOpenAttendance = { navigateToTopLevel(BellSyncRoutes.ATTENDANCE) },
                    onOpenSettings = { navigateToTopLevel(BellSyncRoutes.SETTINGS) }
                )
            }

            composable(BellSyncRoutes.TIMETABLE) {
                TimetableScreen(
                    timetableClasses = timetableClasses,
                    onAddClass = { day -> navController.navigate(BellSyncRoutes.classEditor(dayOfWeek = day)) },
                    onEditClass = { id -> navController.navigate(BellSyncRoutes.classEditor(classId = id)) },
                    onDuplicateClass = viewModel::duplicateClass,
                    onToggleEnabled = viewModel::setClassEnabled,
                    onDeleteClass = viewModel::deleteClass,
                    onDeleteAllData = viewModel::deleteAllData,
                    onScanTimetable = { navController.navigate(BellSyncRoutes.OCR_IMPORT) },
                    onImportImageUri = { uri ->
                        viewModel.processTimetableImage(uri) {
                            navController.navigate(BellSyncRoutes.OCR_REVIEW)
                        }
                    },
                    onImportFileBytes = viewModel::importTimetableFileBytes,
                    onFetchPresets = viewModel::fetchOnlinePresets,
                    onImportPreset = viewModel::importOnlinePreset
                )
            }

            composable(
                route = "${BellSyncRoutes.CLASS_EDITOR}?classId={classId}&day={day}",
                arguments = listOf(
                    navArgument("classId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("day") {
                        type = NavType.IntType
                        defaultValue = LocalDate.now().dayOfWeek.value
                    }
                )
            ) { entry ->
                val classIdArg = entry.arguments?.getLong("classId") ?: -1L
                val dayArg = entry.arguments?.getInt("day") ?: LocalDate.now().dayOfWeek.value
                val editingClass = if (classIdArg > 0L) {
                    timetableClasses.firstOrNull { it.id == classIdArg }
                } else {
                    null
                }

                ClassEditorScreen(
                    editingClass = editingClass,
                    initialDayOfWeek = dayArg,
                    defaultReminderOffset = preferences.defaultReminderOffsetMinutes,
                    existingClasses = timetableClasses,
                    onNavigateBack = { navController.popBackStack() },
                    onSave = { id, subject, days, start, end, room, faculty, offset, enabled, notes ->
                        viewModel.saveTimetableClass(
                            editingClassId = id,
                            subjectName = subject,
                            daysOfWeek = days,
                            startMinutesOfDay = start,
                            endMinutesOfDay = end,
                            room = room,
                            faculty = faculty,
                            reminderOffsetMinutes = offset,
                            enabled = enabled,
                            notes = notes,
                            onSaved = { navController.popBackStack() }
                        )
                    }
                )
            }

            composable(BellSyncRoutes.OCR_IMPORT) {
                OcrImportScreen(
                    ocrState = ocrState,
                    onImageSelected = { uri ->
                        viewModel.processTimetableImage(uri) {
                            navController.navigate(BellSyncRoutes.OCR_REVIEW)
                        }
                    },
                    onManualEntry = {
                        viewModel.clearOcrState()
                        navController.navigate(BellSyncRoutes.classEditor())
                    },
                    onNavigateBack = {
                        viewModel.clearOcrState()
                        navController.popBackStack()
                    }
                )
            }

            composable(BellSyncRoutes.OCR_REVIEW) {
                OcrReviewScreen(
                    ocrState = ocrState,
                    onUpdateDraft = viewModel::updateOcrDraft,
                    onAddDraft = viewModel::addOcrDraft,
                    onDeleteDraft = viewModel::deleteOcrDraft,
                    onConfirm = {
                        viewModel.confirmOcrDrafts {
                            navController.navigate(BellSyncRoutes.TIMETABLE) {
                                popUpTo(BellSyncRoutes.HOME)
                            }
                        }
                    },
                    onScanAgain = {
                        viewModel.clearOcrState()
                        navController.popBackStack()
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(BellSyncRoutes.ATTENDANCE) {
                AttendanceScreen(
                    overallCounts = overallCounts,
                    targetPercent = preferences.targetAttendancePercent,
                    subjectSummaries = subjectSummaries,
                    onOpenSubject = { subjectId ->
                        navController.navigate(BellSyncRoutes.subjectDetail(subjectId))
                    },
                    onOpenHistory = {
                        navController.navigate(BellSyncRoutes.ATTENDANCE_HISTORY)
                    }
                )
            }

            composable(
                route = "${BellSyncRoutes.SUBJECT_DETAIL}/{subjectId}",
                arguments = listOf(navArgument("subjectId") { type = NavType.LongType })
            ) { entry ->
                val subjectId = entry.arguments?.getLong("subjectId") ?: -1L
                val summary = subjectSummaries.firstOrNull { it.subjectId == subjectId }
                val records = attendanceRecords.filter { it.subjectId == subjectId }
                SubjectDetailScreen(
                    summary = summary,
                    records = records,
                    onEditRecord = viewModel::editAttendanceRecord,
                    onUpdateTarget = viewModel::updateSubjectTarget,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(BellSyncRoutes.ATTENDANCE_HISTORY) {
                AttendanceHistoryScreen(
                    records = attendanceRecords,
                    availableSubjects = subjectSummaries.map { it.subjectName }.sorted(),
                    onEditRecord = viewModel::editAttendanceRecord,
                    onAddManualRecord = viewModel::addManualAttendanceRecord,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(BellSyncRoutes.SETTINGS) {
                SettingsScreen(
                    preferences = preferences,
                    alarmScheduler = viewModel.alarmScheduler,
                    notificationHelper = viewModel.notificationHelper,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetRemindersEnabled = viewModel::setRemindersEnabled,
                    onSetSilentMode = viewModel::setSilentMode,
                    onSetDefaultOffset = viewModel::setDefaultReminderOffset,
                    onSetFullScreenPrompt = viewModel::setFullScreenPromptEnabled,
                    onSetTargetPercent = viewModel::setTargetAttendancePercent,
                    onSetHolidayForDate = viewModel::setHolidayForDate,
                    onExportJson = viewModel::exportBackupJson,
                    onExportExcel = viewModel::exportExcelWorkbook,
                    onCheckForUpdate = viewModel::checkForUpdateManually,
                    onDownloadUpdate = openSafeUpdateUrl,
                    onOpenAbout = { navController.navigate(BellSyncRoutes.ABOUT) }
                )
            }

            composable(BellSyncRoutes.ABOUT) {
                AboutPrivacyScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
