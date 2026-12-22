package io.github.bellsync.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bellsync.app.ui.BellSyncViewModel
import io.github.bellsync.app.ui.navigation.BellSyncAppScaffold
import io.github.bellsync.app.ui.theme.BellSyncTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: BellSyncViewModel = viewModel()
            val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()

            BellSyncTheme(themeMode = preferences.themeMode) {
                BellSyncAppScaffold(viewModel = viewModel)
            }
        }
    }
}
