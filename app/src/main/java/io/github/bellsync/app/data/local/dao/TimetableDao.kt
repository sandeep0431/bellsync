package io.github.bellsync.app.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Update
import io.github.bellsync.app.data.local.entity.SubjectEntity
import io.github.bellsync.app.data.local.entity.TimetableClassEntity
import kotlinx.coroutines.flow.Flow

data class TimetableClassWithSubject(
    @Embedded val timetableClass: TimetableClassEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: SubjectEntity
)

@Dao
interface TimetableDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM timetable_classes ORDER BY dayOfWeek ASC, startMinutesOfDay ASC")
    fun observeAllWithSubject(): Flow<List<TimetableClassWithSubject>>

    @androidx.room.Transaction
    @Query("SELECT * FROM timetable_classes WHERE enabled = 1 ORDER BY dayOfWeek ASC, startMinutesOfDay ASC")
    suspend fun getEnabledWithSubject(): List<TimetableClassWithSubject>

    @androidx.room.Transaction
    @Query("SELECT * FROM timetable_classes ORDER BY dayOfWeek ASC, startMinutesOfDay ASC")
    suspend fun getAllWithSubject(): List<TimetableClassWithSubject>

    @androidx.room.Transaction
    @Query("SELECT * FROM timetable_classes WHERE id = :id")
    suspend fun getByIdWithSubject(id: Long): TimetableClassWithSubject?

    @Query("SELECT * FROM timetable_classes WHERE dayOfWeek = :dayOfWeek ORDER BY startMinutesOfDay ASC")
    suspend fun getByDay(dayOfWeek: Int): List<TimetableClassEntity>

    @Insert
    suspend fun insert(timetableClass: TimetableClassEntity): Long

    @Update
    suspend fun update(timetableClass: TimetableClassEntity)

    @Query("DELETE FROM timetable_classes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM timetable_classes")
    suspend fun deleteAll()
}
