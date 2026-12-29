package com.hcmcbustracker.feature.prediction

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Legacy v1.1.0 wrapper preserved purely for source compatibility.
 * All UI has been unified into [SavedScreen] and [SettingsScreen] in v1.2.1 (eliminating 1,025
 * lines of duplicated Compose code).
 */
@Deprecated("Use SavedScreen and SettingsScreen directly")
@Composable
fun PersonalScreen(
    viewModel: PersonalViewModel,
    onStopClick: (Int) -> Unit,
    onRouteClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    SavedScreen(
        onBackClick = {},
        onStopSelected = onStopClick,
        onRouteSelected = onRouteClick,
        modifier = modifier
    )
}
