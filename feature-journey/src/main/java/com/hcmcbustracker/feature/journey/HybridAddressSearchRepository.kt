package com.hcmcbustracker.feature.journey

import com.hcmcbustracker.core.network.api.GoogleApiKeyProvider
import com.hcmcbustracker.core.network.api.GoogleGeocodingApiService
import com.hcmcbustracker.core.network.api.GooglePlacesApiService
import com.hcmcbustracker.core.network.api.NominatimAddressApiService
import com.hcmcbustracker.core.network.api.PhotonAddressApiService
import com.hcmcbustracker.core.network.api.PlacesSessionTokenManager
import com.hcmcbustracker.core.network.dto.NominatimPlaceDto
import com.hcmcbustracker.core.network.dto.PhotonFeature
import com.hcmcbustracker.core.network.dto.PlacesAutocompleteRequest
import com.hcmcbustracker.core.network.dto.PlacesLatLng
import com.hcmcbustracker.core.network.dto.PlacesLocationRestriction
import com.hcmcbustracker.core.network.dto.PlacesRectangle
import com.hcmcbustracker.core.routing.model.JourneyLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.LinkedHashMap
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class PlacePredictionItem(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
    val source: PlaceSuggestionSource,
    val lat: Double? = null,
    val lng: Double? = null
)

enum class PlaceSuggestionSource {
    GOOGLE_PLACES,
    OSM_ADDRESS,
    ANDROID_GEOCODER
}

data class AddressSearchBundle(
    val items: List<PlacePredictionItem> = emptyList(),
    val showPoweredByGoogle: Boolean = false,
    val fallbackNotice: String? = null
)

/**
 * 4-tier hybrid HCMC address search so riders can always route to exact street addresses,
 * house numbers, alleys, universities, hospitals, and landmarks without requiring a Google API key:
 * 1. Room offline stops & recent places (handled by ViewModel at 0ms / 0 cost).
 * 2. Google Places API (New) Autocomplete + Place Details (when HCMC_GOOGLE_MAPS_API_KEY is configured).
 * 3. Free OpenStreetMap Nominatim + Photon geocoding strictly bounded to HCMC with session LRU cache.
 * 4. Platform [AndroidJourneyAddressGeocoder] fallback when offline or OSM services are unreachable.
 */
@Singleton
class HybridAddressSearchRepository private constructor(
    private val placesApiService: GooglePlacesApiService,
    private val geocodingApiService: GoogleGeocodingApiService,
    private val apiKeyProvider: GoogleApiKeyProvider,
    private val sessionTokenManager: PlacesSessionTokenManager,
    private val fallbackGeocoder: JourneyAddressGeocoder,
    private val photonApiService: PhotonAddressApiService?,
    private val nominatimApiService: NominatimAddressApiService?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) {
    @Inject
    constructor(
        placesApiService: GooglePlacesApiService,
        geocodingApiService: GoogleGeocodingApiService,
        apiKeyProvider: GoogleApiKeyProvider,
        sessionTokenManager: PlacesSessionTokenManager,
        fallbackGeocoder: JourneyAddressGeocoder,
        photonApiService: PhotonAddressApiService,
        nominatimApiService: NominatimAddressApiService
    ) : this(
        placesApiService = placesApiService,
        geocodingApiService = geocodingApiService,
        apiKeyProvider = apiKeyProvider,
        sessionTokenManager = sessionTokenManager,
        fallbackGeocoder = fallbackGeocoder,
        photonApiService = photonApiService,
        nominatimApiService = nominatimApiService,
        marker = Unit
    )

    constructor(
        placesApiService: GooglePlacesApiService,
        geocodingApiService: GoogleGeocodingApiService,
        apiKeyProvider: GoogleApiKeyProvider,
        sessionTokenManager: PlacesSessionTokenManager,
        fallbackGeocoder: JourneyAddressGeocoder
    ) : this(
        placesApiService = placesApiService,
        geocodingApiService = geocodingApiService,
        apiKeyProvider = apiKeyProvider,
        sessionTokenManager = sessionTokenManager,
        fallbackGeocoder = fallbackGeocoder,
        photonApiService = null,
        nominatimApiService = null,
        marker = Unit
    )

    private val cacheLock = Any()
    private val sessionCache = object : LinkedHashMap<String, AddressSearchBundle>(CACHE_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AddressSearchBundle>?): Boolean {
            return size > CACHE_CAPACITY
        }
    }

    suspend fun searchAddressSuggestions(query: String): AddressSearchBundle = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 3) return@withContext AddressSearchBundle()

        val cacheKey = trimmed.lowercase(Locale.ROOT)
        synchronized(cacheLock) {
            sessionCache[cacheKey]
        }?.let { return@withContext it }

        // Tier 2: Google Places API (New) when API key is configured
        if (apiKeyProvider.isConfigured()) {
            try {
                val token = sessionTokenManager.currentOrCreateToken()
                val req = PlacesAutocompleteRequest(
                    input = trimmed,
                    sessionToken = token,
                    locationRestriction = PlacesLocationRestriction(
                        rectangle = PlacesRectangle(
                            low = PlacesLatLng(
                                GooglePlacesApiService.HCMC_MIN_LAT,
                                GooglePlacesApiService.HCMC_MIN_LNG
                            ),
                            high = PlacesLatLng(
                                GooglePlacesApiService.HCMC_MAX_LAT,
                                GooglePlacesApiService.HCMC_MAX_LNG
                            )
                        )
                    ),
                    includedRegionCodes = listOf("vn"),
                    languageCode = "vi"
                )
                val response = placesApiService.autocomplete(
                    apiKey = apiKeyProvider.getApiKey(),
                    request = req
                )
                val items = response.suggestions.mapNotNull { suggestion ->
                    val pred = suggestion.placePrediction ?: return@mapNotNull null
                    if (pred.placeId.isBlank()) return@mapNotNull null
                    val main = pred.structuredFormat?.mainText?.text?.takeIf { it.isNotBlank() }
                        ?: pred.text?.text?.substringBefore(",")?.trim().orEmpty()
                    val secondary = pred.structuredFormat?.secondaryText?.text?.takeIf { it.isNotBlank() }
                        ?: pred.text?.text.orEmpty()
                    if (main.isBlank()) return@mapNotNull null
                    PlacePredictionItem(
                        placeId = pred.placeId,
                        primaryText = main,
                        secondaryText = secondary,
                        source = PlaceSuggestionSource.GOOGLE_PLACES
                    )
                }.take(MAX_SUGGESTIONS)

                if (items.isNotEmpty()) {
                    val bundle = AddressSearchBundle(
                        items = items,
                        showPoweredByGoogle = true,
                        fallbackNotice = null
                    )
                    cacheResult(cacheKey, bundle)
                    return@withContext bundle
                }
            } catch (_: Exception) {
                // Fall through cleanly to OSM & Android Geocoder
            }
        }

        // Tier 3: Free OpenStreetMap Nominatim + Photon geocoding (no API key required)
        val mergedItems = ArrayList<PlacePredictionItem>(MAX_SUGGESTIONS)
        val seenCoords = HashSet<String>()

        fun addUnique(item: PlacePredictionItem) {
            if (mergedItems.size >= MAX_SUGGESTIONS) return
            val lat = item.lat ?: return
            val lng = item.lng ?: return
            if (!isInHcmcBounds(lat, lng)) return
            // ~30m spatial dedup key combined with normalized title
            val spatialKey = "${(lat * 3000.0).roundToInt()}_${(lng * 3000.0).roundToInt()}_${item.primaryText.lowercase(Locale.ROOT)}"
            if (seenCoords.add(spatialKey)) {
                mergedItems.add(item)
            }
        }

        val hasHouseNumber = trimmed.any { it.isDigit() }
        val scopedOsmQuery = appendHcmcContextIfNeeded(trimmed)

        if (hasHouseNumber) {
            queryNominatim(scopedOsmQuery).forEach(::addUnique)
            if (mergedItems.size < 3) {
                queryPhoton(trimmed).forEach(::addUnique)
            }
        } else {
            queryPhoton(trimmed).forEach(::addUnique)
            if (mergedItems.size < 3) {
                queryNominatim(scopedOsmQuery).forEach(::addUnique)
            }
        }

        // Tier 4: Platform Android Geocoder fallback (only when OSM returned no matches or offline)
        if (mergedItems.isEmpty()) {
            val fallbackResults = try {
                fallbackGeocoder.searchInHcmc(trimmed)
            } catch (_: Exception) {
                emptyList()
            }
            fallbackResults.forEachIndexed { idx, point ->
                addUnique(
                    PlacePredictionItem(
                        placeId = "geocoder_${point.lat}_${point.lng}_$idx",
                        primaryText = point.name,
                        secondaryText = point.address,
                        source = PlaceSuggestionSource.ANDROID_GEOCODER,
                        lat = point.lat,
                        lng = point.lng
                    )
                )
            }
        }

        val bundle = AddressSearchBundle(
            items = mergedItems,
            showPoweredByGoogle = false,
            fallbackNotice = if (mergedItems.isEmpty()) {
                "Không tìm thấy địa chỉ trực tuyến. Thử ghi rõ tên đường, quận hoặc bấm \"Chọn trên bản đồ\"."
            } else {
                null
            }
        )
        if (mergedItems.isNotEmpty()) {
            cacheResult(cacheKey, bundle)
        }
        bundle
    }

    /**
     * Resolves a selected prediction into concrete HCMC coordinates.
     * - For OSM / Android Geocoder results that already carry coordinates, returns immediately.
     * - For Google Places predictions, resolves via Place Details (consuming the session token).
     */
    suspend fun resolvePrediction(item: PlacePredictionItem): JourneyLocation.AddressPoint? {
        val lat = item.lat
        val lng = item.lng
        if (lat != null && lng != null && isInHcmcBounds(lat, lng)) {
            return JourneyLocation.AddressPoint(
                name = item.primaryText.ifBlank { item.secondaryText },
                address = item.secondaryText.ifBlank { item.primaryText },
                lat = lat,
                lng = lng
            )
        }
        return resolvePlaceDetails(item.placeId)
    }

    suspend fun resolvePlaceDetails(placeId: String): JourneyLocation.AddressPoint? = withContext(Dispatchers.IO) {
        if (!apiKeyProvider.isConfigured() || placeId.isBlank() ||
            placeId.startsWith("geocoder_") || placeId.startsWith("osm_")
        ) {
            return@withContext null
        }
        try {
            val token = sessionTokenManager.consumeTokenForDetails()
            val details = placesApiService.getPlaceDetails(
                placeId = placeId,
                sessionToken = token,
                apiKey = apiKeyProvider.getApiKey()
            )
            val loc = details.location ?: return@withContext null
            val name = details.displayName?.text?.takeIf { it.isNotBlank() }
                ?: details.formattedAddress.substringBefore(",").trim()
            JourneyLocation.AddressPoint(
                name = name.ifBlank { details.formattedAddress },
                address = details.formattedAddress,
                lat = loc.latitude,
                lng = loc.longitude
            )
        } catch (_: Exception) {
            sessionTokenManager.resetSession()
            null
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!apiKeyProvider.isConfigured()) return@withContext null
        try {
            val res = geocodingApiService.reverseGeocode(
                latLng = "$lat,$lng",
                language = "vi",
                apiKey = apiKeyProvider.getApiKey()
            )
            res.results.firstOrNull()?.formattedAddress?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun resetSession() {
        sessionTokenManager.resetSession()
    }

    private suspend fun queryPhoton(query: String): List<PlacePredictionItem> {
        val api = photonApiService ?: return emptyList()
        return try {
            val collection = api.search(query = query)
            collection.features.mapNotNull(::mapPhotonFeature)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun queryNominatim(query: String): List<PlacePredictionItem> {
        val api = nominatimApiService ?: return emptyList()
        return try {
            val places = api.search(query = query)
            places.mapNotNull(::mapNominatimPlace)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun mapPhotonFeature(feature: PhotonFeature): PlacePredictionItem? {
        val coords = feature.geometry?.coordinates ?: return null
        if (coords.size < 2) return null
        val lng = coords[0]
        val lat = coords[1]
        if (!isInHcmcBounds(lat, lng)) return null

        val p = feature.properties ?: return null
        val streetLine = listOfNotNull(
            p.housenumber?.takeIf { it.isNotBlank() },
            p.street?.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        val primary = p.name?.takeIf { it.isNotBlank() }
            ?: streetLine.takeIf { it.isNotBlank() }
            ?: return null

        val secondaryParts = linkedSetOf<String>()
        if (streetLine.isNotBlank() && !streetLine.equals(primary, ignoreCase = true)) {
            secondaryParts.add(streetLine)
        }
        p.locality?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }?.let(secondaryParts::add)
        p.district?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }?.let(secondaryParts::add)
        (p.city ?: p.county ?: p.state)?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
            ?.let(secondaryParts::add)

        val secondary = secondaryParts.joinToString(", ").ifBlank { "TP. Hồ Chí Minh" }
        val id = "osm_p_${p.osmType.orEmpty()}_${p.osmId ?: "${lat}_${lng}"}"
        return PlacePredictionItem(
            placeId = id,
            primaryText = primary,
            secondaryText = secondary,
            source = PlaceSuggestionSource.OSM_ADDRESS,
            lat = lat,
            lng = lng
        )
    }

    private fun mapNominatimPlace(place: NominatimPlaceDto): PlacePredictionItem? {
        val lat = place.lat.toDoubleOrNull() ?: return null
        val lng = place.lon.toDoubleOrNull() ?: return null
        if (!isInHcmcBounds(lat, lng)) return null

        val addr = place.address
        val streetLine = listOfNotNull(
            addr?.houseNumber?.takeIf { it.isNotBlank() },
            addr?.road?.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        val primary = place.name?.takeIf { it.isNotBlank() }
            ?: streetLine.takeIf { it.isNotBlank() }
            ?: place.displayName.substringBefore(",").trim().takeIf { it.isNotBlank() }
            ?: return null

        val secondaryParts = linkedSetOf<String>()
        if (streetLine.isNotBlank() && !streetLine.equals(primary, ignoreCase = true)) {
            secondaryParts.add(streetLine)
        }
        (addr?.quarter ?: addr?.suburb ?: addr?.neighbourhood)
            ?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
            ?.let(secondaryParts::add)
        (addr?.cityDistrict ?: addr?.district)
            ?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
            ?.let(secondaryParts::add)
        (addr?.city ?: addr?.town ?: addr?.state)
            ?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
            ?.let(secondaryParts::add)

        val secondary = if (secondaryParts.isNotEmpty()) {
            secondaryParts.joinToString(", ")
        } else {
            place.displayName.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals("Việt Nam", ignoreCase = true) && !it.all(Char::isDigit) }
                .take(4)
                .joinToString(", ")
                .ifBlank { "TP. Hồ Chí Minh" }
        }

        return PlacePredictionItem(
            placeId = "osm_n_${place.placeId}",
            primaryText = primary,
            secondaryText = secondary,
            source = PlaceSuggestionSource.OSM_ADDRESS,
            lat = lat,
            lng = lng
        )
    }

    private fun appendHcmcContextIfNeeded(query: String): String {
        val lower = query.lowercase(Locale.ROOT)
        return if (
            lower.contains("hồ chí minh") ||
            lower.contains("ho chi minh") ||
            lower.contains("tphcm") ||
            lower.contains("tp.hcm") ||
            lower.contains("sài gòn") ||
            lower.contains("sai gon")
        ) {
            query
        } else {
            "$query, Hồ Chí Minh"
        }
    }

    private fun isInHcmcBounds(lat: Double, lng: Double): Boolean {
        return lat.isFinite() && lng.isFinite() &&
            lat in GooglePlacesApiService.HCMC_MIN_LAT..GooglePlacesApiService.HCMC_MAX_LAT &&
            lng in GooglePlacesApiService.HCMC_MIN_LNG..GooglePlacesApiService.HCMC_MAX_LNG
    }

    private fun cacheResult(key: String, bundle: AddressSearchBundle) {
        synchronized(cacheLock) {
            sessionCache[key] = bundle
        }
    }

    companion object {
        private const val CACHE_CAPACITY = 40
        private const val MAX_SUGGESTIONS = 6
    }
}
