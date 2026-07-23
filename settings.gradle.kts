pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Excoda"

include(
    ":app",
    ":core:ui",
    ":core:facegestures",
    ":core:fab",
    ":core:launcher-api",
    ":core:logging",
    ":core:settings",
    ":core:annotations",
    ":core:reader",
    ":features:sync",
    ":features:alphatab",
    ":features:pdf",
    ":features:registra"
)
