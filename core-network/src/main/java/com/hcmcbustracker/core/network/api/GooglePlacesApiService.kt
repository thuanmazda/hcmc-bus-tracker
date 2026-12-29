package com.hcmcbustracker.core.network.api

import com.hcmcbustracker.core.network.dto.GoogleGeocodeResponse
import com.hcmcbustracker.core.network.dto.PlaceDetailsResponse
import com.hcmcbustracker.core.network.dto.PlacesAutocompleteRequest
import com.hcmcbustracker.core.network.dto.PlacesAutocompleteResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Google Places API (New) Retrofit service restricted to Essentials-tier FieldMasks.
 * Session tokens group autocomplete keystrokes + 1 Place Details call into a single billed session.
 */
interface GooglePlacesApiService {

    @POST("v1/places:autocomplete")
    suspend fun autocomplete(
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = AUTOCOMPLETE_FIELD_MASK,
        @Header("X-Android-Package") androidPackage: String? = null,
        @Header("X-Android-Cert") androidCertSha1: String? = null,
        @Body request: PlacesAutocompleteRequest
    ): PlacesAutocompleteResponse

    @GET("v1/places/{placeId}")
    suspend fun getPlaceDetails(
        @Path("placeId") placeId: String,
        @Query("sessionToken") sessionToken: String,
        @Query("languageCode") languageCode: String = "vi",
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = DETAILS_FIELD_MASK,
        @Header("X-Android-Package") androidPackage: String? = null,
        @Header("X-Android-Cert") androidCertSha1: String? = null
    ): PlaceDetailsResponse

    companion object {
        const val BASE_URL = "https://places.googleapis.com/"
        const val AUTOCOMPLETE_FIELD_MASK =
            "suggestions.placePrediction.placeId,suggestions.placePrediction.text,suggestions.placePrediction.structuredFormat"
        const val DETAILS_FIELD_MASK = "id,displayName,formattedAddress,location"

        // HCMC bounding box matching existing geocoder region bounds
        const val HCMC_MIN_LAT = 10.35
        const val HCMC_MAX_LAT = 11.20
        const val HCMC_MIN_LNG = 106.30
        const val HCMC_MAX_LNG = 107.05
    }
}

interface GoogleGeocodingApiService {

    @GET("maps/api/geocode/json")
    suspend fun reverseGeocode(
        @Query("latlng") latLng: String,
        @Query("language") language: String = "vi",
        @Query("key") apiKey: String
    ): GoogleGeocodeResponse

    companion object {
        const val BASE_URL = "https://maps.googleapis.com/"
    }
}
