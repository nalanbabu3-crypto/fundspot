plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.fundspot.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fundspot.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
        // Live app address. Changes pushed to docs/index.html on GitHub show up here.
        buildConfigField("String", "APP_URL", "\"https://nalanbabu3-crypto.github.io/fundspot/\"")
    }

    buildFeatures { buildConfig = true }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.webkit:webkit:1.12.1")
}
