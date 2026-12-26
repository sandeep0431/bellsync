package io.github.bellsync.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bellsync.app.BuildConfig
import io.github.bellsync.app.ui.components.BellSyncTopBar
import io.github.bellsync.app.ui.theme.BellSyncDimens

@Composable
fun AboutPrivacyScreen(
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            BellSyncTopBar(
                title = "About & privacy",
                onNavigateBack = onNavigateBack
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
                InfoCard(
                    title = "ClassPing v${BuildConfig.VERSION_NAME}",
                    body = "Sync your timetable. Confirm your attendance.\n\nClassPing is an open-source, offline-first Android attendance companion. It stores self-reported attendance locally and does not connect to any college portal."
                )
            }
            item {
                InfoCard(
                    title = "Privacy",
                    body = "• Timetable images are processed on-device using Google ML Kit Text Recognition.\n" +
                        "• Source images are not uploaded or stored by ClassPing.\n" +
                        "• All subjects, schedules, and attendance records stay in your device's local database.\n" +
                        "• Optional: GitHub timetable presets are only fetched when you tap to load them.\n" +
                        "• No accounts, cloud servers, ads, or analytics SDKs."
                )
            }
            item {
                InfoCard(
                    title = "Android reminder behavior",
                    body = "• Reminders are silent by default (no sound or vibration).\n" +
                        "• Exact alarm timing and full-screen prompt display depend on your Android version, granted permissions, and OEM battery optimization settings.\n" +
                        "• If a full-screen prompt is restricted, tapping the notification always opens the attendance prompt."
                )
            }
            item {
                io.github.bellsync.app.ui.components.DeveloperFooter()
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
