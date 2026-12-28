plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.anthorum.bluetoothtest"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.anthorum.bluetoothtest"
        minSdk = 29 // the first Android with Low Energy channels (L2CAP)
        targetSdk = 34
        versionCode = 1
        versionName = "1"
    }
    signingConfigs {
        // CI makes the key; without it the release build stays unsigned.
        System.getenv("TEST_KEYSTORE")?.let { path ->
            create("test") {
                storeFile = file(path)
                storePassword = "bluetooth-test"
                keyAlias = "test"
                keyPassword = "bluetooth-test"
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("test")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
