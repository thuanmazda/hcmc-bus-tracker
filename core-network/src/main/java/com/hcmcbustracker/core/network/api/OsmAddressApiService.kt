package com.hcmcbustracker.core.network.api

import com.hcmcbustracker.core.network.dto.NominatimPlaceDto
import com.hcmcbustracker.core.network.dto.PhotonFeatureCollection
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

/**
 * Free OpenStreetMap Photon autocomplete API scoped to Ho Chi Minh City.
 * Requires no API key and provides fast partial-prefix Vietnamese POI & street search.
 */
interface PhotonAddressApiService {

    @GET("api/")
    suspend fun search(
        @Query("q") query: String,
        @Query("lat") lat: Double = HCMC_CENTER_LAT,
        @Query("lon") lon: Double = HCMC_CENTER_LNG,
        @Query("bbox") bbox: String = HCMC_BBOX,
        @Query("limit") limit: Int = 6
    ): PhotonFeatureCollection

    companion object {
        const val BASE_URL = "https://photon.komoot.io/"
        const val HCMC_CENTER_LAT = 10.7769
        const val HCMC_CENTER_LNG = 106.7009
        // minLon,minLat,maxLon,maxLat
        const val HCMC_BBOX = "106.30,10.35,107.05,11.20"
    }
}

/**
 * Free OpenStreetMap Nominatim geocoding API scoped to Ho Chi Minh City.
 * Strong at Vietnamese house numbers, streets, alleys, wards, districts, and landmarks.
 * Respects Nominatim usage policy via explicit app User-Agent, debounce, and session caching.
 */
interface NominatimAddressApiService {

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("countrycodes") countryCodes: String = "vn",
        @Query("viewbox") viewbox: String = HCMC_VIEWBOX,
        @Query("bounded") bounded: Int = 1,
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 6,
        @Header("Accept-Language") acceptLanguage: String = "vi"
    ): List<NominatimPlaceDto>

    companion object {
        const val BASE_URL = "https://nominatim.openstreetmap.org/"
        // left(minLon),top(maxLat),right(maxLon),bottom(minLat)
        const val HCMC_VIEWBOX = "106.30,11.20,107.05,10.35"
    }
}
