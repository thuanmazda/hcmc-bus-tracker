package com.hcmcbustracker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.hcmcbustracker.app.BuildConfig
import com.hcmcbustracker.core.model.ActiveVehicleSummary
import com.hcmcbustracker.core.routing.session.JourneyLocationSlot
import com.hcmcbustracker.feature.compare.CompareRoutesScreen
import com.hcmcbustracker.feature.journey.JourneyDetailScreen
import com.hcmcbustracker.feature.journey.JourneyDetailViewModel
import com.hcmcbustracker.feature.journey.JourneyPlannerScreen
import com.hcmcbustracker.feature.journey.JourneyPlannerViewModel
import com.hcmcbustracker.feature.map.HomeScreen
import com.hcmcbustracker.feature.map.HomeViewModel
import com.hcmcbustracker.feature.map.MapPointPickerScreen
import com.hcmcbustracker.feature.map.MapPointPickerViewModel
import com.hcmcbustracker.feature.map.MapScreen
import com.hcmcbustracker.feature.map.MapViewModel
import com.hcmcbustracker.feature.map.NearbyScreen
import com.hcmcbustracker.feature.map.NearbyViewModel
import com.hcmcbustracker.feature.map.VehicleTrackingScreen
import com.hcmcbustracker.feature.prediction.PredictionViewModel
import com.hcmcbustracker.feature.prediction.SavedScreen
import com.hcmcbustracker.feature.prediction.SettingsScreen
import com.hcmcbustracker.feature.prediction.StopPredictionScreen
import com.hcmcbustracker.feature.route.RouteDetailScreen
import com.hcmcbustracker.feature.route.RouteDetailViewModel
import com.hcmcbustracker.feature.route.RoutesScreen
import com.hcmcbustracker.feature.route.RoutesViewModel
import com.hcmcbustracker.feature.search.SearchScreen
import com.hcmcbustracker.feature.search.SearchViewModel
import com.hcmcbustracker.feature.search.StopsScreen
import com.hcmcbustracker.feature.search.StopsViewModel
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The single navigation graph for 1.2.0.
 *
 * Every route string in this file comes from [TransitRoutes]; there are no hand-written route
 * literals, which is what makes the 14-screen contract checkable in `TransitRoutesTest` instead of
 * only observable by tapping through the app.
 *
 * The graph is split out of `MainActivity` so the activity stays a theme host and the navigation
 * contract can be reasoned about (and eventually tested) without an Android component.
 */
@Composable
fun TransitNavHost(
    navController: NavHostController,
    hasUpdateAvailable: Boolean = false,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = TransitRoutes.HOME,
        modifier = modifier
    ) {
        transitGraph(navController, hasUpdateAvailable)
    }
}

private fun NavGraphBuilder.transitGraph(
    navController: NavHostController,
    hasUpdateAvailable: Boolean
) {

    // ------------------------------------------------------------------ top level (5)

    composable(TransitRoutes.HOME) {
        val viewModel: HomeViewModel = hiltViewModel()
        HomeScreen(
            viewModel = viewModel,
            onNavigateToSearch = { navController.navigate(TransitRoutes.search()) },
            onNavigateToMap = { navController.navigateToTopLevel(navController, TransitRoutes.MAP) },
            onNavigateToRoutes = { navController.navigateToTopLevel(navController, TransitRoutes.ROUTES) },
            onNavigateToPlateSearch = { navController.navigate(TransitRoutes.search()) },
            onNavigateToJourney = { navController.navigateToTopLevel(navController, TransitRoutes.PLAN) },
            onNavigateToCompare = { navController.navigate(TransitRoutes.compare()) },
            onNavigateToSaved = { navController.navigate(TransitRoutes.saved()) },
            onNavigateToSettings = { navController.navigate(TransitRoutes.settings()) },
            onNavigateToStops = { navController.navigate(TransitRoutes.stops()) },
            onNavigateToNearby = { navController.navigateToTopLevel(navController, TransitRoutes.NEARBY) },
            hasUpdateAvailable = hasUpdateAvailable,
            onRouteSelected = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onStopSelected = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onQuickPredictionClick = {
                if (viewModel.uiState.value.favoriteStops.isNotEmpty()) {
                    viewModel.refreshFavoriteEta()
                } else {
                    navController.navigate(TransitRoutes.search())
                }
            }
        )
    }

    composable(TransitRoutes.PLAN) {
        val viewModel: JourneyPlannerViewModel = hiltViewModel()
        JourneyPlannerScreen(
            viewModel = viewModel,
            onOpenJourneyDetail = {
                // The planner owns one live session per visit. Its ViewModel survives
                // configuration changes, so a deterministic id derived from the ViewModel
                // identity is enough to address the detail screen without inventing state.
                navController.navigate(
                    TransitRoutes.journeyDetail(
                        java.util.UUID.nameUUIDFromBytes(viewModel.toString().toByteArray()).toString()
                    )
                )
            },
            onPickLocationOnMap = { slot ->
                navController.navigate(TransitRoutes.mapPointPicker(slot.name))
            }
        )
    }

    composable(TransitRoutes.MAP) {
        val viewModel: MapViewModel = hiltViewModel()
        MapScreen(
            viewModel = viewModel,
            onStopClicked = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) }
        )
    }

    composable(TransitRoutes.ROUTES) {
        val viewModel: RoutesViewModel = hiltViewModel()
        RoutesScreen(
            viewModel = viewModel,
            onRouteSelected = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onNavigateToCompare = { navController.navigate(TransitRoutes.compare()) },
            onNavigateToStops = { navController.navigate(TransitRoutes.stops()) }
        )
    }

    composable(TransitRoutes.NEARBY) {
        val viewModel: NearbyViewModel = hiltViewModel()
        NearbyScreen(
            viewModel = viewModel,
            onStopSelected = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onRouteSelected = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onOpenMap = { navController.navigateToTopLevel(navController, TransitRoutes.MAP) }
        )
    }

    // ------------------------------------------------------------------ drill-down

    composable(
        route = TransitRoutes.JOURNEY_DETAIL,
        arguments = listOf(
            navArgument(TransitRoutes.Args.JOURNEY_ID) { type = NavType.StringType }
        )
    ) {
        val viewModel: JourneyDetailViewModel = hiltViewModel()
        JourneyDetailScreen(
            viewModel = viewModel,
            onBackClick = { navController.popBackStack() },
            onViewJourneyOnMap = { navController.navigate(TransitRoutes.journeyMap()) },
            onStopClick = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onRouteClick = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onWatchStopClick = { stopId ->
                navController.navigate(TransitRoutes.stopPrediction(stopId))
                navController.currentBackStackEntry?.savedStateHandle?.set("openWatch", true)
            }
        )
    }

    composable(
        route = TransitRoutes.ROUTE_DETAIL,
        arguments = listOf(
            navArgument(TransitRoutes.Args.ROUTE_ID) { type = NavType.IntType },
            navArgument(TransitRoutes.Args.VAR_ID) {
                type = NavType.IntType
                defaultValue = TransitRoutes.Args.UNSET_INT
            }
        )
    ) { backStackEntry ->
        val routeId = backStackEntry.arguments?.getInt(TransitRoutes.Args.ROUTE_ID) ?: -1
        val varId = backStackEntry.arguments?.getInt(TransitRoutes.Args.VAR_ID)
            ?.takeIf { it > 0 }
        val viewModel: RouteDetailViewModel = hiltViewModel()
        RouteDetailScreen(
            viewModel = viewModel,
            onBackClick = { navController.popBackStack() },
            onStopClick = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onMapClick = { clickedRouteId ->
                navController.navigate(TransitRoutes.journeyMap(routeId = clickedRouteId))
            },
            onTrackRouteOnMap = { trackedRouteId, trackedVarId ->
                navController.navigate(
                    TransitRoutes.journeyMap(
                        routeId = trackedRouteId,
                        varId = trackedVarId ?: TransitRoutes.Args.UNSET_INT
                    )
                )
            }
        )
    }

    composable(
        route = TransitRoutes.STOP_PREDICTION,
        arguments = listOf(
            navArgument(TransitRoutes.Args.STOP_ID) { type = NavType.IntType }
        )
    ) { backStackEntry ->
        val openWatchOnLaunch = backStackEntry.savedStateHandle.get<Boolean>("openWatch") ?: false
        if (openWatchOnLaunch) {
            backStackEntry.savedStateHandle["openWatch"] = false
        }
        val viewModel: PredictionViewModel = hiltViewModel()
        StopPredictionScreen(
            viewModel = viewModel,
            onBackClick = { navController.popBackStack() },
            onRouteClick = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            openWatchPickerOnLaunch = openWatchOnLaunch,
            onViewVehicleOnMap = { routeId, varId, stopId, plate, distance, speed, dts, eta ->
                navController.navigate(
                    TransitRoutes.journeyMap(
                        routeId = routeId,
                        varId = varId,
                        stopId = stopId,
                        plate = plate,
                        distance = distance,
                        speed = speed,
                        dts = encodeQueryValue(dts),
                        eta = eta ?: TransitRoutes.Args.UNSET_INT
                    )
                )
            }
        )
    }

    composable(
        route = TransitRoutes.VEHICLE_TRACKING,
        arguments = listOf(
            navArgument(TransitRoutes.Args.PLATE) { type = NavType.StringType }
        )
    ) { backStackEntry ->
        val plate = decodePathSegment(
            backStackEntry.arguments?.getString(TransitRoutes.Args.PLATE).orEmpty()
        )
        VehicleTrackingScreen(
            plate = plate,
            onBackClick = { navController.popBackStack() },
            onStopClicked = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onRouteClicked = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onOpenOnMap = { routeId, varId, stopId, vehiclePlate, distance, speed, dts, eta ->
                navController.navigate(
                    TransitRoutes.journeyMap(
                        routeId = routeId,
                        varId = varId,
                        stopId = stopId,
                        plate = vehiclePlate,
                        distance = distance,
                        speed = speed,
                        dts = encodeQueryValue(dts),
                        eta = eta ?: TransitRoutes.Args.UNSET_INT
                    )
                )
            }
        )
    }

    composable(TransitRoutes.SAVED) {
        SavedScreen(
            onBackClick = { navController.popBackStack() },
            onStopSelected = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onRouteSelected = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onComparePairSelected = { navController.navigate(TransitRoutes.compare()) }
        )
    }

    composable(TransitRoutes.SETTINGS) {
        SettingsScreen(
            onBackClick = { navController.popBackStack() },
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE
        )
    }

    // ------------------------------------------------------------------ immersive

    composable(
        route = TransitRoutes.SEARCH,
        arguments = listOf(
            navArgument(TransitRoutes.Args.INITIAL_QUERY) {
                type = NavType.StringType
                defaultValue = ""
            }
        )
    ) { backStackEntry ->
        val initialQuery = backStackEntry.arguments
            ?.getString(TransitRoutes.Args.INITIAL_QUERY)
            .orEmpty()
        val viewModel: SearchViewModel = hiltViewModel()
        SearchScreen(
            viewModel = viewModel,
            onRouteSelected = { routeId -> navController.navigate(TransitRoutes.routeDetail(routeId)) },
            onStopSelected = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onVehicleSelected = { vehicle: ActiveVehicleSummary ->
                navController.navigate(TransitRoutes.vehicleTracking(vehicle.plateNumber))
            },
            initialQuery = initialQuery
        )
    }

    composable(TransitRoutes.COMPARE) {
        CompareRoutesScreen(onBack = { navController.popBackStack() })
    }

    composable(
        route = TransitRoutes.STOPS,
        arguments = listOf(
            navArgument(TransitRoutes.Args.FILTER) {
                type = NavType.StringType
                defaultValue = TransitRoutes.StopFilter.ALL
            }
        )
    ) { backStackEntry ->
        val filter = backStackEntry.arguments?.getString(TransitRoutes.Args.FILTER)
            ?: TransitRoutes.StopFilter.ALL
        val viewModel: StopsViewModel = hiltViewModel()
        StopsScreen(
            viewModel = viewModel,
            onStopSelected = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) },
            onStopWatchSelected = { stopId ->
                navController.navigate(TransitRoutes.stopPrediction(stopId))
                navController.currentBackStackEntry?.savedStateHandle?.set("openWatch", true)
            },
            filter = filter
        )
    }

    // ------------------------------------------- retained 1.1.0 map surfaces (behaviour locked)

    composable(TransitRoutes.JOURNEY_MAP) {
        val viewModel: MapViewModel = hiltViewModel()
        MapScreen(
            viewModel = viewModel,
            onStopClicked = { stopId -> navController.navigate(TransitRoutes.stopPrediction(stopId)) }
        )
    }

    composable(
        route = TransitRoutes.JOURNEY_MAP_FULL,
        arguments = listOf(
            navArgument(TransitRoutes.Args.ROUTE_ID) {
                type = NavType.IntType
                defaultValue = TransitRoutes.Args.UNSET_INT
            },
            navArgument(TransitRoutes.Args.VAR_ID) {
                type = NavType.IntType
                defaultValue = TransitRoutes.Args.UNSET_INT
            },
            navArgument(TransitRoutes.Args.STOP_ID) {
                type = NavType.IntType
                defaultValue = TransitRoutes.Args.UNSET_INT
            },
            navArgument(TransitRoutes.Args.PLATE) {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument(TransitRoutes.Args.DISTANCE) {
                type = NavType.StringType
                defaultValue = "0.0"
            },
            navArgument(TransitRoutes.Args.SPEED) {
                type = NavType.StringType
                defaultValue = "0.0"
            },
            navArgument(TransitRoutes.Args.DTS) {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument(TransitRoutes.Args.ETA) {
                type = NavType.IntType
                defaultValue = TransitRoutes.Args.UNSET_INT
            }
        )
    ) { backStackEntry ->
        val args = backStackEntry.arguments
        val routeId = args?.getInt(TransitRoutes.Args.ROUTE_ID)?.takeIf { it > 0 }
        val varId = args?.getInt(TransitRoutes.Args.VAR_ID)?.takeIf { it > 0 }
        val stopId = args?.getInt(TransitRoutes.Args.STOP_ID)?.takeIf { it > 0 }
        val plate = args?.getString(TransitRoutes.Args.PLATE)?.takeIf { it.isNotBlank() }
        val distance = args?.getString(TransitRoutes.Args.DISTANCE)?.toDoubleOrNull() ?: 0.0
        val speed = args?.getString(TransitRoutes.Args.SPEED)?.toDoubleOrNull() ?: 0.0
        val dts = decodeQueryValue(args?.getString(TransitRoutes.Args.DTS))
        val eta = args?.getInt(TransitRoutes.Args.ETA)?.takeIf { it >= 0 }

        val viewModel: MapViewModel = hiltViewModel()
        MapScreen(
            viewModel = viewModel,
            initialRouteId = routeId,
            initialVarId = varId,
            initialStopId = stopId,
            initialVehiclePlate = plate,
            initialVehicleDistance = distance,
            initialVehicleSpeed = speed,
            initialVehicleDts = dts,
            initialVehicleEta = eta,
            onStopClicked = { clicked -> navController.navigate(TransitRoutes.stopPrediction(clicked)) }
        )
    }

    composable(
        route = TransitRoutes.MAP_POINT_PICKER,
        arguments = listOf(
            navArgument(TransitRoutes.Args.SLOT) { type = NavType.StringType }
        )
    ) { backStackEntry ->
        val slotName = backStackEntry.arguments?.getString(TransitRoutes.Args.SLOT)
        val slot = runCatching {
            JourneyLocationSlot.valueOf(slotName ?: JourneyLocationSlot.DESTINATION.name)
        }.getOrDefault(JourneyLocationSlot.DESTINATION)
        val viewModel: MapPointPickerViewModel = hiltViewModel()
        MapPointPickerScreen(
            slot = slot,
            viewModel = viewModel,
            onBackClick = { navController.popBackStack() },
            onPointConfirmed = { navController.popBackStack() }
        )
    }
}

/**
 * Moves the back stack to a top-level destination using the standard single-top semantics, so
 * tapping a tab never grows the stack unboundedly and never loses the state of the tab being left.
 */
private fun NavHostController.navigateToTopLevel(
    controller: NavHostController,
    route: String
) {
    controller.navigate(route) {
        popUpTo(TransitRoutes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Query values travel inside a route string, where a raw `&`, `?` or `=` would split the argument.
 * The registry encodes path segments only, so query values are encoded here at the call site and
 * decoded on entry.
 */
private fun encodeQueryValue(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return try {
        URLEncoder.encode(raw, "UTF-8")
    } catch (_: Exception) {
        raw
    }
}

private fun decodeQueryValue(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: Exception) {
        raw
    }
}

private fun decodePathSegment(raw: String): String {
    if (raw.isBlank()) return raw
    return try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: Exception) {
        raw
    }
}
