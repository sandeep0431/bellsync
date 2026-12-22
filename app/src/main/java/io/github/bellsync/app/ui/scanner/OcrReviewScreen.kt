package io.github.bellsync.app.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.domain.ocr.ParsedOcrClassDraft
import io.github.bellsync.app.domain.timetable.TimeFormatters
import io.github.bellsync.app.ui.OcrUiState
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.components.PrimaryButton
import io.github.bellsync.app.ui.theme.BellSyncDimens
import java.util.UUID

@Composable
fun OcrReviewScreen(
    ocrState: OcrUiState,
    onUpdateDraft: (ParsedOcrClassDraft) -> Unit,
    onAddDraft: (ParsedOcrClassDraft) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onConfirm: () -> Unit,
    onScanAgain: () -> Unit,
    onNavigateBack: () -> Unit
) {
    var editingDraft by remember { mutableStateOf<ParsedOcrClassDraft?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = "Review timetable",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = {
                            isCreatingNew = true
                            editingDraft = ParsedOcrClassDraft(
                                tempId = "manual_${UUID.randomUUID()}",
                                subjectName = "",
                                dayOfWeek = 1,
                                startMinutesOfDay = 9 * 60,
                                endMinutesOfDay = 10 * 60,
                                needsReview = false
                            )
                        }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add missing class")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = BellSyncDimens.ScreenHorizontalPadding, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrimaryButton(
                        text = "Confirm timetable (${ocrState.drafts.size})",
                        enabled = ocrState.drafts.isNotEmpty(),
                        onClick = onConfirm
                    )
                    OutlinedButton(
                        onClick = onScanAgain,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text("Scan again", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "Review extracted classes before saving. Nothing is added to your timetable until you tap Confirm.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (ocrState.qualityWarnings.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Image quality warnings",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ocrState.qualityWarnings.forEach { w ->
                                Text(
                                    text = "• $w",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            items(ocrState.drafts, key = { it.tempId }) { draft ->
                OcrDraftRow(
                    draft = draft,
                    onEdit = {
                        isCreatingNew = false
                        editingDraft = draft
                    },
                    onDelete = { onDeleteDraft(draft.tempId) },
                    onAcceptSuggestion = { suggestion ->
                        onUpdateDraft(
                            draft.copy(
                                subjectName = suggestion,
                                suggestedSubject = null,
                                needsReview = draft.isConflict,
                                reviewReason = if (draft.isConflict) draft.reviewReason else null
                            )
                        )
                    },
                    onSplitMerged = {
                        val mid = (draft.startMinutesOfDay + draft.endMinutesOfDay) / 2
                        if (mid > draft.startMinutesOfDay && mid < draft.endMinutesOfDay) {
                            onDeleteDraft(draft.tempId)
                            onAddDraft(
                                draft.copy(
                                    tempId = "${draft.tempId}_a_${UUID.randomUUID().toString().take(4)}",
                                    endMinutesOfDay = mid,
                                    isMergedPeriod = false,
                                    needsReview = false,
                                    reviewReason = null
                                )
                            )
                            onAddDraft(
                                draft.copy(
                                    tempId = "${draft.tempId}_b_${UUID.randomUUID().toString().take(4)}",
                                    startMinutesOfDay = mid,
                                    isMergedPeriod = false,
                                    needsReview = false,
                                    reviewReason = null
                                )
                            )
                        }
                    }
                )
            }

            if (ocrState.unparsedLines.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Unparsed text (${ocrState.unparsedLines.size})",
                                style = MaterialTheme.typography.labelLarge
                            )
                            ocrState.unparsedLines.take(6).forEach { line ->
                                Text(
                                    text = "• $line",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingDraft?.let { draft ->
        EditOcrDraftDialog(
            draft = draft,
            isNew = isCreatingNew,
            onDismiss = { editingDraft = null },
            onSave = { updated ->
                if (isCreatingNew) onAddDraft(updated) else onUpdateDraft(updated)
                editingDraft = null
            }
        )
    }
}

@Composable
private fun OcrDraftRow(
    draft: ParsedOcrClassDraft,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAcceptSuggestion: (String) -> Unit,
    onSplitMerged: () -> Unit
) {
    val statusText = when {
        draft.isConflict -> "Conflict"
        draft.isMergedPeriod -> "Merged period"
        draft.needsReview -> "Needs review"
        else -> "Ready"
    }
    val borderColor = when {
        draft.isConflict -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        draft.needsReview || draft.isMergedPeriod -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.outline
    }
    val canSplit = draft.isMergedPeriod || (draft.endMinutesOfDay - draft.startMinutesOfDay) >= 90

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(width = 1.dp, color = borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            draft.isConflict -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                            draft.needsReview || draft.isMergedPeriod -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                draft.isConflict -> MaterialTheme.colorScheme.error
                                draft.needsReview || draft.isMergedPeriod -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = draft.subjectName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${TimeFormatters.dayShortName(draft.dayOfWeek)} • ${
                            TimeFormatters.formatTimeRange(draft.startMinutesOfDay, draft.endMinutesOfDay)
                        }",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!draft.room.isNullOrBlank()) {
                        Text(
                            text = "Room ${draft.room}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!draft.reviewReason.isNullOrBlank()) {
                        Text(
                            text = draft.reviewReason,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (draft.isConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit ${draft.subjectName}")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove ${draft.subjectName}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (draft.suggestedSubject != null && draft.suggestedSubject != draft.subjectName || canSplit) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (draft.suggestedSubject != null && draft.suggestedSubject != draft.subjectName) {
                        TextButton(onClick = { onAcceptSuggestion(draft.suggestedSubject) }) {
                            Text("Use \"${draft.suggestedSubject}\"")
                        }
                    }
                    if (canSplit) {
                        TextButton(onClick = onSplitMerged) {
                            Text("Split merged period")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditOcrDraftDialog(
    draft: ParsedOcrClassDraft,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ParsedOcrClassDraft) -> Unit
) {
    var subject by remember { mutableStateOf(draft.subjectName) }
    var day by remember { mutableIntStateOf(draft.dayOfWeek) }
    var startHour by remember { mutableStateOf((draft.startMinutesOfDay / 60).toString().padStart(2, '0')) }
    var startMin by remember { mutableStateOf((draft.startMinutesOfDay % 60).toString().padStart(2, '0')) }
    var endHour by remember { mutableStateOf((draft.endMinutesOfDay / 60).toString().padStart(2, '0')) }
    var endMin by remember { mutableStateOf((draft.endMinutesOfDay % 60).toString().padStart(2, '0')) }
    var room by remember { mutableStateOf(draft.room.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add missing class" else "Edit extracted class") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it; error = null },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d ->
                        FilterChip(
                            selected = day == d,
                            onClick = { day = d },
                            label = { Text(TimeFormatters.dayShortName(d)) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Start HH") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startMin,
                        onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("MM") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endHour,
                        onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("End HH") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endMin,
                        onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("MM") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Room (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val sh = startHour.toIntOrNull()
                    val sm = startMin.toIntOrNull()
                    val eh = endHour.toIntOrNull()
                    val em = endMin.toIntOrNull()
                    val startTotal = if (sh != null && sm != null && sh in 0..23 && sm in 0..59) sh * 60 + sm else null
                    val endTotal = if (eh != null && em != null && eh in 0..23 && em in 0..59) eh * 60 + em else null
                    when {
                        subject.isBlank() -> error = "Subject is required"
                        startTotal == null || endTotal == null -> error = "Use 24-hour HH and MM"
                        startTotal >= endTotal -> error = "End time must be after start time"
                        else -> onSave(
                            draft.copy(
                                subjectName = subject.trim(),
                                dayOfWeek = day,
                                startMinutesOfDay = startTotal,
                                endMinutesOfDay = endTotal,
                                room = room.trim().takeIf { it.isNotBlank() },
                                needsReview = false,
                                reviewReason = null
                            )
                        )
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
