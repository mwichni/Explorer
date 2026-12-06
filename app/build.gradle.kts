plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android") version "2.0.0"
    // Nowy, oficjalny plugin Compose wymagany dla Kotlina 2.0+
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.0"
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
    // UWAGA: Sekcja composeOptions i stara linijka kotlinCompilerExtensionVersion 
    // zostały stąd całkowicie usunięte, ponieważ nowy plugin automatycznie dba o wersje!
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("androidx.compose.ui:ui:1.6.7")
    implementation("androidx.compose.ui:ui-graphics:1.6.7")
    implementation("androidx.compose.ui:ui-tooling-preview:1.6.7")
    implementation("androidx.compose.material3:material3:1.2.1")

    // TEST: Trzymamy LibVLC wyłączone na czas weryfikacji freeze ekranu
    // implementation("org.videolan.android:libvlc-all:3.6.0")
}
