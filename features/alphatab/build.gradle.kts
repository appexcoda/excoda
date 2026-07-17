plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.excoda.features.alphatab"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
        consumerProguardFiles("src/main/rules/consumer-rules.pro")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)
    ksp(libs.metadata.fix)
    implementation(libs.okhttp)
    implementation(libs.retrofit)

    implementation(files("libs/alphatab.aar"))
    implementation(libs.alphaskia)
    implementation(libs.alphaskia.android)

    implementation(project(":core:launcher-api"))
    implementation(project(":core:facegestures"))
    implementation(project(":core:fab"))
    implementation(project(":core:logging"))
    implementation(project(":core:settings"))
    implementation(project(":core:annotations"))
    implementation(project(":core:reader"))
    implementation(project(":features:registra"))
}
