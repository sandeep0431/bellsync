package io.github.bellsync.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bellsync_preferences")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val silentMode: Boolean = true,
    val defaultReminderOffsetMinutes: Int = -5,
    val fullScreenPromptEnabled: Boolean = true,
    val targetAttendancePercent: Int = 75,
    val onboardingCompleted: Boolean = false,
    val holidayDates: Set<String> = emptySet(),
    val lastHolidayPromptDate: String? = null,
    val lastUpdateCheckEpochMillis: Long = 0L,
    val dismissedUpdateVersion: String? = null
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val SILENT_MODE = booleanPreferencesKey("silent_mode")
        val DEFAULT_REMINDER_OFFSET = intPreferencesKey("default_reminder_offset")
        val FULL_SCREEN_PROMPT_ENABLED = booleanPreferencesKey("full_screen_prompt_enabled")
        val TARGET_ATTENDANCE_PERCENT = intPreferencesKey("target_attendance_percent")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val HOLIDAY_DATES = stringSetPreferencesKey("holiday_dates")
        val LAST_HOLIDAY_PROMPT_DATE = stringPreferencesKey("last_holiday_prompt_date")
        val LAST_UPDATE_CHECK_EPOCH = longPreferencesKey("last_update_check_epoch")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            silentMode = prefs[Keys.SILENT_MODE] ?: true,
            defaultReminderOffsetMinutes = prefs[Keys.DEFAULT_REMINDER_OFFSET] ?: -5,
            fullScreenPromptEnabled = prefs[Keys.FULL_SCREEN_PROMPT_ENABLED] ?: true,
            targetAttendancePercent = (prefs[Keys.TARGET_ATTENDANCE_PERCENT] ?: 75).coerceIn(1, 100),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            holidayDates = prefs[Keys.HOLIDAY_DATES] ?: emptySet(),
            lastHolidayPromptDate = prefs[Keys.LAST_HOLIDAY_PROMPT_DATE],
            lastUpdateCheckEpochMillis = prefs[Keys.LAST_UPDATE_CHECK_EPOCH] ?: 0L,
            dismissedUpdateVersion = prefs[Keys.DISMISSED_UPDATE_VERSION]
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setSilentMode(silent: Boolean) {
        context.dataStore.edit { it[Keys.SILENT_MODE] = silent }
    }

    suspend fun setDefaultReminderOffset(minutes: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_REMINDER_OFFSET] = minutes.coerceIn(-60, 60) }
    }

    suspend fun setFullScreenPromptEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FULL_SCREEN_PROMPT_ENABLED] = enabled }
    }

    suspend fun setTargetAttendancePercent(percent: Int) {
        context.dataStore.edit { it[Keys.TARGET_ATTENDANCE_PERCENT] = percent.coerceIn(1, 100) }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setHolidayForDate(isoDate: String, isHoliday: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.HOLIDAY_DATES] ?: emptySet()
            prefs[Keys.HOLIDAY_DATES] = if (isHoliday) current + isoDate else current - isoDate
            prefs[Keys.LAST_HOLIDAY_PROMPT_DATE] = isoDate
        }
    }

    suspend fun markHolidayPromptAnswered(isoDate: String) {
        context.dataStore.edit { it[Keys.LAST_HOLIDAY_PROMPT_DATE] = isoDate }
    }

    suspend fun setLastUpdateCheckEpochMillis(epochMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_UPDATE_CHECK_EPOCH] = epochMillis }
    }

    suspend fun setDismissedUpdateVersion(version: String?) {
        context.dataStore.edit { prefs ->
            if (version == null) prefs.remove(Keys.DISMISSED_UPDATE_VERSION)
            else prefs[Keys.DISMISSED_UPDATE_VERSION] = version
        }
    }

    suspend fun resetAll() {
        context.dataStore.edit { it.clear() }
    }
}
