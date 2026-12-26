package io.github.bellsync.app

import android.app.Application
import io.github.bellsync.app.data.local.database.BellSyncDatabase
import io.github.bellsync.app.data.preferences.AppPreferences
import io.github.bellsync.app.data.repository.BellSyncRepository
import io.github.bellsync.app.platform.alarm.AlarmScheduler
import io.github.bellsync.app.platform.notification.NotificationHelper
import io.github.bellsync.app.widget.AttendanceWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureSilentChannel()

        // Automatically keep the home-screen attendance widget synced with attendance & target changes.
        // Watches only targetAttendancePercent (not theme/update/holiday flags) and debounces bursty imports.
        appScope.launch {
            combine(
                container.repository.observeTimetableClasses(),
                container.repository.observeAttendanceRecords(),
                container.preferences.preferencesFlow.map { it.targetAttendancePercent }.distinctUntilChanged()
            ) { _, _, _ -> Unit }
                .debounce(300L)
                .collect {
                    AttendanceWidgetProvider.refreshAll(this@BellSyncApplication)
                }
        }
    }
}
