package io.github.bellsync.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bellsync.app.BellSyncApplication
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.data.preferences.ThemeMode
import io.github.bellsync.app.data.preferences.UserPreferences
import io.github.bellsync.app.domain.attendance.AttendanceCalculator
import io.github.bellsync.app.domain.attendance.AttendanceCounts
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.SubjectSummary
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.ocr.ParsedOcrClassDraft
import io.github.bellsync.app.platform.ocr.MlKitTimetableRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OcrUiState(
    val isProcessing: Boolean = false,
    val drafts: List<ParsedOcrClassDraft> = emptyList(),
    val unparsedLines: List<String> = emptyList(),
    val qualityWarnings: List<String> = emptyList(),
    val errorMessage: String? = null
)

class BellSyncViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BellSyncApplication
    private val repository = app.container.repository
    private val preferences = app.container.preferences
    val alarmScheduler = app.container.alarmScheduler
    val notificationHelper = app.container.notificationHelper
    private val ocrRecognizer = MlKitTimetableRecognizer(application)

    val userPreferences: StateFlow<UserPreferences> = preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val timetableClasses: StateFlow<List<TimetableClassItem>> = repository.observeTimetableClasses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attendanceRecords: StateFlow<List<AttendanceRecordItem>> = repository.observeAttendanceRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val overallCounts: StateFlow<AttendanceCounts> = attendanceRecords
        .map { AttendanceCalculator.calculateCounts(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            AttendanceCounts(0, 0, 0, 0, 0, null)
        )

    val subjectSummaries: StateFlow<List<SubjectSummary>> = repository
        .observeSubjectSummaries(preferences.preferencesFlow.map { it.targetAttendancePercent })
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ocrState = MutableStateFlow(OcrUiState())
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _availableUpdate = MutableStateFlow<io.github.bellsync.app.platform.update.AvailableUpdate?>(null)
    val availableUpdate: StateFlow<io.github.bellsync.app.platform.update.AvailableUpdate?> =
        _availableUpdate.asStateFlow()

    init {
        checkForUpdateIfDue()
    }

    private fun checkForUpdateIfDue() {
        viewModelScope.launch {
            val prefs = preferences.preferencesFlow.first()
            val now = System.currentTimeMillis()
            val twelveHoursMillis = 12L * 60L * 60L * 1000L
            if (now - prefs.lastUpdateCheckEpochMillis < twelveHoursMillis) return@launch
            preferences.setLastUpdateCheckEpochMillis(now)

            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.github.bellsync.app.platform.update.AppUpdateChecker.checkForUpdate(
                    io.github.bellsync.app.BuildConfig.VERSION_NAME
                )
            }
            result.getOrNull()?.let { update ->
                if (update.latestVersion != prefs.dismissedUpdateVersion) {
                    _availableUpdate.value = update
                }
            }
        }
    }

    fun checkForUpdateManually(
        onResult: (Result<io.github.bellsync.app.platform.update.AvailableUpdate?>) -> Unit
    ) {
        viewModelScope.launch {
            preferences.setLastUpdateCheckEpochMillis(System.currentTimeMillis())
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.github.bellsync.app.platform.update.AppUpdateChecker.checkForUpdate(
                    io.github.bellsync.app.BuildConfig.VERSION_NAME
                )
            }
            result.getOrNull()?.let { update ->
                _availableUpdate.value = update
            }
            onResult(result)
        }
    }

    fun dismissAvailableUpdate() {
        val current = _availableUpdate.value ?: return
        _availableUpdate.value = null
        viewModelScope.launch {
            preferences.setDismissedUpdateVersion(current.latestVersion)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferences.setOnboardingCompleted(true)
        }
    }

    fun saveTimetableClass(
        editingClassId: Long?,
        subjectName: String,
        daysOfWeek: List<Int>,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        room: String?,
        faculty: String?,
        reminderOffsetMinutes: Int,
        enabled: Boolean,
        notes: String?,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            val savedIds = repository.saveTimetableClasses(
                editingClassId = editingClassId,
                subjectName = subjectName,
                daysOfWeek = daysOfWeek,
                startMinutesOfDay = startMinutesOfDay,
                endMinutesOfDay = endMinutesOfDay,
                room = room,
                faculty = faculty,
                reminderOffsetMinutes = reminderOffsetMinutes,
                enabled = enabled,
                notes = notes
            )
            for (id in savedIds) {
                val item = repository.getTimetableClassById(id)
                if (item != null) {
                    alarmScheduler.scheduleClassAlarm(item)
                }
            }
            onSaved()
        }
    }

    fun duplicateClass(item: TimetableClassItem) {
        viewModelScope.launch {
            val newId = repository.duplicateClass(item)
            repository.getTimetableClassById(newId)?.let {
                alarmScheduler.scheduleClassAlarm(it)
            }
        }
    }

    fun setClassEnabled(classId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.setClassEnabled(classId, enabled)
            if (enabled) {
                repository.getTimetableClassById(classId)?.let {
                    alarmScheduler.scheduleClassAlarm(it)
                }
            } else {
                alarmScheduler.cancelClassAlarm(classId)
            }
        }
    }

    fun deleteClass(classId: Long) {
        viewModelScope.launch {
            alarmScheduler.cancelClassAlarm(classId)
            repository.deleteClass(classId)
        }
    }

    fun processTimetableImage(uri: Uri, onReadyForReview: () -> Unit) {
        viewModelScope.launch {
            val preCheck = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ocrRecognizer.analyzeQualityFromUri(uri)
            }
            _ocrState.value = OcrUiState(
                isProcessing = true,
                qualityWarnings = preCheck?.warnings.orEmpty()
            )
            val knownSubjects = subjectSummaries.value.map { it.subjectName }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ocrRecognizer.recognizeFromUri(uri, knownSubjects)
            }
            result.fold(
                onSuccess = { output ->
                    val parsed = output.parseResult
                    val warnings = output.qualityReport?.warnings ?: preCheck?.warnings.orEmpty()
                    if (parsed.drafts.isEmpty()) {
                        _ocrState.value = OcrUiState(
                            isProcessing = false,
                            unparsedLines = parsed.unparsedLines,
                            qualityWarnings = warnings,
                            errorMessage = "No timetable entries could be recognized. You can try another image or add classes manually."
                        )
                    } else {
                        _ocrState.value = OcrUiState(
                            isProcessing = false,
                            drafts = parsed.drafts,
                            unparsedLines = parsed.unparsedLines,
                            qualityWarnings = warnings
                        )
                        onReadyForReview()
                    }
                },
                onFailure = { error ->
                    _ocrState.value = OcrUiState(
                        isProcessing = false,
                        qualityWarnings = preCheck?.warnings.orEmpty(),
                        errorMessage = error.localizedMessage ?: "Failed to read image on device."
                    )
                }
            )
        }
    }

    fun updateOcrDraft(updated: ParsedOcrClassDraft) {
        _ocrState.value = _ocrState.value.copy(
            drafts = _ocrState.value.drafts.map { if (it.tempId == updated.tempId) updated else it }
        )
    }

    fun addOcrDraft(draft: ParsedOcrClassDraft) {
        _ocrState.value = _ocrState.value.copy(
            drafts = _ocrState.value.drafts + draft
        )
    }

    fun deleteOcrDraft(tempId: String) {
        _ocrState.value = _ocrState.value.copy(
            drafts = _ocrState.value.drafts.filterNot { it.tempId == tempId }
        )
    }

    fun confirmOcrDrafts(onConfirmed: () -> Unit) {
        viewModelScope.launch {
            val drafts = _ocrState.value.drafts
            if (drafts.isEmpty()) return@launch
            val defaultOffset = preferences.preferencesFlow.first().defaultReminderOffsetMinutes
            repository.saveOcrDrafts(drafts, defaultOffset)
            alarmScheduler.reconcileAllAlarms()
            _ocrState.value = OcrUiState()
            onConfirmed()
        }
    }

    fun clearOcrState() {
        _ocrState.value = OcrUiState()
    }

    fun editAttendanceRecord(recordId: Long, status: AttendanceStatus) {
        viewModelScope.launch {
            repository.editAttendanceRecord(recordId, status)
        }
    }

    fun addManualAttendanceRecord(
        subjectName: String,
        occurrenceDate: String,
        status: AttendanceStatus
    ) {
        viewModelScope.launch {
            repository.addManualAttendanceRecord(
                subjectName = subjectName,
                occurrenceDate = occurrenceDate,
                status = status
            )
        }
    }

    fun recordTodayAttendance(item: TimetableClassItem, status: AttendanceStatus) {
        viewModelScope.launch {
            val todayIso = java.time.LocalDate.now().toString()
            repository.recordPromptAttendance(
                timetableClassId = item.id,
                occurrenceDate = todayIso,
                status = status
            )
            alarmScheduler.cancelFollowUpReminder(item.id)
            notificationHelper.cancelNotification(
                io.github.bellsync.app.platform.notification.NotificationHelper.notificationIdFor(item.id, todayIso)
            )
        }
    }

    fun updateSubjectTarget(subjectId: Long, targetPercent: Int?) {
        viewModelScope.launch {
            repository.updateSubjectTarget(subjectId, targetPercent)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setRemindersEnabled(enabled)
            alarmScheduler.reconcileAllAlarms()
        }
    }

    fun setSilentMode(silent: Boolean) {
        viewModelScope.launch { preferences.setSilentMode(silent) }
    }

    fun setDefaultReminderOffset(minutes: Int) {
        viewModelScope.launch { preferences.setDefaultReminderOffset(minutes) }
    }

    fun setFullScreenPromptEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setFullScreenPromptEnabled(enabled) }
    }

    fun setTargetAttendancePercent(percent: Int) {
        viewModelScope.launch { preferences.setTargetAttendancePercent(percent) }
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    suspend fun exportTimetableOnlyJson(): String = repository.exportTimetableOnlyJson()

    suspend fun exportTimetableCsv(): String = repository.exportTimetableCsv()

    suspend fun exportExcelWorkbook(): ByteArray {
        val target = preferences.preferencesFlow.first().targetAttendancePercent
        return repository.exportExcelWorkbook(target)
    }

    fun importBackupJson(rawJson: String, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val result = repository.importBackupJson(rawJson)
            if (result.isSuccess) {
                alarmScheduler.reconcileAllAlarms()
            }
            onResult(result)
        }
    }

    fun importTimetableFileBytes(
        bytes: ByteArray,
        onResult: (Result<io.github.bellsync.app.data.repository.TimetableImportResult>) -> Unit
    ) {
        viewModelScope.launch {
            val defaultOffset = preferences.preferencesFlow.first().defaultReminderOffsetMinutes
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.importFileBytes(bytes, defaultOffset)
            }
            if (result.isSuccess) {
                alarmScheduler.reconcileAllAlarms()
            }
            onResult(result)
        }
    }

    fun importTimetableFile(
        rawText: String,
        onResult: (Result<io.github.bellsync.app.data.repository.TimetableImportResult>) -> Unit
    ) {
        viewModelScope.launch {
            val defaultOffset = preferences.preferencesFlow.first().defaultReminderOffsetMinutes
            val result = repository.importTimetableAuto(rawText, defaultOffset)
            if (result.isSuccess) {
                alarmScheduler.reconcileAllAlarms()
            }
            onResult(result)
        }
    }

    fun fetchOnlinePresets(
        onResult: (Result<List<io.github.bellsync.app.platform.preset.TimetablePreset>>) -> Unit
    ) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.github.bellsync.app.platform.preset.TimetablePresetFetcher.fetchPresetIndex()
            }
            onResult(result)
        }
    }

    fun importOnlinePreset(
        preset: io.github.bellsync.app.platform.preset.TimetablePreset,
        onResult: (Result<io.github.bellsync.app.data.repository.TimetableImportResult>) -> Unit
    ) {
        viewModelScope.launch {
            val contentResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.github.bellsync.app.platform.preset.TimetablePresetFetcher.fetchPresetContent(preset.url)
            }
            val raw = contentResult.getOrElse { err ->
                onResult(Result.failure(err))
                return@launch
            }
            val defaultOffset = preferences.preferencesFlow.first().defaultReminderOffsetMinutes
            val importResult = repository.importTimetableAuto(raw, defaultOffset)
            if (importResult.isSuccess) {
                alarmScheduler.reconcileAllAlarms()
            }
            onResult(importResult)
        }
    }

    fun deleteAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            val classes = timetableClasses.value
            classes.forEach { alarmScheduler.cancelClassAlarm(it.id) }
            repository.deleteAllData()
            onDone()
        }
    }

    fun setHolidayForDate(isoDate: String, isHoliday: Boolean) {
        viewModelScope.launch {
            preferences.setHolidayForDate(isoDate, isHoliday)
            if (isHoliday && isoDate == java.time.LocalDate.now().toString()) {
                alarmScheduler.cancelAllFollowUps()
            }
            alarmScheduler.reconcileAllAlarms()
        }
    }

    fun confirmRegularClassesToday(isoDate: String) {
        viewModelScope.launch {
            preferences.markHolidayPromptAnswered(isoDate)
        }
    }
}
