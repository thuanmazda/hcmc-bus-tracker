package com.hcmcbustracker.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.hcmcbustracker.core.designsystem.component.GlobalLiveWatchPill
import com.hcmcbustracker.core.designsystem.component.InAppArrivalAlertBanner
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.TransitMotion
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.model.ActiveArrivalWatchCoordinator
import com.hcmcbustracker.feature.prediction.ArrivalWatchCenterSheet

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Saigon Transit 3.0 Navigation Shell (v1.3.0 — MultiGo-inspired):
 * - Detached floating pill navigation dock with soft elevation, hairline border,
 *   and Indigo active pill indicator across light, dark, and AMOLED themes.
 * - Hosts Layer 1 (`GlobalLiveWatchPill`), Layer 2 (`InAppArrivalAlertBanner`), and
 *   Layer 3 (`ArrivalWatchCenterSheet`) across all 14 screens.
 */
@Composable
fun TransitNavigationShell(
    navController: NavHostController,
    content: @Composable () -> Unit
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val anchor = TransitRoutes.topLevelAnchorOf(currentRoute)
    val showBar = !TransitRoutes.isImmersive(currentRoute)

    val activeWatches by ActiveArrivalWatchCoordinator.activeWatches.collectAsStateWithLifecycle()
    val bannerAlert by ActiveArrivalWatchCoordinator.currentBannerAlert.collectAsStateWithLifecycle()
    var showWatchSheet by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val items = remember {
        listOf(
            TopLevelNavItem(TransitRoutes.HOME, "Trang chủ", Icons.Filled.Home, Icons.Outlined.Home),
            TopLevelNavItem(TransitRoutes.PLAN, "Đường đi", Icons.AutoMirrored.Filled.AltRoute, Icons.AutoMirrored.Outlined.AltRoute),
            TopLevelNavItem(TransitRoutes.MAP, "Bản đồ", Icons.Filled.Map, Icons.Outlined.Map),
            TopLevelNavItem(TransitRoutes.ROUTES, "Tuyến", Icons.Filled.DirectionsBus, Icons.Outlined.DirectionsBus),
            TopLevelNavItem(TransitRoutes.NEARBY, "Gần bạn", Icons.Filled.NearMe, Icons.Outlined.NearMe)
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                // Layer 1: Persistent floating watch pill cleanly stacked above the dock
                val primaryWatch = activeWatches.firstOrNull()
                AnimatedVisibility(
                    visible = primaryWatch != null,
                    enter = TransitMotion.pillEnter,
                    exit = TransitMotion.pillExit
                ) {
                    if (primaryWatch != null) {
                        GlobalLiveWatchPill(
                            watch = primaryWatch,
                            totalActiveCount = activeWatches.size,
                            onClick = { showWatchSheet = true },
                            onStopClick = { ActiveArrivalWatchCoordinator.stopWatch(primaryWatch.watchId) }
                        )
                    }
                }

                if (showBar) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = TransitDimens.SpacingBase,
                                end = TransitDimens.SpacingBase,
                                top = TransitDimens.SpacingXs,
                                bottom = TransitDimens.SpacingSm + 2.dp
                            ),
                        shape = RoundedCornerShape(TransitDimens.RadiusSheet),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = TransitDimens.CardBorderWidth,
                            color = MaterialTheme.colorScheme.borderSubtle
                        ),
                        shadowElevation = TransitDimens.ElevationHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items.forEach { item ->
                                val isSelected = anchor == item.route
                                FloatingDockItem(
                                    item = item,
                                    selected = isSelected,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        navController.navigate(item.route) {
                                            popUpTo(TransitRoutes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            content()

            // Layer 2: Top-sliding In-App Arrival Alert Banner
            AnimatedVisibility(
                visible = bannerAlert != null,
                enter = TransitMotion.bannerEnter,
                exit = TransitMotion.bannerExit,
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                val alert = bannerAlert
                if (alert != null) {
                    if (alert.vibrate) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    InAppArrivalAlertBanner(
                        alert = alert,
                        onViewMapClick = {
                            ActiveArrivalWatchCoordinator.dismissBanner()
                            navController.navigate(
                                TransitRoutes.journeyMap(
                                    routeId = alert.routeId,
                                    varId = alert.varId,
                                    stopId = alert.stopId,
                                    plate = alert.plateNumber,
                                    distance = alert.distanceMeters,
                                    eta = alert.etaSeconds
                                )
                            )
                        },
                        onSnoozeClick = {
                            ActiveArrivalWatchCoordinator.snoozeWatch(alert.watchId, minutes = 2)
                        },
                        onBoardedDismissClick = {
                            ActiveArrivalWatchCoordinator.stopWatch(alert.watchId)
                        }
                    )
                }
            }
        }
    }

    // Layer 3: Watch Center Sheet
    if (showWatchSheet) {
        ArrivalWatchCenterSheet(
            onDismiss = { showWatchSheet = false },
            onOpenStop = { stopId ->
                showWatchSheet = false
                navController.navigate(TransitRoutes.stopPrediction(stopId))
            }
        )
    }
}

@Composable
private fun FloatingDockItem(
    item: TopLevelNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "dock_pill_bg"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "dock_tint"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = TransitDimens.MinTouchTargetSize)
            .clip(PillShape)
            .background(pillBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
            contentDescription = item.label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
