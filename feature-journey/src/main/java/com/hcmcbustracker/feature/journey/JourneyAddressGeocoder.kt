package com.hcmcbustracker.feature.journey

import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.hcmcbustracker.core.routing.model.JourneyLocation
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

interface JourneyAddressGeocoder {
    suspend fun searchInHcmc(query: String): List<JourneyLocation.AddressPoint>
}

@Singleton
class AndroidJourneyAddressGeocoder @Inject constructor(
    @ApplicationContext private val context: Context
) : JourneyAddressGeocoder {

    override suspend fun searchInHcmc(query: String): List<JourneyLocation.AddressPoint> {
        val trimmed = query.trim()
        if (trimmed.length < 3 || !Geocoder.isPresent()) return emptyList()

        return withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, Locale("vi", "VN"))
                val scopedQuery = if (
                    trimmed.contains("hồ chí minh", ignoreCase = true) ||
                    trimmed.contains("ho chi minh", ignoreCase = true) ||
                    trimmed.contains("tphcm", ignoreCase = true) ||
                    trimmed.contains("sài gòn", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    "$trimmed, Thành phố Hồ Chí Minh"
                }

                val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocationName(
                            scopedQuery,
                            5,
                            HCMC_MIN_LAT,
                            HCMC_MIN_LNG,
                            HCMC_MAX_LAT,
                            HCMC_MAX_LNG
                        ) { results ->
                            if (cont.isActive) cont.resume(results)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(
                        scopedQuery,
                        5,
                        HCMC_MIN_LAT,
                        HCMC_MIN_LNG,
                        HCMC_MAX_LAT,
                        HCMC_MAX_LNG
                    ).orEmpty()
                }

                addresses.mapNotNull { addr ->
                    val lat = addr.latitude
                    val lng = addr.longitude
                    if (lat !in HCMC_MIN_LAT..HCMC_MAX_LAT || lng !in HCMC_MIN_LNG..HCMC_MAX_LNG) {
                        return@mapNotNull null
                    }
                    val fullLine = (0..addr.maxAddressLineIndex)
                        .mapNotNull { idx -> addr.getAddressLine(idx)?.takeIf { it.isNotBlank() } }
                        .joinToString(", ")
                    val title = addr.featureName?.takeIf { it.isNotBlank() && it != fullLine }
                        ?: fullLine.substringBefore(",").trim().ifBlank { trimmed }
                    JourneyLocation.AddressPoint(
                        name = title,
                        address = fullLine.ifBlank { trimmed },
                        lat = lat,
                        lng = lng
                    )
                }.distinctBy { "${it.lat}_${it.lng}" }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    companion object {
        private const val HCMC_MIN_LAT = 10.35
        private const val HCMC_MAX_LAT = 11.20
        private const val HCMC_MIN_LNG = 106.30
        private const val HCMC_MAX_LNG = 107.05
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class JourneyGeocoderModule {
    @Binds
    abstract fun bindJourneyAddressGeocoder(
        impl: AndroidJourneyAddressGeocoder
    ): JourneyAddressGeocoder
}
