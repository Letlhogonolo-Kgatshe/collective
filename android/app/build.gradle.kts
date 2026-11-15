import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services")
    id("kotlin-parcelize")
}

// Local, per-machine overrides (never committed - see local.properties.example)
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localOrGradleProp(key: String, default: String): String =
    (localProperties.getProperty(key) ?: project.findProperty(key) as String?) ?: default

android {
    namespace = "com.collective.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.collective.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Accounts that see the admin/user-directory entry. Must match
        // isAdmin() in firestore.rules (repo root) - the rules enforce it,
        // this only decides whether the menu entry is shown.
        buildConfigField(
            "String",
            "ADMIN_EMAILS",
            "\"${localOrGradleProp("COLLECTIVE_ADMIN_EMAILS", "")}\""
        )

        // The deployed backend that sends push notifications (POST /api/notify), e.g.
        // https://collective-api.onrender.com/ - blank turns push sending off.
        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"${localOrGradleProp("COLLECTIVE_API_URL", "")}\""
        )
    }

    // Release signing: the keystore and its passwords stay on this machine, in
    // local.properties (never committed) - see local.properties.example. With
    // no keystore configured, assembleRelease still builds an unsigned APK.
    val releaseKeystore = localOrGradleProp("COLLECTIVE_KEYSTORE_FILE", "")
    signingConfigs {
        if (releaseKeystore.isNotBlank()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = localOrGradleProp("COLLECTIVE_KEYSTORE_PASSWORD", "")
                keyAlias = localOrGradleProp("COLLECTIVE_KEY_ALIAS", "")
                keyPassword = localOrGradleProp("COLLECTIVE_KEY_PASSWORD", "")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // Note: This changes the package name to com.collective.app.debug.
            // Ensure this package is also registered in your Firebase project.
            applicationIdSuffix = ".debug"
        }
        release {
            if (releaseKeystore.isNotBlank()) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

kapt {
    correctErrorTypes = true
}

dependencies {
    // Core / Compose
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.core:core-ktx:1.13.1")
    // The system launch splash (Android 12+ style on every version), so the app shows one splash, not two
    implementation("androidx.core:core-splashscreen:1.0.1")
    // Per-app language switching (Settings -> Language): AppCompatDelegate.setApplicationLocales
    implementation("androidx.appcompat:appcompat:1.7.0")
    // Material Components (XML themes.xml parent - Theme.Material3.DayNight.NoActionBar);
    // distinct from androidx.compose.material3 which only covers Compose UI.
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Hilt (dependency injection)
    implementation("com.google.dagger:hilt-android:2.51.1")
    kapt("com.google.dagger:hilt-android-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // Firebase is the whole backend: Auth (email/password + Google SSO),
    // Firestore (all app data, with on-device persistence for Offline Mode)
    // and Cloud Messaging.
    // Pinned below 34.x: newer firebase-auth/-firestore/-messaging releases carry
    // Kotlin metadata that Hilt 2.51.1's bundled kotlinx-metadata-jvm (kapt) can't
    // read (max supported metadata version 2.1.0), breaking Hilt's annotation
    // processor. Revisit alongside a Hilt/Dagger upgrade if bumping further.
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")

    // Google SSO through Credential Manager (replaces the deprecated
    // GoogleSignIn API from play-services-auth).
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // OpenStreetMap (Replaced Google Maps)
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // Biometric authentication
    implementation("androidx.biometric:biometric:1.1.0")

    // DataStore (settings / theme / language preference)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Coil (image loading for avatars/service images)
    implementation("io.coil-kt:coil-compose:2.6.0")

    // WorkManager: departure reminders that fire even when the app is closed
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Retrofit + Gson for location search (Photon API)
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")

    // Unit tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("app.cash.turbine:turbine:1.1.0")
    testImplementation("io.mockk:mockk:1.13.11")
    testImplementation("com.google.truth:truth:1.4.4")
    testImplementation("androidx.arch.core:core-testing:2.2.0")

    // Instrumented tests
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.02"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
