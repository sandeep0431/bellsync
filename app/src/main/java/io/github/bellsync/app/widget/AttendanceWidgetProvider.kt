package io.github.bellsync.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.bellsync.app.MainActivity
import io.github.bellsync.app.R
import io.github.bellsync.app.data.local.database.BellSyncDatabase
import io.github.bellsync.app.data.preferences.AppPreferences
import io.github.bellsync.app.domain.attendance.AttendanceCalculator
import io.github.bellsync.app.ui.navigation.BellSyncRoutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class AttendanceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, AttendanceWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            @Suppress("DEPRECATION")
            appWidgetManager.notifyAppWidgetViewDataChanged(ids, R.id.widget_subject_list)

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    updateWidgets(context, appWidgetManager, ids)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "io.github.bellsync.app.widget.ACTION_REFRESH"
        const val EXTRA_OPEN_ROUTE = "extra_open_route"

        fun refreshAll(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, AttendanceWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            @Suppress("DEPRECATION")
            appWidgetManager.notifyAppWidgetViewDataChanged(ids, R.id.widget_subject_list)
            CoroutineScope(Dispatchers.IO).launch {
                updateWidgets(context, appWidgetManager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val db = BellSyncDatabase.getInstance(context)
            val prefs = AppPreferences(context).preferencesFlow.first()
            val records = db.attendanceDao().getAll()
            val overall = AttendanceCalculator.calculateCountsFromEntities(records)
            val pctInt = overall.percentage?.roundToInt()

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ROUTE, BellSyncRoutes.ATTENDANCE)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                7001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val refreshIntent = Intent(context, AttendanceWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                7002,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val rv = RemoteViews(context.packageName, R.layout.widget_attendance)
                rv.setTextViewText(
                    R.id.widget_overall_summary,
                    pctInt?.let { "Overall: $it%" } ?: "Overall: —"
                )
                rv.setTextColor(
                    R.id.widget_overall_summary,
                    ContextCompat.getColor(
                        context,
                        when {
                            overall.percentage == null -> R.color.widget_text_primary
                            overall.percentage >= prefs.targetAttendancePercent -> R.color.widget_ok
                            else -> R.color.widget_low
                        }
                    )
                )
                rv.setTextViewText(
                    R.id.widget_target_label,
                    "${overall.present}/${overall.conducted} attended • Target ${prefs.targetAttendancePercent}%"
                )

                val serviceIntent = Intent(context, AttendanceWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                @Suppress("DEPRECATION")
                rv.setRemoteAdapter(R.id.widget_subject_list, serviceIntent)
                rv.setEmptyView(R.id.widget_subject_list, R.id.widget_empty_view)

                rv.setOnClickPendingIntent(R.id.widget_header, openPendingIntent)
                rv.setOnClickPendingIntent(R.id.widget_empty_view, openPendingIntent)
                rv.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPendingIntent)
                rv.setPendingIntentTemplate(R.id.widget_subject_list, openPendingIntent)

                appWidgetManager.updateAppWidget(widgetId, rv)
            }
        }
    }
}
