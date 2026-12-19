plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "uz.hamroh.agent"
    compileSdk = 34

    defaultConfig {
        applicationId = "uz.hamroh.agent"
        minSdk = 26          // Android 8+; ekran rasmi Android 11+ da qo'shimcha
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// Tashqi kutubxonalar yo'q: faqat Android'ning o'zi. Yig'ish oson va ishonchli.
dependencies { }
