package com.hcmcbustracker.feature.journey

import com.hcmcbustracker.core.network.api.GoogleApiKeyProvider
import com.hcmcbustracker.core.network.api.GoogleGeocodingApiService
import com.hcmcbustracker.core.network.api.GooglePlacesApiService
import com.hcmcbustracker.core.network.api.NominatimAddressApiService
import com.hcmcbustracker.core.network.api.PhotonAddressApiService
import com.hcmcbustracker.core.network.api.PlacesSessionTokenManager
import com.hcmcbustracker.core.network.dto.GoogleGeocodeResponse
import com.hcmcbustracker.core.network.dto.GoogleGeocodeResult
import com.hcmcbustracker.core.network.dto.NominatimAddressDto
import com.hcmcbustracker.core.network.dto.NominatimPlaceDto
import com.hcmcbustracker.core.network.dto.PhotonFeature
import com.hcmcbustracker.core.network.dto.PhotonFeatureCollection
import com.hcmcbustracker.core.network.dto.PhotonGeometry
import com.hcmcbustracker.core.network.dto.PhotonProperties
import com.hcmcbustracker.core.network.dto.PlaceDetailsResponse
import com.hcmcbustracker.core.network.dto.PlacePredictionDto
import com.hcmcbustracker.core.network.dto.PlacesAutocompleteResponse
import com.hcmcbustracker.core.network.dto.PlacesFormattableText
import com.hcmcbustracker.core.network.dto.PlacesLatLng
import com.hcmcbustracker.core.network.dto.PlacesLocalizedText
import com.hcmcbustracker.core.network.dto.PlacesStructuredFormat
import com.hcmcbustracker.core.network.dto.PlacesSuggestionDto
import com.hcmcbustracker.core.routing.model.JourneyLocation
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridAddressSearchRepositoryTest {

    @Test
    fun usesGooglePlacesWithSessionTokenAndPoweredByAttributionWhenConfigured() = runTest {
        val placesApi: GooglePlacesApiService = mockk()
        val geocodingApi: GoogleGeocodingApiService = mockk()
        val fallback: JourneyAddressGeocoder = mockk()
        val tokenManager = PlacesSessionTokenManager { "session-fixed" }
        val keyProvider = object : GoogleApiKeyProvider {
            override fun getApiKey(): String = "fake-configured-key"
        }

        coEvery { placesApi.autocomplete(any(), any(), any(), any(), any()) } returns PlacesAutocompleteResponse(
            suggestions = listOf(
                PlacesSuggestionDto(
                    placePrediction = PlacePredictionDto(
                        placeId = "ChIJabc",
                        text = PlacesFormattableText("268 Lý Thường Kiệt, Q10"),
                        structuredFormat = PlacesStructuredFormat(
                            mainText = PlacesFormattableText("268 Lý Thường Kiệt"),
                            secondaryText = PlacesFormattableText("Quận 10, TP.HCM")
                        )
                    )
                )
            )
        )
        coEvery { placesApi.getPlaceDetails("ChIJabc", "session-fixed", any(), any(), any(), any(), any()) } returns
            PlaceDetailsResponse(
                id = "ChIJabc",
                displayName = PlacesLocalizedText("ĐH Bách Khoa"),
                formattedAddress = "268 Lý Thường Kiệt, Q10, TP.HCM",
                location = PlacesLatLng(10.7721, 106.6579)
            )
        coEvery { geocodingApi.reverseGeocode(any(), any(), any()) } returns GoogleGeocodeResponse(
            status = "OK",
            results = listOf(GoogleGeocodeResult("p1", "1 Lê Lợi, Quận 1, TP.HCM"))
        )

        val repo = HybridAddressSearchRepository(placesApi, geocodingApi, keyProvider, tokenManager, fallback)
        val bundle = repo.searchAddressSuggestions("268 lý thường kiệt")
        assertTrue(bundle.showPoweredByGoogle)
        assertEquals(1, bundle.items.size)
        assertEquals(PlaceSuggestionSource.GOOGLE_PLACES, bundle.items.first().source)

        val resolved = repo.resolvePlaceDetails("ChIJabc")
        assertNotNull(resolved)
        assertEquals(10.7721, resolved!!.lat, 1e-4)
        coVerify(exactly = 0) { fallback.searchInHcmc(any()) }

        assertEquals("1 Lê Lợi, Quận 1, TP.HCM", repo.reverseGeocode(10.772, 106.698))
    }

    @Test
    fun fallsBackGracefullyToAndroidGeocoderWhenKeyMissingOrPlacesThrows() = runTest {
        val placesApi: GooglePlacesApiService = mockk()
        val geocodingApi: GoogleGeocodingApiService = mockk()
        val fallback: JourneyAddressGeocoder = mockk()
        coEvery { fallback.searchInHcmc("chợ bến thành") } returns listOf(
            JourneyLocation.AddressPoint("Chợ Bến Thành", "Lê Lợi, Q1", 10.7725, 106.6980)
        )

        val noKeyRepo = HybridAddressSearchRepository(
            placesApi, geocodingApi,
            object : GoogleApiKeyProvider { override fun getApiKey(): String = "" },
            PlacesSessionTokenManager(),
            fallback
        )
        val bundle1 = noKeyRepo.searchAddressSuggestions("chợ bến thành")
        assertFalse(bundle1.showPoweredByGoogle)
        assertEquals(PlaceSuggestionSource.ANDROID_GEOCODER, bundle1.items.first().source)

        coEvery { placesApi.autocomplete(any(), any(), any(), any(), any()) } throws RuntimeException("HTTP 429")
        val errorRepo = HybridAddressSearchRepository(
            placesApi, geocodingApi,
            object : GoogleApiKeyProvider { override fun getApiKey(): String = "k" },
            PlacesSessionTokenManager(),
            fallback
        )
        val bundle2 = errorRepo.searchAddressSuggestions("chợ bến thành")
        assertFalse(bundle2.showPoweredByGoogle)
        assertEquals(1, bundle2.items.size)

        // Android Geocoder predictions must carry lat/lng and resolve directly instead of returning null
        val geocoderItem = bundle1.items.first()
        assertNotNull(geocoderItem.lat)
        assertNotNull(geocoderItem.lng)
        val resolved = noKeyRepo.resolvePrediction(geocoderItem)
        assertNotNull(resolved)
        assertEquals(10.7725, resolved!!.lat, 1e-4)
        assertEquals(106.6980, resolved.lng, 1e-4)
    }

    @Test
    fun usesOsmNominatimForHouseNumbersAndCachesResultsWithoutGoogleKey() = runTest {
        val placesApi: GooglePlacesApiService = mockk()
        val geocodingApi: GoogleGeocodingApiService = mockk()
        val fallback: JourneyAddressGeocoder = mockk()
        val photonApi: PhotonAddressApiService = mockk()
        val nominatimApi: NominatimAddressApiService = mockk()

        coEvery {
            nominatimApi.search(
                query = any(),
                format = any(),
                countryCodes = any(),
                viewbox = any(),
                bounded = any(),
                addressDetails = any(),
                limit = any(),
                acceptLanguage = any()
            )
        } returns listOf(
            NominatimPlaceDto(
                placeId = 101L,
                lat = "10.7721",
                lon = "106.6579",
                name = "Đại học Bách Khoa TP.HCM",
                displayName = "268 Lý Thường Kiệt, Phường 14, Quận 10, TP.HCM",
                address = NominatimAddressDto(
                    houseNumber = "268",
                    road = "Lý Thường Kiệt",
                    suburb = "Phường 14",
                    cityDistrict = "Quận 10",
                    city = "TP.HCM"
                )
            ),
            // Out-of-HCMC coordinate should be filtered out
            NominatimPlaceDto(
                placeId = 102L,
                lat = "21.0285",
                lon = "105.8542",
                name = "Hà Nội",
                displayName = "268 Lý Thường Kiệt, Hà Nội"
            )
        )

        val repo = HybridAddressSearchRepository(
            placesApiService = placesApi,
            geocodingApiService = geocodingApi,
            apiKeyProvider = object : GoogleApiKeyProvider { override fun getApiKey(): String = "" },
            sessionTokenManager = PlacesSessionTokenManager(),
            fallbackGeocoder = fallback,
            photonApiService = photonApi,
            nominatimApiService = nominatimApi
        )

        val first = repo.searchAddressSuggestions("268 Lý Thường Kiệt")
        assertFalse(first.showPoweredByGoogle)
        assertEquals(1, first.items.size)
        val item = first.items.first()
        assertEquals(PlaceSuggestionSource.OSM_ADDRESS, item.source)
        assertEquals(10.7721, item.lat!!, 1e-4)
        assertEquals(106.6579, item.lng!!, 1e-4)

        // Second lookup hits in-memory LRU cache (0 additional network calls)
        val cached = repo.searchAddressSuggestions("268 lý thường kiệt")
        assertEquals(first.items, cached.items)
        coVerify(exactly = 1) { nominatimApi.search(any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { fallback.searchInHcmc(any()) }

        // Direct coordinate resolution succeeds immediately
        val resolved = repo.resolvePrediction(item)
        assertNotNull(resolved)
        assertEquals(10.7721, resolved!!.lat, 1e-4)
        assertEquals(106.6579, resolved.lng, 1e-4)
    }

    @Test
    fun usesOsmPhotonForLandmarksAndFiltersOutOfHcmcBounds() = runTest {
        val placesApi: GooglePlacesApiService = mockk()
        val geocodingApi: GoogleGeocodingApiService = mockk()
        val fallback: JourneyAddressGeocoder = mockk()
        val photonApi: PhotonAddressApiService = mockk()
        val nominatimApi: NominatimAddressApiService = mockk()

        coEvery {
            photonApi.search(
                query = any(),
                lat = any(),
                lon = any(),
                bbox = any(),
                limit = any()
            )
        } returns PhotonFeatureCollection(
            features = listOf(
                PhotonFeature(
                    geometry = PhotonGeometry(coordinates = listOf(106.6596, 10.7579)),
                    properties = PhotonProperties(
                        osmId = 555L,
                        name = "Bệnh viện Chợ Rẫy",
                        housenumber = "201B",
                        street = "Nguyễn Chí Thanh",
                        district = "Quận 5",
                        city = "TP.HCM"
                    )
                ),
                PhotonFeature(
                    geometry = PhotonGeometry(coordinates = listOf(108.2022, 16.0544)),
                    properties = PhotonProperties(osmId = 999L, name = "Đà Nẵng POI")
                )
            )
        )

        val repo = HybridAddressSearchRepository(
            placesApiService = placesApi,
            geocodingApiService = geocodingApi,
            apiKeyProvider = object : GoogleApiKeyProvider { override fun getApiKey(): String = "" },
            sessionTokenManager = PlacesSessionTokenManager(),
            fallbackGeocoder = fallback,
            photonApiService = photonApi,
            nominatimApiService = nominatimApi
        )

        val bundle = repo.searchAddressSuggestions("Bệnh viện Chợ Rẫy")
        assertEquals(1, bundle.items.size)
        val item = bundle.items.first()
        assertEquals(PlaceSuggestionSource.OSM_ADDRESS, item.source)
        assertEquals("Bệnh viện Chợ Rẫy", item.primaryText)
        assertEquals(10.7579, item.lat!!, 1e-4)
        assertEquals(106.6596, item.lng!!, 1e-4)
    }
}
