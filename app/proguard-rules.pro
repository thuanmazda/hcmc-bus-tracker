# HCMC Bus Tracker v1.2.1 Proguard / R8 Configuration

# Kotlin Serialization (EBMS, Google Places, GitHub Updater Manifest)
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, EnclosingMethod
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class * {
    *** Companion;
}
-keepclassmembers @kotlinx.serialization.Serializable class * {
    *** Companion;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep @kotlinx.serialization.Serializable class com.hcmcbustracker.** { *; }
-keep,includedescriptorclasses class com.hcmcbustracker.**$$serializer { *; }

# Retrofit & OkHttp
-dontwarn okio.**
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-keep class okhttp3.** { *; }
-keep interface com.hcmcbustracker.core.network.api.** { *; }

# Room Database (v5 entities & migrations)
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.hcmcbustracker.core.database.entity.** { *; }
-dontwarn androidx.room.paging.**

# WorkManager + HiltWorker
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep @androidx.hilt.work.HiltWorker class * {
    @androidx.inject.Inject <init>(...);
}
-keepnames @androidx.hilt.work.HiltWorker class *
-keep class * implements androidx.work.Configuration$Provider { *; }

# MapLibre Native SDK
-keep class org.maplibre.android.** { *; }
-keep interface org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# Google Play Services Location
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# Dagger / Hilt
-keep class * extends androidx.lifecycle.ViewModel
# Guard against R8 full-mode replacing unused @Inject constructor params with null before Intrinsics.checkNotNullParameter
-keepclassmembers class com.hcmcbustracker.** {
    @javax.inject.Inject <init>(...);
}
-keepclassmembers class com.hcmcbustracker.feature.journey.HybridAddressSearchRepository { *; }
