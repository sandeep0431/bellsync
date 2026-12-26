package io.github.bellsync.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bellsync.app.ui.BellSyncViewModel
import io.github.bellsync.app.ui.navigation.BellSyncAppScaffold
import io.github.bellsync.app.ui.theme.BellSyncTheme
import io.github.bellsync.app.widget.AttendanceWidgetProvider

class MainActivity : ComponentActivity() {

    private var requestedRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedRoute = intent?.getStringExtra(AttendanceWidgetProvider.EXTRA_OPEN_ROUTE)
        enableEdgeToEdge()
        setContent {
            val viewModel: BellSyncViewModel = viewModel()
            val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()

            BellSyncTheme(themeMode = preferences.themeMode) {
                BellSyncAppScaffold(
                    viewModel = viewModel,
                    requestedRoute = requestedRoute,
                    onRequestedRouteHandled = { requestedRoute = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedRoute = intent.getStringExtra(AttendanceWidgetProvider.EXTRA_OPEN_ROUTE)
    }

    override fun onResume() {
        super.onResume()
        (application as BellSyncApplication).container.isMainActivityResumed = true
    }

    override fun onPause() {
        (application as BellSyncApplication).container.isMainActivityResumed = false
        super.onPause()
    }
}
