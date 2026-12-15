# FragWeather release rules (R8: isMinifyEnabled + isShrinkResources).
# Targeted keeps only — do not blanket-keep the whole app.

# --- Room: entities, DAOs, migrations, generated database impls ---
# Room instantiates the generated impl and reflects over entity fields/DAO
# methods; our whole data package is small and reflection-adjacent.
-keep class com.fragweather.app.data.** { *; }
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keepclassmembers class * {
    @androidx.room.Entity <fields>;
    @androidx.room.Dao <methods>;
}
-dontwarn androidx.room.paging.**

# --- Room migrations are referenced by class from FragWeatherDatabase.MIGRATIONS ---
-keep class com.fragweather.app.data.WardrobeDatabaseKt { *; }

# --- Data models read via SQLite Cursor / org.json (field-name safety) ---
# Perfume/WardrobeItem are covered by the data-package keep above.
# Weather is parsed field-by-field with org.json (no serialization lib),
# but keep it anyway: cheap, and protects any reflective access.
-keep class com.fragweather.app.data.Weather { *; }
-keep class com.fragweather.app.data.WeightedTerm { *; }

# --- Offline community calibration models (org.json field access) ---
-keep class com.fragweather.app.scoring.CommunityBottle { *; }
-keep class com.fragweather.app.scoring.CommunityCombo { *; }
-keep class com.fragweather.app.scoring.CommunityCalibration { *; }
-keep class com.fragweather.app.scoring.CommunityCalibrationLoader { *; }

# --- Open-Meteo networking ---
# The app uses plain HttpURLConnection + org.json, NOT Retrofit, so no
# Retrofit keeps are required today. The standard Retrofit block below is
# inert while the dependency is absent; it is kept here so that if Retrofit
# is ever introduced, its reflection-heavy service interfaces survive R8.
-keepattributes Signature
-keepattributes *Annotation*
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**

# --- SQLite / AndroidX persistence internals accessed reflectively ---
-keep class androidx.sqlite.db.** { *; }
-dontwarn androidx.datastore.**

# --- Play Services Location (AAR consumer rules should cover most; belt-and-braces) ---
-dontwarn com.google.android.gms.location.**
-keep class com.google.android.gms.location.FusedLocationProviderClient { *; }

# --- Strip debug/verbose/info logging in release (assumenosideeffects) ---
# The app currently has zero android.util.Log call sites; this keeps it that
# way in shipped builds even if logging is added later. w/e are kept.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
