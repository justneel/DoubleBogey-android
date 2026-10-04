import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
}

// Where debug builds look for the development server. Set `devServerUrl` and `devServerToken` in local.properties
// (which git ignores) to point a phone at the computer running the server. Without them, the address is the one
// the Android emulator uses for its host computer.
val localProperties = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { localProperties.load(it) }
val devServerUrl = localProperties.getProperty("devServerUrl") ?: "http://10.0.2.2:8099"
val devServerToken = localProperties.getProperty("devServerToken") ?: "devtoken"

android {
    namespace = "com.justneel.golfrangefinder.phone"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.justneel.golfrangefinder"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        debug {
            buildConfigField("String", "DEFAULT_SERVER_URL", "\"$devServerUrl\"")
            buildConfigField("String", "DEFAULT_SERVER_TOKEN", "\"$devServerToken\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "DEFAULT_SERVER_URL", "\"\"")
            buildConfigField("String", "DEFAULT_SERVER_TOKEN", "\"\"")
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
}

// Applied after the android block, which enables the screenshotTest source set that the plugin checks for.
apply(plugin = "com.android.compose.screenshot")

dependencies {
    implementation(project(":shared"))
    implementation(project(":datalayer"))
    implementation(project(":holemap"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.play.services.location)
    implementation(libs.play.services.wearable)
    implementation(libs.wear.remote.interactions)
    implementation(libs.kotlinx.coroutines.play.services)

    // Previews in src/screenshotTest render to images with ./gradlew :phone:updateDebugScreenshotTest.
    "screenshotTestImplementation"(libs.screenshot.validation.api)
    "screenshotTestImplementation"(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
