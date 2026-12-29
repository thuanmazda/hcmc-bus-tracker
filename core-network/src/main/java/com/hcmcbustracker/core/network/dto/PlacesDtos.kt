package com.hcmcbustracker.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// -----------------------------------------------------------------------------
// Google Places API (New) — Essentials-tier minimal DTOs
// -----------------------------------------------------------------------------

@Serializable
data class PlacesAutocompleteRequest(
    val input: String,
    val sessionToken: String,
    val locationRestriction: PlacesLocationRestriction,
    val includedRegionCodes: List<String> = listOf("vn"),
    val languageCode: String = "vi"
)

@Serializable
data class PlacesLocationRestriction(
    val rectangle: PlacesRectangle
)

@Serializable
data class PlacesRectangle(
    val low: PlacesLatLng,
    val high: PlacesLatLng
)

@Serializable
data class PlacesLatLng(
    val latitude: Double,
    val longitude: Double
)

@Serializable
data class PlacesAutocompleteResponse(
    val suggestions: List<PlacesSuggestionDto> = emptyList()
)

@Serializable
data class PlacesSuggestionDto(
    val placePrediction: PlacePredictionDto? = null
)

@Serializable
data class PlacePredictionDto(
    val place: String? = null,
    val placeId: String = "",
    val text: PlacesFormattableText? = null,
    val structuredFormat: PlacesStructuredFormat? = null
)

@Serializable
data class PlacesStructuredFormat(
    val mainText: PlacesFormattableText? = null,
    val secondaryText: PlacesFormattableText? = null
)

@Serializable
data class PlacesFormattableText(
    val text: String = ""
)

@Serializable
data class PlaceDetailsResponse(
    val id: String = "",
    val displayName: PlacesLocalizedText? = null,
    val formattedAddress: String = "",
    val location: PlacesLatLng? = null
)

@Serializable
data class PlacesLocalizedText(
    val text: String = "",
    val languageCode: String? = null
)

// -----------------------------------------------------------------------------
// Google Geocoding API (Reverse Geocoding) DTOs
// -----------------------------------------------------------------------------

@Serializable
data class GoogleGeocodeResponse(
    val status: String = "",
    val results: List<GoogleGeocodeResult> = emptyList()
)

@Serializable
data class GoogleGeocodeResult(
    @SerialName("place_id") val placeId: String = "",
    @SerialName("formatted_address") val formattedAddress: String = ""
)
