package io.github.bellsync.app.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import io.github.bellsync.app.R
import io.github.bellsync.app.data.local.database.BellSyncDatabase
import io.github.bellsync.app.data.preferences.AppPreferences
import io.github.bellsync.app.domain.attendance.AttendanceCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

class AttendanceWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        AttendanceRemoteViewsFactory(applicationContext)
}

private data class WidgetSubjectRow(
    val subjectName: String,
    val present: Int,
    val conducted: Int,
    val percentage: Double?,
    val targetPercent: Int,
    val hint: String
)

private class AttendanceRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<WidgetSubjectRow> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        runBlocking {
            val db = BellSyncDatabase.getInstance(context)
            val prefs = AppPreferences(context).preferencesFlow.first()
            val subjects = db.subjectDao().getAll()
            val records = db.attendanceDao().getAll()

            rows = subjects.map { subject ->
                val subjectRecords = records.filter { it.subjectId == subject.id }
                val counts = AttendanceCalculator.calculateCountsFromEntities(subjectRecords)
                val target = subject.attendanceTargetPercent ?: prefs.targetAttendancePercent
                val projection = AttendanceCalculator.calculateProjection(
                    present = counts.present,
                    conducted = counts.conducted,
                    targetPercent = target
                )
                val hint = when {
                    counts.conducted == 0 -> "No classes yet"
                    projection.isAboveOrAtTarget == true -> "Can miss ${projection.classesSafeToMiss}"
                    else -> "Attend next ${projection.classesNeededToReachTarget}"
                }
                WidgetSubjectRow(
                    subjectName = subject.name,
                    present = counts.present,
                    conducted = counts.conducted,
                    percentage = counts.percentage,
                    targetPercent = target,
                    hint = hint
                )
            }.sortedBy { it.subjectName.lowercase() }
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val row = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_attendance_item)
        val rv = RemoteViews(context.packageName, R.layout.widget_attendance_item)
        val pctInt = row.percentage?.roundToInt()
        val isOk = row.percentage == null || row.percentage >= row.targetPercent

        rv.setTextViewText(R.id.widget_item_subject, row.subjectName)
        rv.setTextViewText(R.id.widget_item_percent, pctInt?.let { "$it%" } ?: "—")
        rv.setTextViewText(R.id.widget_item_ratio, "${row.present}/${row.conducted} attended")
        rv.setTextViewText(R.id.widget_item_hint, row.hint)

        val percentColor = ContextCompat.getColor(
            context,
            when {
                row.percentage == null -> R.color.widget_text_secondary
                isOk -> R.color.widget_ok
                else -> R.color.widget_low
            }
        )
        rv.setTextColor(R.id.widget_item_percent, percentColor)
        rv.setTextColor(R.id.widget_item_hint, percentColor)

        if (isOk) {
            rv.setViewVisibility(R.id.widget_item_progress_ok, View.VISIBLE)
            rv.setViewVisibility(R.id.widget_item_progress_low, View.GONE)
            rv.setProgressBar(R.id.widget_item_progress_ok, 100, pctInt ?: 0, false)
        } else {
            rv.setViewVisibility(R.id.widget_item_progress_ok, View.GONE)
            rv.setViewVisibility(R.id.widget_item_progress_low, View.VISIBLE)
            rv.setProgressBar(R.id.widget_item_progress_low, 100, pctInt ?: 0, false)
        }

        // Fill-in intent for opening the app on row tap (uses immutable template on provider).
        rv.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}
