plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.excoda.core.logging"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    // No external dependencies
}