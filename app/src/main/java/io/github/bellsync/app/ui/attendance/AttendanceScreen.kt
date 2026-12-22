package io.github.bellsync.app.ui.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.domain.attendance.AttendanceCounts
import io.github.bellsync.app.domain.model.SubjectSummary
import io.github.bellsync.app.ui.components.AttendanceSummary
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.EmptyState
import io.github.bellsync.app.ui.theme.BellSyncDimens
import java.util.Locale

@Composable
fun AttendanceScreen(
    overallCounts: AttendanceCounts,
    targetPercent: Int,
    subjectSummaries: List<SubjectSummary>,
    onOpenSubject: (Long) -> Unit,
    onOpenHistory: () -> Unit
) {
    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = "Attendance",
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Attendance history"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = BellSyncDimens.ScreenHorizontalPadding,
                vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                AttendanceSummary(
                    presentCount = overallCounts.present,
                    absentCount = overallCounts.absent,
                    percentage = overallCounts.percentage,
                    targetPercent = targetPercent
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subjects",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (subjectSummaries.isNotEmpty()) {
                        Text(
                            text = "${subjectSummaries.size} total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (subjectSummaries.isEmpty()) {
                item {
                    EmptyState(
                        title = "No subjects yet",
                        description = "Add classes to your timetable to track subject-wise attendance."
                    )
                }
            } else {
                items(subjectSummaries, key = { it.subjectId }) { summary ->
                    SubjectSummaryCard(
                        summary = summary,
                        onClick = { onOpenSubject(summary.subjectId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectSummaryCard(
    summary: SubjectSummary,
    onClick: () -> Unit
) {
    val percentText = summary.percentage?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = summary.subjectName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (summary.conductedCount == 0) {
                            "No records yet"
                        } else {
                            "${summary.presentCount}/${summary.conductedCount} attended • Target ${summary.targetPercent}%"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (summary.percentage != null) {
                LinearProgressIndicator(
                    progress = { (summary.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = summary.projection.explanation,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
