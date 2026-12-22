import dev.detekt.gradle.Detekt
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult

class UnitTestTrailListener(private val trailFile: File) : TestListener {
    @Transient
    private var writer: BufferedWriter? = null

    override fun beforeSuite(suite: TestDescriptor) {
        if (suite.parent != null) return
        synchronized(this) {
            runCatching {
                writer?.close()
                trailFile.parentFile?.mkdirs()
                writer = BufferedWriter(OutputStreamWriter(FileOutputStream(trailFile, false), Charsets.UTF_8))
            }
        }
    }

    override fun afterSuite(suite: TestDescriptor, result: TestResult) {
        if (suite.parent != null) return
        synchronized(this) {
            runCatching {
                writer?.flush()
                writer?.close()
            }
            writer = null
        }
    }

    override fun beforeTest(testDescriptor: TestDescriptor) {
        if (testDescriptor.isComposite) return
        writeLine("${Instant.now()} START ${testId(testDescriptor)}")
    }

    override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {
        if (testDescriptor.isComposite) return
        val status = when (result.resultType) {
            TestResult.ResultType.SUCCESS -> "PASS"
            TestResult.ResultType.FAILURE -> "FAIL"
            TestResult.ResultType.SKIPPED -> "SKIP"
        }
        val elapsedMs = (result.endTime - result.startTime).coerceAtLeast(0L)
        writeLine("${Instant.now()} $status ${testId(testDescriptor)} ($elapsedMs ms)")
    }

    private fun testId(descriptor: TestDescriptor): String {
        val owner = descriptor.className ?: descriptor.parent?.name ?: "<unknown>"
        return "$owner#${descriptor.name}"
    }

    private fun writeLine(line: String) {
        synchronized(this) {
            runCatching {
                val active = writer ?: run {
                    trailFile.parentFile?.mkdirs()
                    BufferedWriter(OutputStreamWriter(FileOutputStream(trailFile, true), Charsets.UTF_8)).also {
                        writer = it
                    }
                }
                active.write(line)
                active.newLine()
                active.flush()
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kover)
}

android {
    namespace = "app.excoda"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.excoda"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.11.0"

        testInstrumentationRunner = "app.excoda.HiltTestRunner"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            optimization {
                enable = true
            }
        }
    }
    packaging {
        resources.excludes += "DebugProbesKt.bin"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        getByName("androidTest") {
            assets.directories.add("src/test/resources/fixtures")
        }
    }
}

detekt {
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

kover {
    reports {
        total {
            verify {
                onCheck = false
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set(output.versionName.map { "Excoda-$it.apk" })
        }
    }
}

tasks.withType<Detekt>().configureEach {
    autoCorrect = false
}

tasks.matching { it.name in setOf("detektDebug", "detektRelease") }.configureEach {
    dependsOn("ksp" + name.removePrefix("detekt") + "Kotlin")
}

val detektGatesOutsideCheck = setOf("detekt", "detektDebug", "detektRelease")

tasks.named("check") {
    dependsOn("detektMain")
    setDependsOn(
        dependsOn.filterNot { dependency ->
            when (dependency) {
                is String -> dependency in detektGatesOutsideCheck
                is Task -> dependency.name in detektGatesOutsideCheck
                is TaskProvider<*> -> dependency.name in detektGatesOutsideCheck
                else -> false
            }
        },
    )
}

tasks.withType<Test>().configureEach {
    inputs.file("$rootDir/config/detekt/detekt.yml")
    maxHeapSize = "2g"
    jvmArgs(
        "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED",
        "--enable-native-access=ALL-UNNAMED",
    )
    if (project.hasProperty("liveRegistra")) {
        systemProperty("excoda.live", "true")
    }
    val trailFile = layout.buildDirectory.file("test-results/$name/test-trail.log").get().asFile
    addTestListener(UnitTestTrailListener(trailFile))
}

tasks.matching { it.name.startsWith("connected") && it.name.endsWith("AndroidTest") }.configureEach {
    dependsOn("uninstallDebug", "uninstallDebugAndroidTest")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room3.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.zxing.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.material.kolor.material3)
    implementation(libs.multiplatform.markdown.renderer.m3)
    implementation(libs.reorderable)
    implementation(libs.smbj)
    implementation(files("libs/alphatab.aar"))
    implementation(libs.alphaskia.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.room3.compiler)
    detektPlugins(libs.detekt.ktlint.rules)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.espresso.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.mockwebserver3)
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.androidx.room3.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.kotest.assertions.core)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
