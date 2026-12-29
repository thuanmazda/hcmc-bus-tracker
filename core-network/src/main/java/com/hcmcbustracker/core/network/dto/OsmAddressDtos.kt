package com.hcmcbustracker.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// -----------------------------------------------------------------------------
// OpenStreetMap Photon (Komoot) GeoJSON Autocomplete DTOs (free, no API key)
// -----------------------------------------------------------------------------

@Serializable
data class PhotonFeatureCollection(
    val features: List<PhotonFeature> = emptyList()
)

@Serializable
data class PhotonFeature(
    val geometry: PhotonGeometry? = null,
    val properties: PhotonProperties? = null
)

@Serializable
data class PhotonGeometry(
    // GeoJSON order: [longitude, latitude]
    val coordinates: List<Double> = emptyList()
)

@Serializable
data class PhotonProperties(
    @SerialName("osm_id") val osmId: Long? = null,
    @SerialName("osm_type") val osmType: String? = null,
    val name: String? = null,
    val housenumber: String? = null,
    val street: String? = null,
    val locality: String? = null,
    val district: String? = null,
    val city: String? = null,
    val county: String? = null,
    val state: String? = null,
    val countrycode: String? = null
)

// -----------------------------------------------------------------------------
// OpenStreetMap Nominatim Search DTOs (authoritative Vietnamese street numbers)
// -----------------------------------------------------------------------------

@Serializable
data class NominatimPlaceDto(
    @SerialName("place_id") val placeId: Long = 0L,
    val lat: String = "",
    val lon: String = "",
    val name: String? = null,
    @SerialName("display_name") val displayName: String = "",
    val address: NominatimAddressDto? = null
)

@Serializable
data class NominatimAddressDto(
    @SerialName("house_number") val houseNumber: String? = null,
    val road: String? = null,
    val suburb: String? = null,
    val quarter: String? = null,
    val neighbourhood: String? = null,
    @SerialName("city_district") val cityDistrict: String? = null,
    val district: String? = null,
    val city: String? = null,
    val town: String? = null,
    val state: String? = null
)
