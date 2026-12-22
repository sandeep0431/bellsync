package io.github.bellsync.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.bellsync.app.data.local.entity.AttendanceRecordEntity
import io.github.bellsync.app.data.local.entity.AttendanceStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance_records ORDER BY occurrenceDate DESC, id DESC")
    fun observeAll(): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records ORDER BY occurrenceDate DESC, id DESC")
    suspend fun getAll(): List<AttendanceRecordEntity>

    @Query("SELECT * FROM attendance_records WHERE subjectId = :subjectId ORDER BY occurrenceDate DESC, id DESC")
    fun observeBySubject(subjectId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE timetableClassId = :timetableClassId AND occurrenceDate = :occurrenceDate LIMIT 1")
    suspend fun getByClassAndDate(timetableClassId: Long, occurrenceDate: String): AttendanceRecordEntity?

    @Query("SELECT * FROM attendance_records WHERE id = :id")
    suspend fun getById(id: Long): AttendanceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(record: AttendanceRecordEntity): Long

    @Update
    suspend fun update(record: AttendanceRecordEntity)

    @Query("UPDATE attendance_records SET status = :status, respondedAtEpochMillis = :respondedAt, manuallyEdited = :manuallyEdited WHERE id = :id")
    suspend fun updateStatus(
        id: Long,
        status: AttendanceStatus,
        respondedAt: Long?,
        manuallyEdited: Boolean
    )

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM attendance_records")
    suspend fun deleteAll()
}
