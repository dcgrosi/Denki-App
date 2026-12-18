plugins {
    id("com.android.application")
}

android {
    namespace = "org.groteck.luna.stage0"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "org.groteck.luna.stage0"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.0.0-stage0"
    }
}
