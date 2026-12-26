package io.github.bellsync.app.data.repository

import androidx.room.withTransaction
import io.github.bellsync.app.data.backup.BackupAttendanceRecord
import io.github.bellsync.app.data.backup.BackupSubject
import io.github.bellsync.app.data.backup.BackupTimetableClass
import io.github.bellsync.app.data.backup.BellSyncBackup
import io.github.bellsync.app.data.backup.DaysScheduleConverter
import io.github.bellsync.app.data.backup.DaysScheduleTimetable
import io.github.bellsync.app.data.local.database.BellSyncDatabase
import io.github.bellsync.app.data.local.entity.AttendanceRecordEntity
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import io.github.bellsync.app.data.local.entity.SubjectEntity
import io.github.bellsync.app.data.local.entity.TimetableClassEntity
import io.github.bellsync.app.domain.attendance.AttendanceCalculator
import io.github.bellsync.app.domain.model.AttendanceRecordItem
import io.github.bellsync.app.domain.model.SubjectSummary
import io.github.bellsync.app.domain.model.TimetableClassItem
import io.github.bellsync.app.domain.ocr.ParsedOcrClassDraft
import io.github.bellsync.app.domain.timetable.TimeFormatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class TimetableImportResult(
    val added: Int,
    val skippedDuplicates: Int,
    val skippedInvalid: Int = 0,
    val attendanceAdded: Int = 0,
    val attendanceDuplicates: Int = 0,
    val detectedFormat: String = "File"
)

class BellSyncRepository(
    private val database: BellSyncDatabase
) {
    private val subjectDao = database.subjectDao()
    private val timetableDao = database.timetableDao()
    private val attendanceDao = database.attendanceDao()

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun observeTimetableClasses(): Flow<List<TimetableClassItem>> =
        timetableDao.observeAllWithSubject().map { list ->
            list.map { row ->
                TimetableClassItem(
                    id = row.timetableClass.id,
                    subjectId = row.subject.id,
                    subjectName = row.subject.name,
                    dayOfWeek = row.timetableClass.dayOfWeek,
                    startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                    endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                    room = row.timetableClass.roomOverride ?: row.subject.room,
                    faculty = row.timetableClass.facultyOverride ?: row.subject.facultyName,
                    reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                    enabled = row.timetableClass.enabled,
                    notes = row.timetableClass.notes
                )
            }
        }

    suspend fun getEnabledTimetableClasses(): List<TimetableClassItem> =
        timetableDao.getEnabledWithSubject().map { row ->
            TimetableClassItem(
                id = row.timetableClass.id,
                subjectId = row.subject.id,
                subjectName = row.subject.name,
                dayOfWeek = row.timetableClass.dayOfWeek,
                startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                room = row.timetableClass.roomOverride ?: row.subject.room,
                faculty = row.timetableClass.facultyOverride ?: row.subject.facultyName,
                reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                enabled = row.timetableClass.enabled,
                notes = row.timetableClass.notes
            )
        }

    suspend fun getTimetableClassById(id: Long): TimetableClassItem? {
        val row = timetableDao.getByIdWithSubject(id) ?: return null
        return TimetableClassItem(
            id = row.timetableClass.id,
            subjectId = row.subject.id,
            subjectName = row.subject.name,
            dayOfWeek = row.timetableClass.dayOfWeek,
            startMinutesOfDay = row.timetableClass.startMinutesOfDay,
            endMinutesOfDay = row.timetableClass.endMinutesOfDay,
            room = row.timetableClass.roomOverride ?: row.subject.room,
            faculty = row.timetableClass.facultyOverride ?: row.subject.facultyName,
            reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
            enabled = row.timetableClass.enabled,
            notes = row.timetableClass.notes
        )
    }

    fun observeAttendanceRecords(): Flow<List<AttendanceRecordItem>> =
        attendanceDao.observeAll().map { rows ->
            rows.map { it.toDomain() }
        }

    fun observeSubjectSummaries(defaultTargetPercentFlow: Flow<Int>): Flow<List<SubjectSummary>> =
        combine(
            subjectDao.observeAll(),
            attendanceDao.observeAll(),
            defaultTargetPercentFlow
        ) { subjects, records, defaultTarget ->
            val grouped = records.groupBy { it.subjectId }
            subjects.map { subject ->
                val subjectRecords = grouped[subject.id].orEmpty().map { it.toDomain() }
                val counts = AttendanceCalculator.calculateCounts(subjectRecords)
                val target = subject.attendanceTargetPercent ?: defaultTarget
                SubjectSummary(
                    subjectId = subject.id,
                    subjectName = subject.name,
                    faculty = subject.facultyName,
                    room = subject.room,
                    targetPercent = target,
                    presentCount = counts.present,
                    absentCount = counts.absent,
                    pendingCount = counts.pending,
                    cancelledCount = counts.cancelled,
                    conductedCount = counts.conducted,
                    percentage = counts.percentage,
                    projection = AttendanceCalculator.calculateProjection(
                        present = counts.present,
                        conducted = counts.conducted,
                        targetPercent = target
                    )
                )
            }
        }

    suspend fun saveTimetableClasses(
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
    ): List<Long> = database.withTransaction {
        val cleanName = subjectName.trim()
        val cleanRoom = room?.trim()?.takeIf { it.isNotBlank() }
        val cleanFaculty = faculty?.trim()?.takeIf { it.isNotBlank() }
        val cleanNotes = notes?.trim()?.takeIf { it.isNotBlank() }

        val subjectId = getOrCreateSubject(cleanName, cleanFaculty, cleanRoom)

        if (editingClassId != null) {
            val primaryDay = daysOfWeek.first()
            timetableDao.update(
                TimetableClassEntity(
                    id = editingClassId,
                    subjectId = subjectId,
                    dayOfWeek = primaryDay,
                    startMinutesOfDay = startMinutesOfDay,
                    endMinutesOfDay = endMinutesOfDay,
                    roomOverride = cleanRoom,
                    facultyOverride = cleanFaculty,
                    reminderOffsetMinutes = reminderOffsetMinutes,
                    enabled = enabled,
                    notes = cleanNotes
                )
            )
            val extraIds = daysOfWeek.drop(1).distinct().map { day ->
                timetableDao.insert(
                    TimetableClassEntity(
                        subjectId = subjectId,
                        dayOfWeek = day,
                        startMinutesOfDay = startMinutesOfDay,
                        endMinutesOfDay = endMinutesOfDay,
                        roomOverride = cleanRoom,
                        facultyOverride = cleanFaculty,
                        reminderOffsetMinutes = reminderOffsetMinutes,
                        enabled = enabled,
                        notes = cleanNotes
                    )
                )
            }
            listOf(editingClassId) + extraIds
        } else {
            daysOfWeek.distinct().map { day ->
                timetableDao.insert(
                    TimetableClassEntity(
                        subjectId = subjectId,
                        dayOfWeek = day,
                        startMinutesOfDay = startMinutesOfDay,
                        endMinutesOfDay = endMinutesOfDay,
                        roomOverride = cleanRoom,
                        facultyOverride = cleanFaculty,
                        reminderOffsetMinutes = reminderOffsetMinutes,
                        enabled = enabled,
                        notes = cleanNotes
                    )
                )
            }
        }
    }

    suspend fun saveOcrDrafts(
        drafts: List<ParsedOcrClassDraft>,
        defaultReminderOffsetMinutes: Int
    ): List<Long> = database.withTransaction {
        drafts.map { draft ->
            val subjectId = getOrCreateSubject(
                name = draft.subjectName.trim(),
                faculty = draft.faculty?.trim()?.takeIf { it.isNotBlank() },
                room = draft.room?.trim()?.takeIf { it.isNotBlank() }
            )
            timetableDao.insert(
                TimetableClassEntity(
                    subjectId = subjectId,
                    dayOfWeek = draft.dayOfWeek,
                    startMinutesOfDay = draft.startMinutesOfDay,
                    endMinutesOfDay = draft.endMinutesOfDay,
                    roomOverride = draft.room?.trim()?.takeIf { it.isNotBlank() },
                    facultyOverride = draft.faculty?.trim()?.takeIf { it.isNotBlank() },
                    reminderOffsetMinutes = defaultReminderOffsetMinutes,
                    enabled = true
                )
            )
        }
    }

    suspend fun duplicateClass(item: TimetableClassItem): Long = database.withTransaction {
        timetableDao.insert(
            TimetableClassEntity(
                subjectId = item.subjectId,
                dayOfWeek = item.dayOfWeek,
                startMinutesOfDay = item.startMinutesOfDay,
                endMinutesOfDay = item.endMinutesOfDay,
                roomOverride = item.room,
                facultyOverride = item.faculty,
                reminderOffsetMinutes = item.reminderOffsetMinutes,
                enabled = item.enabled,
                notes = item.notes
            )
        )
    }

    suspend fun setClassEnabled(classId: Long, enabled: Boolean) {
        val existing = timetableDao.getByIdWithSubject(classId)?.timetableClass ?: return
        timetableDao.update(existing.copy(enabled = enabled))
    }

    suspend fun deleteClass(classId: Long) {
        timetableDao.deleteById(classId)
    }

    suspend fun updateSubjectTarget(subjectId: Long, targetPercent: Int?) {
        val subject = subjectDao.getById(subjectId) ?: return
        subjectDao.update(subject.copy(attendanceTargetPercent = targetPercent?.coerceIn(1, 100)))
    }

    /**
     * Ensures a PENDING record exists for this class occurrence if none has been recorded yet.
     */
    suspend fun ensurePendingAttendanceRecord(
        timetableClassId: Long,
        occurrenceDate: String
    ) {
        val existing = attendanceDao.getByClassAndDate(timetableClassId, occurrenceDate)
        if (existing != null) return
        val classItem = getTimetableClassById(timetableClassId) ?: return
        attendanceDao.insertIgnore(
            AttendanceRecordEntity(
                timetableClassId = timetableClassId,
                subjectId = classItem.subjectId,
                subjectNameSnapshot = classItem.subjectName,
                timeRangeSnapshot = TimeFormatters.formatTimeRange(
                    classItem.startMinutesOfDay,
                    classItem.endMinutesOfDay
                ),
                occurrenceDate = occurrenceDate,
                status = AttendanceStatus.PENDING,
                respondedAtEpochMillis = null,
                manuallyEdited = false
            )
        )
    }

    suspend fun isAttendancePending(
        timetableClassId: Long,
        occurrenceDate: String
    ): Boolean {
        val existing = attendanceDao.getByClassAndDate(timetableClassId, occurrenceDate)
        return existing == null || existing.status == AttendanceStatus.PENDING
    }

    /**
     * Idempotently records attendance from a reminder prompt or notification action.
     * Repeated taps update the existing record for (timetableClassId, occurrenceDate) without duplicates.
     */
    suspend fun recordPromptAttendance(
        timetableClassId: Long,
        occurrenceDate: String,
        status: AttendanceStatus
    ) = database.withTransaction {
        val now = System.currentTimeMillis()
        val existing = attendanceDao.getByClassAndDate(timetableClassId, occurrenceDate)
        if (existing != null) {
            attendanceDao.updateStatus(
                id = existing.id,
                status = status,
                respondedAt = if (status == AttendanceStatus.PENDING) existing.respondedAtEpochMillis else now,
                manuallyEdited = existing.manuallyEdited
            )
        } else {
            val classItem = getTimetableClassById(timetableClassId)
            val subjectName = classItem?.subjectName ?: "Class"
            val timeRange = classItem?.let {
                TimeFormatters.formatTimeRange(it.startMinutesOfDay, it.endMinutesOfDay)
            } ?: ""
            attendanceDao.insertIgnore(
                AttendanceRecordEntity(
                    timetableClassId = timetableClassId,
                    subjectId = classItem?.subjectId,
                    subjectNameSnapshot = subjectName,
                    timeRangeSnapshot = timeRange,
                    occurrenceDate = occurrenceDate,
                    status = status,
                    respondedAtEpochMillis = if (status == AttendanceStatus.PENDING) null else now,
                    manuallyEdited = false
                )
            )
        }
    }

    suspend fun editAttendanceRecord(recordId: Long, newStatus: AttendanceStatus) {
        attendanceDao.updateStatus(
            id = recordId,
            status = newStatus,
            respondedAt = System.currentTimeMillis(),
            manuallyEdited = true
        )
    }

    suspend fun addManualAttendanceRecord(
        subjectName: String,
        occurrenceDate: String,
        status: AttendanceStatus
    ) = database.withTransaction {
        val cleanName = subjectName.trim().take(120)
        val cleanDate = occurrenceDate.trim().take(32)
        if (cleanName.isBlank() || cleanDate.isBlank()) return@withTransaction
        val subjectId = getOrCreateSubject(cleanName, null, null)
        attendanceDao.insertIgnore(
            AttendanceRecordEntity(
                timetableClassId = null,
                subjectId = subjectId,
                subjectNameSnapshot = cleanName,
                timeRangeSnapshot = "Manual entry",
                occurrenceDate = cleanDate,
                status = status,
                respondedAtEpochMillis = if (status == AttendanceStatus.PENDING) null else System.currentTimeMillis(),
                manuallyEdited = true
            )
        )
    }

    suspend fun exportBackupJson(): String {
        val subjects = subjectDao.getAll()
        val subjectMap = subjects.associateBy { it.id }
        val classes = timetableDao.getAllWithSubject()
        val records = attendanceDao.getAll()

        val backup = BellSyncBackup(
            exportedAtEpochMillis = System.currentTimeMillis(),
            subjects = subjects.map {
                BackupSubject(
                    name = it.name,
                    facultyName = it.facultyName,
                    room = it.room,
                    attendanceTargetPercent = it.attendanceTargetPercent
                )
            },
            classes = classes.map { row ->
                BackupTimetableClass(
                    subjectName = row.subject.name,
                    dayOfWeek = row.timetableClass.dayOfWeek,
                    startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                    endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                    roomOverride = row.timetableClass.roomOverride,
                    facultyOverride = row.timetableClass.facultyOverride,
                    reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                    enabled = row.timetableClass.enabled,
                    notes = row.timetableClass.notes
                )
            },
            attendanceRecords = records.map { rec ->
                BackupAttendanceRecord(
                    subjectName = rec.subjectId?.let { subjectMap[it]?.name } ?: rec.subjectNameSnapshot,
                    timeRangeSnapshot = rec.timeRangeSnapshot,
                    occurrenceDate = rec.occurrenceDate,
                    status = rec.status.name,
                    respondedAtEpochMillis = rec.respondedAtEpochMillis,
                    manuallyEdited = rec.manuallyEdited
                )
            }
        )
        return json.encodeToString(backup)
    }

    suspend fun exportTimetableOnlyJson(): String {
        val subjects = subjectDao.getAll()
        val classes = timetableDao.getAllWithSubject()

        val backup = BellSyncBackup(
            exportedAtEpochMillis = System.currentTimeMillis(),
            subjects = subjects.map {
                BackupSubject(
                    name = it.name,
                    facultyName = it.facultyName,
                    room = it.room,
                    attendanceTargetPercent = it.attendanceTargetPercent
                )
            },
            classes = classes.map { row ->
                BackupTimetableClass(
                    subjectName = row.subject.name,
                    dayOfWeek = row.timetableClass.dayOfWeek,
                    startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                    endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                    roomOverride = row.timetableClass.roomOverride,
                    facultyOverride = row.timetableClass.facultyOverride,
                    reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                    enabled = row.timetableClass.enabled,
                    notes = row.timetableClass.notes
                )
            },
            attendanceRecords = emptyList()
        )
        return json.encodeToString(backup)
    }

    suspend fun exportTimetableCsv(): String {
        val classes = timetableDao.getAllWithSubject().map { row ->
            TimetableClassItem(
                id = row.timetableClass.id,
                subjectId = row.subject.id,
                subjectName = row.subject.name,
                dayOfWeek = row.timetableClass.dayOfWeek,
                startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                room = row.timetableClass.roomOverride ?: row.subject.room,
                faculty = row.timetableClass.facultyOverride ?: row.subject.facultyName,
                reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                enabled = row.timetableClass.enabled,
                notes = row.timetableClass.notes
            )
        }
        return io.github.bellsync.app.domain.timetable.TimetableCsvParser.export(classes)
    }

    suspend fun exportExcelWorkbook(defaultTargetPercent: Int): ByteArray {
        val classes = timetableDao.getAllWithSubject().map { row ->
            TimetableClassItem(
                id = row.timetableClass.id,
                subjectId = row.subject.id,
                subjectName = row.subject.name,
                dayOfWeek = row.timetableClass.dayOfWeek,
                startMinutesOfDay = row.timetableClass.startMinutesOfDay,
                endMinutesOfDay = row.timetableClass.endMinutesOfDay,
                room = row.timetableClass.roomOverride ?: row.subject.room,
                faculty = row.timetableClass.facultyOverride ?: row.subject.facultyName,
                reminderOffsetMinutes = row.timetableClass.reminderOffsetMinutes,
                enabled = row.timetableClass.enabled,
                notes = row.timetableClass.notes
            )
        }
        val records = attendanceDao.getAll().map { it.toDomain() }
        val sheets = io.github.bellsync.app.domain.timetable.SpreadsheetImportParser.buildExportSheets(
            classes = classes,
            attendanceRecords = records,
            defaultTargetPercent = defaultTargetPercent
        )
        return io.github.bellsync.app.data.backup.XlsxWorkbookWriter.write(sheets)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = runCatching {
        val backup = json.decodeFromString<BellSyncBackup>(rawJson)
        val summary = importClassesDeduplicated(backup.classes, backup.subjects)
        importAttendanceDeduplicated(backup.attendanceRecords, backup.subjects)
        summary.added
    }

    suspend fun importFileBytes(
        bytes: ByteArray,
        defaultOffsetMinutes: Int = -5
    ): Result<TimetableImportResult> = runCatching {
        if (bytes.isEmpty()) error("File is empty")
        if (io.github.bellsync.app.data.backup.XlsxWorkbookReader.isXlsxHeader(bytes)) {
            val workbook = io.github.bellsync.app.data.backup.XlsxWorkbookReader.read(bytes)
            val parsed = io.github.bellsync.app.domain.timetable.SpreadsheetImportParser.parseWorkbook(
                workbook = workbook,
                defaultOffsetMinutes = defaultOffsetMinutes
            )
            if (parsed.classes.isEmpty() && parsed.attendanceRecords.isEmpty()) {
                error("No timetable or attendance rows found in Excel file. Use headers like Subject, Day, Start, End or Subject, Date, Status or Subject, Attended, Total.")
            }
            val classSummary = if (parsed.classes.isNotEmpty()) {
                importClassesDeduplicated(parsed.classes, parsed.subjects)
            } else {
                TimetableImportResult(0, 0)
            }
            val (attAdded, attDup) = if (parsed.attendanceRecords.isNotEmpty()) {
                importAttendanceDeduplicated(parsed.attendanceRecords, parsed.subjects)
            } else {
                0 to 0
            }
            classSummary.copy(
                skippedInvalid = classSummary.skippedInvalid + parsed.skippedRows,
                attendanceAdded = attAdded,
                attendanceDuplicates = attDup,
                detectedFormat = "Excel"
            )
        } else {
            val text = bytes.toString(Charsets.UTF_8)
            importTimetableAuto(text, defaultOffsetMinutes).getOrThrow()
        }
    }

    suspend fun importTimetableAuto(
        rawText: String,
        defaultOffsetMinutes: Int = -5
    ): Result<TimetableImportResult> = runCatching {
        val trimmed = rawText.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) error("File is empty")
        if (trimmed.startsWith("{")) {
            if (trimmed.contains("\"days_schedule\"")) {
                val schedule = json.decodeFromString<DaysScheduleTimetable>(trimmed)
                val converted = DaysScheduleConverter.convert(schedule, defaultOffsetMinutes)
                if (converted.classes.isEmpty()) {
                    error("No class entries found in days_schedule")
                }
                val summary = importClassesDeduplicated(converted.classes)
                summary.copy(
                    skippedInvalid = converted.skippedInvalidSlots,
                    detectedFormat = "JSON"
                )
            } else {
                val backup = json.decodeFromString<BellSyncBackup>(trimmed)
                val summary = importClassesDeduplicated(backup.classes, backup.subjects)
                val (attAdded, attDup) = if (backup.attendanceRecords.isNotEmpty()) {
                    importAttendanceDeduplicated(backup.attendanceRecords, backup.subjects)
                } else {
                    0 to 0
                }
                summary.copy(
                    attendanceAdded = attAdded,
                    attendanceDuplicates = attDup,
                    detectedFormat = "JSON"
                )
            }
        } else {
            val parsed = io.github.bellsync.app.domain.timetable.SpreadsheetImportParser.parseCsv(
                rawCsv = trimmed,
                defaultOffsetMinutes = defaultOffsetMinutes
            )
            if (parsed.classes.isEmpty() && parsed.attendanceRecords.isEmpty()) {
                error("No valid rows found. Expected timetable (Subject,Day,Start,End) or attendance (Subject,Date,Status or Subject,Attended,Total).")
            }
            val classSummary = if (parsed.classes.isNotEmpty()) {
                importClassesDeduplicated(parsed.classes, parsed.subjects)
            } else {
                TimetableImportResult(0, 0)
            }
            val (attAdded, attDup) = if (parsed.attendanceRecords.isNotEmpty()) {
                importAttendanceDeduplicated(parsed.attendanceRecords, parsed.subjects)
            } else {
                0 to 0
            }
            classSummary.copy(
                skippedInvalid = classSummary.skippedInvalid + parsed.skippedRows,
                attendanceAdded = attAdded,
                attendanceDuplicates = attDup,
                detectedFormat = "CSV"
            )
        }
    }

    private suspend fun importAttendanceDeduplicated(
        records: List<BackupAttendanceRecord>,
        subjects: List<BackupSubject> = emptyList()
    ): Pair<Int, Int> = database.withTransaction {
        val subjectIdByName = subjectDao.getAll().associate { it.name.trim().lowercase() to it.id }.toMutableMap()
        for (s in subjects) {
            val clean = s.name.trim().take(120)
            if (clean.isBlank()) continue
            val key = clean.lowercase()
            if (key !in subjectIdByName) {
                subjectIdByName[key] = getOrCreateSubject(
                    clean,
                    s.facultyName?.trim()?.take(100)?.takeIf { it.isNotBlank() },
                    s.room?.trim()?.take(60)?.takeIf { it.isNotBlank() },
                    s.attendanceTargetPercent?.coerceIn(1, 100)
                )
            } else if (s.attendanceTargetPercent != null) {
                val existing = subjectDao.getById(subjectIdByName[key]!!)
                if (existing != null && existing.attendanceTargetPercent == null) {
                    subjectDao.update(existing.copy(attendanceTargetPercent = s.attendanceTargetPercent.coerceIn(1, 100)))
                }
            }
        }

        data class AttendanceKey(val subject: String, val date: String, val timeRange: String)
        val existingKeys = attendanceDao.getAll().map { rec ->
            AttendanceKey(
                subject = rec.subjectNameSnapshot.trim().lowercase(),
                date = rec.occurrenceDate.trim(),
                timeRange = rec.timeRangeSnapshot.trim().lowercase()
            )
        }.toMutableSet()

        var added = 0
        var skippedDup = 0
        for (r in records.take(1000)) {
            val cleanSubject = r.subjectName.trim().take(120)
            val cleanDate = r.occurrenceDate.trim().take(32)
            val cleanTime = r.timeRangeSnapshot.trim().take(60)
            if (cleanSubject.isBlank() || cleanDate.isBlank()) continue

            val key = AttendanceKey(cleanSubject.lowercase(), cleanDate, cleanTime.lowercase())
            if (key in existingKeys) {
                skippedDup++
                continue
            }
            existingKeys += key

            val subjectId = subjectIdByName[cleanSubject.lowercase()]
                ?: getOrCreateSubject(cleanSubject, null, null).also {
                    subjectIdByName[cleanSubject.lowercase()] = it
                }
            val status = runCatching { AttendanceStatus.valueOf(r.status) }
                .getOrDefault(AttendanceStatus.PENDING)
            attendanceDao.insertIgnore(
                AttendanceRecordEntity(
                    timetableClassId = null,
                    subjectId = subjectId,
                    subjectNameSnapshot = cleanSubject,
                    timeRangeSnapshot = cleanTime,
                    occurrenceDate = cleanDate,
                    status = status,
                    respondedAtEpochMillis = r.respondedAtEpochMillis,
                    manuallyEdited = r.manuallyEdited
                )
            )
            added++
        }
        added to skippedDup
    }

    suspend fun importClassesDeduplicated(
        classes: List<BackupTimetableClass>,
        subjects: List<BackupSubject> = emptyList()
    ): TimetableImportResult = database.withTransaction {
        val subjectIdByName = subjectDao.getAll().associate { it.name.lowercase() to it.id }.toMutableMap()
        for (s in subjects) {
            val key = s.name.lowercase()
            if (key !in subjectIdByName) {
                subjectIdByName[key] = getOrCreateSubject(
                    s.name,
                    s.facultyName,
                    s.room,
                    s.attendanceTargetPercent
                )
            }
        }

        data class SlotKey(val subject: String, val day: Int, val start: Int, val end: Int)
        val existingKeys = timetableDao.getAllWithSubject().map { row ->
            SlotKey(
                subject = row.subject.name.trim().lowercase(),
                day = row.timetableClass.dayOfWeek,
                start = row.timetableClass.startMinutesOfDay,
                end = row.timetableClass.endMinutesOfDay
            )
        }.toMutableSet()

        var added = 0
        var skippedDup = 0
        var skippedInvalid = 0
        for (c in classes.take(500)) {
            val cleanName = c.subjectName.trim().take(120)
            if (cleanName.isBlank() ||
                c.startMinutesOfDay !in 0..1439 ||
                c.endMinutesOfDay !in 1..1439 ||
                c.startMinutesOfDay >= c.endMinutesOfDay
            ) {
                skippedInvalid++
                continue
            }
            val day = c.dayOfWeek.coerceIn(1, 7)
            val key = SlotKey(cleanName.lowercase(), day, c.startMinutesOfDay, c.endMinutesOfDay)
            if (key in existingKeys) {
                skippedDup++
                continue
            }
            existingKeys += key
            val cleanRoom = c.roomOverride?.trim()?.take(60)?.takeIf { it.isNotBlank() }
            val cleanFaculty = c.facultyOverride?.trim()?.take(100)?.takeIf { it.isNotBlank() }
            val cleanNotes = c.notes?.trim()?.take(500)?.takeIf { it.isNotBlank() }
            val subjectId = subjectIdByName[key.subject]
                ?: getOrCreateSubject(cleanName, cleanFaculty, cleanRoom).also {
                    subjectIdByName[key.subject] = it
                }
            timetableDao.insert(
                TimetableClassEntity(
                    subjectId = subjectId,
                    dayOfWeek = day,
                    startMinutesOfDay = c.startMinutesOfDay,
                    endMinutesOfDay = c.endMinutesOfDay,
                    roomOverride = cleanRoom,
                    facultyOverride = cleanFaculty,
                    reminderOffsetMinutes = c.reminderOffsetMinutes.coerceIn(-60, 60),
                    enabled = c.enabled,
                    notes = cleanNotes
                )
            )
            added++
        }
        TimetableImportResult(
            added = added,
            skippedDuplicates = skippedDup,
            skippedInvalid = skippedInvalid
        )
    }

    suspend fun deleteAllData() {
        database.withTransaction {
            attendanceDao.deleteAll()
            timetableDao.deleteAll()
            subjectDao.deleteAll()
        }
    }

    private suspend fun getOrCreateSubject(
        name: String,
        faculty: String?,
        room: String?,
        targetPercent: Int? = null
    ): Long {
        val existing = subjectDao.getByNameIgnoreCase(name)
        if (existing != null) return existing.id
        val insertedId = subjectDao.insert(
            SubjectEntity(
                name = name,
                facultyName = faculty,
                room = room,
                attendanceTargetPercent = targetPercent
            )
        )
        return if (insertedId != -1L) {
            insertedId
        } else {
            subjectDao.getByNameIgnoreCase(name)!!.id
        }
    }

    private fun AttendanceRecordEntity.toDomain(): AttendanceRecordItem =
        AttendanceRecordItem(
            id = id,
            timetableClassId = timetableClassId,
            subjectId = subjectId,
            subjectName = subjectNameSnapshot,
            timeRange = timeRangeSnapshot,
            occurrenceDate = occurrenceDate,
            status = status,
            respondedAtEpochMillis = respondedAtEpochMillis,
            manuallyEdited = manuallyEdited
        )
}
