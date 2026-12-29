package com.hcmcbustracker.core.network.di

import com.hcmcbustracker.core.network.api.BuildConfigGoogleApiKeyProvider
import com.hcmcbustracker.core.network.api.EbmsApiService
import com.hcmcbustracker.core.network.api.GoogleApiKeyProvider
import com.hcmcbustracker.core.network.api.GoogleGeocodingApiService
import com.hcmcbustracker.core.network.api.GooglePlacesApiService
import com.hcmcbustracker.core.network.api.NominatimAddressApiService
import com.hcmcbustracker.core.network.api.PhotonAddressApiService
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkBindingsModule {
    @Binds
    @Singleton
    abstract fun bindGoogleApiKeyProvider(
        impl: BuildConfigGoogleApiKeyProvider
    ): GoogleApiKeyProvider
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            // Basic metadata logging, strictly avoiding request/response body or API key logging
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("X-Goog-Api-Key")
        }

        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("User-Agent", "HCMCBusTracker/1.3.1 (Android; com.hcmcbustracker.app)")
                .header("Accept", "application/json")
            if (original.url.encodedPath.contains("/prediction/", ignoreCase = true)) {
                builder.header("Cache-Control", "no-cache")
            }
            chain.proceed(builder.build())
        }

        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(headerInterceptor)
            .addInterceptor(loggingInterceptor)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(EbmsApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    @Named("googlePlaces")
    fun provideGooglePlacesRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(GooglePlacesApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    @Named("googleGeocoding")
    fun provideGoogleGeocodingRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(GoogleGeocodingApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    @Named("photonAddress")
    fun providePhotonRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(PhotonAddressApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    @Named("nominatimAddress")
    fun provideNominatimRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val contentType = "application/json; charset=utf-8".toMediaType()
        return Retrofit.Builder()
            .baseUrl(NominatimAddressApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideEbmsApiService(retrofit: Retrofit): EbmsApiService {
        return retrofit.create(EbmsApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideGooglePlacesApiService(
        @Named("googlePlaces") retrofit: Retrofit
    ): GooglePlacesApiService {
        return retrofit.create(GooglePlacesApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideGoogleGeocodingApiService(
        @Named("googleGeocoding") retrofit: Retrofit
    ): GoogleGeocodingApiService {
        return retrofit.create(GoogleGeocodingApiService::class.java)
    }

    @Provides
    @Singleton
    fun providePhotonAddressApiService(
        @Named("photonAddress") retrofit: Retrofit
    ): PhotonAddressApiService {
        return retrofit.create(PhotonAddressApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideNominatimAddressApiService(
        @Named("nominatimAddress") retrofit: Retrofit
    ): NominatimAddressApiService {
        return retrofit.create(NominatimAddressApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideNetworkMonitor(
        @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context
    ): com.hcmcbustracker.core.network.monitor.NetworkMonitor {
        return com.hcmcbustracker.core.network.monitor.ConnectivityManagerNetworkMonitor(context)
    }
}
