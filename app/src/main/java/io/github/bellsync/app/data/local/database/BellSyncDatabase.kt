package io.github.bellsync.app.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import io.github.bellsync.app.data.local.dao.AttendanceDao
import io.github.bellsync.app.data.local.dao.SubjectDao
import io.github.bellsync.app.data.local.dao.TimetableDao
import io.github.bellsync.app.data.local.entity.AttendanceRecordEntity
import io.github.bellsync.app.data.local.entity.SubjectEntity
import io.github.bellsync.app.data.local.entity.TimetableClassEntity

@Database(
    entities = [
        SubjectEntity::class,
        TimetableClassEntity::class,
        AttendanceRecordEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class BellSyncDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun timetableDao(): TimetableDao
    abstract fun attendanceDao(): AttendanceDao

    companion object {
        @Volatile
        private var INSTANCE: BellSyncDatabase? = null

        fun getInstance(context: Context): BellSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BellSyncDatabase::class.java,
                    "bellsync.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
