package com.hcmcbustracker.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Single shared device-location source for Map, Nearby, JourneyPlanner, and MapPointPicker.
 * Device GPS coordinates stay strictly in RAM and are never written to Room or uploaded to EBMS.
 */
interface UnifiedLocationRepository {
    val permissionStatus: StateFlow<LocationPermissionStatus>
    val filteredLocation: StateFlow<FilteredUserLocation?>

    fun refreshPermissionStatus(): LocationPermissionStatus
    fun observeFilteredLocation(profile: LocationProfile = LocationProfile.BALANCED_DISCOVERY): Flow<FilteredUserLocation?>
    suspend fun requestFreshFix(profile: LocationProfile = LocationProfile.HIGH_PRECISION): FilteredUserLocation?
}

@Singleton
class FusedUnifiedLocationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val compassSensorSource: CompassSensorSource
) : UnifiedLocationRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fusedClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }
    private val filterEngine = UserLocationFilterEngine()

    private val _permissionStatus = MutableStateFlow(checkPermission())
    override val permissionStatus: StateFlow<LocationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _lastFix = MutableStateFlow<FilteredUserLocation?>(null)
    override val filteredLocation: StateFlow<FilteredUserLocation?> = _lastFix.asStateFlow()

    private val highPrecisionFlow: Flow<FilteredUserLocation?> = buildFilteredStream(LocationProfile.HIGH_PRECISION)
        .stateIn(repoScope, SharingStarted.WhileSubscribed(5_000L), null)

    private val balancedFlow: Flow<FilteredUserLocation?> = buildFilteredStream(LocationProfile.BALANCED_DISCOVERY)
        .stateIn(repoScope, SharingStarted.WhileSubscribed(5_000L), null)

    override fun refreshPermissionStatus(): LocationPermissionStatus {
        val status = checkPermission()
        _permissionStatus.value = status
        return status
    }

    override fun observeFilteredLocation(profile: LocationProfile): Flow<FilteredUserLocation?> {
        refreshPermissionStatus()
        return when (profile) {
            LocationProfile.HIGH_PRECISION -> highPrecisionFlow
            LocationProfile.BALANCED_DISCOVERY -> balancedFlow
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun requestFreshFix(profile: LocationProfile): FilteredUserLocation? {
        if (refreshPermissionStatus() == LocationPermissionStatus.DENIED) return null
        val priority = if (profile == LocationProfile.HIGH_PRECISION) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        return suspendCancellableCoroutine { cont ->
            val cts = com.google.android.gms.tasks.CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            try {
                fusedClient.getCurrentLocation(priority, cts.token)
                    .addOnSuccessListener { loc ->
                        val result = loc?.let {
                            val filtered = filterEngine.process(
                                sample = RawLocationSample(
                                    latitude = it.latitude,
                                    longitude = it.longitude,
                                    accuracyMeters = it.accuracy,
                                    speedMps = if (it.hasSpeed()) it.speed else 0f,
                                    bearingDegrees = if (it.hasBearing()) it.bearing else null,
                                    elapsedRealtimeNanos = it.elapsedRealtimeNanos,
                                    timestampMillis = it.time
                                ),
                                nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
                            )
                            _lastFix.value = filtered
                            filtered
                        }
                        if (cont.isActive) cont.resume(result)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(_lastFix.value)
                    }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildFilteredStream(profile: LocationProfile): Flow<FilteredUserLocation?> {
        val rawLocationFlow = callbackFlow {
            if (refreshPermissionStatus() == LocationPermissionStatus.DENIED) {
                trySend(null)
                close()
                return@callbackFlow
            }
            val request = when (profile) {
                LocationProfile.HIGH_PRECISION -> LocationRequest.Builder(
                    Priority.PRIORITY_HIGH_ACCURACY, 2_000L
                ).setMinUpdateIntervalMillis(1_000L)
                    .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                    .build()

                LocationProfile.BALANCED_DISCOVERY -> LocationRequest.Builder(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY, 5_000L
                ).setMinUpdateIntervalMillis(2_500L)
                    .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                    .build()
            }
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    val filtered = filterEngine.process(
                        sample = RawLocationSample(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracyMeters = loc.accuracy,
                            speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                            bearingDegrees = if (loc.hasBearing()) loc.bearing else null,
                            elapsedRealtimeNanos = loc.elapsedRealtimeNanos,
                            timestampMillis = loc.time
                        ),
                        nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
                    )
                    _lastFix.value = filtered
                    trySend(filtered)
                }
            }
            try {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
                trySend(null)
                close()
                return@callbackFlow
            }
            awaitClose {
                fusedClient.removeLocationUpdates(callback)
            }
        }

        return if (profile == LocationProfile.HIGH_PRECISION) {
            combine(
                rawLocationFlow,
                compassSensorSource.observeHeadingDegrees()
            ) { fix, heading ->
                if (fix == null) null
                else {
                    val fused = filterEngine.updateCompassHeadingOnly(heading) ?: fix
                    _lastFix.value = fused
                    fused
                }
            }
        } else {
            rawLocationFlow
        }
    }

    private fun checkPermission(): LocationPermissionStatus {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine) return LocationPermissionStatus.GRANTED_FINE
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return if (hasCoarse) LocationPermissionStatus.GRANTED_COARSE else LocationPermissionStatus.DENIED
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class LocationModule {
    @Binds
    abstract fun bindUnifiedLocationRepository(
        impl: FusedUnifiedLocationRepository
    ): UnifiedLocationRepository
}
