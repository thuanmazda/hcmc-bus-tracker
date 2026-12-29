package com.hcmcbustracker.core.network.api

import com.hcmcbustracker.core.network.dto.PlacesLatLng
import com.hcmcbustracker.core.network.dto.PlacesLocationRestriction
import com.hcmcbustracker.core.network.dto.PlacesRectangle
import com.hcmcbustracker.core.network.dto.PlacesAutocompleteRequest
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

class PlacesSessionTokenAndApiTest {

    private lateinit var server: MockWebServer
    private lateinit var service: GooglePlacesApiService
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        service = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GooglePlacesApiService::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun sessionTokenReusedAcrossAutocompleteAndRotatedAfterDetails() {
        var counter = 0
        val manager = PlacesSessionTokenManager { "token-${++counter}" }

        val t1 = manager.currentOrCreateToken()
        val t2 = manager.currentOrCreateToken()
        assertEquals("token-1", t1)
        assertEquals(t1, t2)

        val consumed = manager.consumeTokenForDetails()
        assertEquals("token-1", consumed)

        val next = manager.currentOrCreateToken()
        assertNotEquals(t1, next)
        assertEquals("token-2", next)
    }

    @Test
    fun autocompleteAndDetailsSendEssentialsFieldMaskAndHcmcBounds() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "suggestions": [
                        {
                          "placePrediction": {
                            "placeId": "ChIJ123",
                            "text": { "text": "268 Lý Thường Kiệt, Quận 10, TP.HCM" },
                            "structuredFormat": {
                              "mainText": { "text": "268 Lý Thường Kiệt" },
                              "secondaryText": { "text": "Quận 10, TP.HCM" }
                            }
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "ChIJ123",
                      "displayName": { "text": "Đại học Bách Khoa TP.HCM", "languageCode": "vi" },
                      "formattedAddress": "268 Lý Thường Kiệt, Phường 14, Quận 10, TP.HCM",
                      "location": { "latitude": 10.7721, "longitude": 106.6579 }
                    }
                    """.trimIndent()
                )
        )

        val req = PlacesAutocompleteRequest(
            input = "268 ly thuong kiet",
            sessionToken = "sess-abc",
            locationRestriction = PlacesLocationRestriction(
                rectangle = PlacesRectangle(
                    low = PlacesLatLng(GooglePlacesApiService.HCMC_MIN_LAT, GooglePlacesApiService.HCMC_MIN_LNG),
                    high = PlacesLatLng(GooglePlacesApiService.HCMC_MAX_LAT, GooglePlacesApiService.HCMC_MAX_LNG)
                )
            )
        )
        val autoRes = service.autocomplete(apiKey = "test-key", request = req)
        assertEquals(1, autoRes.suggestions.size)
        assertEquals("ChIJ123", autoRes.suggestions.first().placePrediction?.placeId)

        val recordedAuto = server.takeRequest()
        assertEquals("/v1/places:autocomplete", recordedAuto.path)
        assertEquals("test-key", recordedAuto.getHeader("X-Goog-Api-Key"))
        assertEquals(GooglePlacesApiService.AUTOCOMPLETE_FIELD_MASK, recordedAuto.getHeader("X-Goog-FieldMask"))
        val body = recordedAuto.body.readUtf8()
        assertTrue(body.contains("\"sessionToken\":\"sess-abc\""))
        assertTrue(body.contains("\"10.35\"") || body.contains("10.35"))

        val details = service.getPlaceDetails(
            placeId = "ChIJ123",
            sessionToken = "sess-abc",
            apiKey = "test-key"
        )
        assertEquals(10.7721, details.location!!.latitude, 1e-4)
        val recordedDetails = server.takeRequest()
        assertTrue(recordedDetails.path!!.startsWith("/v1/places/ChIJ123?sessionToken=sess-abc"))
        assertEquals(GooglePlacesApiService.DETAILS_FIELD_MASK, recordedDetails.getHeader("X-Goog-FieldMask"))
        assertTrue("Must NOT request expensive atmosphere fields", !recordedDetails.getHeader("X-Goog-FieldMask")!!.contains("review"))
    }
}
