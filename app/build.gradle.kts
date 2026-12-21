plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.explorer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.explorer"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
    }
}

// TUTAJ BYŁ BŁĄD - Dodano wymagany kontener dependencies
dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Biblioteki Jetpack Compose
    implementation("androidx.compose.ui:ui:1.6.7")
    implementation("androidx.compose.ui:ui-graphics:1.6.7")
    implementation("androidx.compose.ui:ui-tooling-preview:1.6.7")
    implementation("androidx.compose.material3:material3:1.2.1")

    // Bezpieczny odtwarzacz multimedialny od Google (ExoPlayer)
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    // Klient FTP / FTPS
    implementation("commons-net:commons-net:3.11.1")
    // Obsługa 7z, TAR, GZ, ISO oraz RAR
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")
    implementation("com.github.junrar:junrar:7.5.5")
    // Biblioteka 7-Zip-JBinding dla Rar5Helper.kt (RAR5, 7z, TAR, GZ, ISO)
    implementation("com.github.omicronapps:7-Zip-JBinding-4Android:Release-16.02-2.02")

    implementation("org.videolan.android:libvlc-all:3.6.0")
    // Tworzenie zaszyfrowanych archiwów ZIP (AES-256)
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    // Tworzenie obrazów ISO-9660 / Joliet
    implementation("com.github.stephenc.java-iso-tools:iso9660-writer:2.0.1")

}