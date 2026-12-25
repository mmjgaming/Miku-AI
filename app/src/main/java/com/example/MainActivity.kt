package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.MikuAiRepository
import com.example.data.ai.configureAppCheck
import com.example.data.auth.AuthStore
import com.example.data.auth.GoogleAuthClient
import com.example.data.auth.MikuAuthClient
import com.example.data.backup.GoogleDriveBackupClient
import com.example.data.local.AppDatabase
import com.example.data.update.AppUpdateClient
import com.example.data.model.ThemeMode
import com.example.data.repository.MikuRepository
import com.example.ui.MikuApp
import com.example.ui.state.MikuViewModel
import com.example.ui.state.MikuViewModelFactory
import com.example.ui.theme.MikuTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MikuViewModel by viewModels {
        val database = AppDatabase.getInstance(applicationContext)
        val authStore = AuthStore(applicationContext)
        val aiRepository = MikuAiRepository(
            context = applicationContext,
            accountTokenProvider = authStore::loadAccountToken
        )
        val repository = MikuRepository(
            context = applicationContext,
            dao = database.mikuDao(),
            aiRepository = aiRepository
        )
        MikuViewModelFactory(
            repository = repository,
            authStore = authStore,
            mikuAuthClient = MikuAuthClient(),
            googleAuthClient = GoogleAuthClient(),
            driveBackupClient = GoogleDriveBackupClient(),
            updateClient = AppUpdateClient(applicationContext),
            appContext = applicationContext
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before Compose UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIncomingAuthIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            MikuTheme(darkTheme = darkTheme) {
                MikuApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAuthIntent(intent)
    }

    private fun handleIncomingAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            when {
                viewModel.isGoogleCallbackUri(data) -> viewModel.handleGoogleOAuthCallback(data)
                viewModel.isDriveCallbackUri(data) -> viewModel.handleDriveOAuthCallback(data)
                viewModel.isMikuCallbackUri(data) -> viewModel.handleMikuOAuthCallback(data)
            }
            // Clear consumed redirect data so config changes do not replay the callback
            intent.data = null
        }
    }
}
