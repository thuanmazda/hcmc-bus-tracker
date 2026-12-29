package com.hcmcbustracker.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.hcmcbustracker.app.navigation.TransitNavHost
import com.hcmcbustracker.app.navigation.TransitNavigationShell
import com.hcmcbustracker.app.navigation.TransitRoutes
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.designsystem.theme.HcmcBusTrackerTheme
import com.hcmcbustracker.core.model.AppThemeMode
import com.hcmcbustracker.core.model.UserPreferences
import com.hcmcbustracker.core.updater.AppUpdateCoordinator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var repository: BusRepository

    @Inject
    lateinit var updateCoordinator: AppUpdateCoordinator

    private var pendingDeepLinkRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingDeepLinkRoute = resolveDeepLinkRoute(intent)

        // Silent 24h update check honoring user preference
        lifecycleScope.launch {
            val prefs = repository.getUserPreferences().firstOrNull() ?: UserPreferences()
            updateCoordinator.checkIfDue(
                currentVersionCode = BuildConfig.VERSION_CODE,
                autoCheckEnabled = prefs.autoCheckUpdates,
                skippedVersionCode = prefs.skippedUpdateVersionCode
            )
        }

        setContent {
            val userPrefs by repository.getUserPreferences().collectAsState(initial = UserPreferences())
            val availableUpdate by updateCoordinator.availableUpdate.collectAsState()
            val darkTheme = when (userPrefs.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
            }
            val amoledTheme = userPrefs.themeMode == AppThemeMode.AMOLED

            HcmcBusTrackerTheme(darkTheme = darkTheme, amoledTheme = amoledTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    LaunchedEffect(pendingDeepLinkRoute) {
                        val target = pendingDeepLinkRoute
                        if (!target.isNullOrBlank()) {
                            navController.navigate(target)
                            pendingDeepLinkRoute = null
                        }
                    }
                    TransitNavigationShell(navController = navController) {
                        TransitNavHost(
                            navController = navController,
                            hasUpdateAvailable = availableUpdate != null
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLinkRoute = resolveDeepLinkRoute(intent)
    }

    private fun resolveDeepLinkRoute(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (!data.scheme.equals("hcmcbus", ignoreCase = true)) return null
        return when (data.host?.lowercase()) {
            "stop" -> {
                val stopId = data.lastPathSegment?.toIntOrNull()
                if (stopId != null && stopId > 0) TransitRoutes.stopPrediction(stopId) else null
            }
            "compare" -> TransitRoutes.compare()
            "settings" -> TransitRoutes.settings()
            else -> null
        }
    }
}
