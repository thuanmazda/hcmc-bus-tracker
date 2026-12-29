package com.hcmcbustracker.core.network.api

import com.hcmcbustracker.core.network.BuildConfig
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the Google Maps Platform API key from BuildConfig (populated from local.properties
 * or CI environment variable `HCMC_GOOGLE_MAPS_API_KEY`). Returns empty string when unconfigured
 * so the app seamlessly falls back to Room FTS5 + Android Geocoder.
 */
interface GoogleApiKeyProvider {
    fun getApiKey(): String
    fun isConfigured(): Boolean = getApiKey().isNotBlank()
}

@Singleton
class BuildConfigGoogleApiKeyProvider @Inject constructor() : GoogleApiKeyProvider {
    override fun getApiKey(): String = BuildConfig.GOOGLE_MAPS_API_KEY.trim()
}

/**
 * Manages UUID session tokens for Google Places API (New) billing efficiency.
 *
 * Rules:
 * - Multiple autocomplete calls in one typing session share the SAME token.
 * - Calling `consumeToken()` upon Place Details selection (or clearing input) ends the session
 *   and forces a fresh UUID for the next search.
 */
@Singleton
class PlacesSessionTokenManager(
    private val tokenFactory: () -> String = { UUID.randomUUID().toString() }
) {
    @Inject
    constructor() : this(tokenFactory = { UUID.randomUUID().toString() })

    private val lock = Any()
    private var activeToken: String? = null

    fun currentOrCreateToken(): String = synchronized(lock) {
        val existing = activeToken
        if (existing != null) return existing
        val created = tokenFactory()
        activeToken = created
        created
    }

    /** Returns the active token for Place Details and immediately invalidates it for the next session. */
    fun consumeTokenForDetails(): String = synchronized(lock) {
        val token = activeToken ?: tokenFactory()
        activeToken = null
        token
    }

    fun resetSession() = synchronized(lock) {
        activeToken = null
    }
}
