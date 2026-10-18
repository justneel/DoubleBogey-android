plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.maphack.doublebogey.wear"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.maphack.doublebogey"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        debug {
            // The emulator has no real swings or GPS track, so debug builds simulate them.
            buildConfigField("boolean", "SIMULATE_SENSORS", "true")
            // The phone starts every round. Debug builds also let you start one on the watch, for testing it without a
            // phone. Turn that off with ./gradlew :wear:assembleDebug -PwatchStart=false, or by changing the default here.
            val watchStart = (findProperty("watchStart") as String?)?.toBooleanStrictOrNull() ?: true
            buildConfigField("boolean", "ALLOW_WATCH_START", "$watchStart")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("boolean", "SIMULATE_SENSORS", "false")
            buildConfigField("boolean", "ALLOW_WATCH_START", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Compose Preview Screenshot Testing. Previews in src/screenshotTest render to images.
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    testOptions {
        // Lets view model tests call Android helpers (such as GeomagneticField) without a device.
        unitTests.isReturnDefaultValues = true
    }
}

// Applied after the android block, which enables the screenshotTest source set that the plugin checks for.
apply(plugin = "com.android.compose.screenshot")

dependencies {
    implementation(project(":shared"))
    implementation(project(":datalayer"))
    implementation(project(":holemap"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material.icons)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.wear.tooling.preview)
    implementation(libs.wear.ongoing)
    implementation(libs.health.services)
    implementation(libs.guava)
    implementation(libs.kotlinx.coroutines.guava)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.wear.compose.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.location)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)

    // Previews in src/screenshotTest render to images with ./gradlew :wear:updateDebugScreenshotTest.
    "screenshotTestImplementation"(libs.screenshot.validation.api)
    "screenshotTestImplementation"(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
