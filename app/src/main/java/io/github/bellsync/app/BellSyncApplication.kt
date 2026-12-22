package io.github.bellsync.app

import android.app.Application
import io.github.bellsync.app.data.local.database.BellSyncDatabase
import io.github.bellsync.app.data.preferences.AppPreferences
import io.github.bellsync.app.data.repository.BellSyncRepository
import io.github.bellsync.app.platform.alarm.AlarmScheduler
import io.github.bellsync.app.platform.notification.NotificationHelper

class AppContainer(application: Application) {
    val database: BellSyncDatabase by lazy { BellSyncDatabase.getInstance(application) }
    val preferences: AppPreferences by lazy { AppPreferences(application) }
    val repository: BellSyncRepository by lazy { BellSyncRepository(database) }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(application) }
    val alarmScheduler: AlarmScheduler by lazy {
        AlarmScheduler(application, repository, preferences)
    }

    @Volatile
    var isMainActivityResumed: Boolean = false
}

class BellSyncApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureSilentChannel()
    }
}
