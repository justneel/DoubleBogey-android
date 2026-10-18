import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
}

// The server the app talks to. The address is built in, so there's one primary URL to change here when it moves.
// `serverUrl` in local.properties (which git ignores) overrides it, for pointing a build at another server.
// The API token isn't in the repository: set `serverToken` in local.properties. Debug builds can also change it in Settings.
val localProperties = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { localProperties.load(it) }
val serverUrl = localProperties.getProperty("serverUrl") ?: "https://golf.maplehacker.com"
val serverToken = localProperties.getProperty("serverToken") ?: ""

android {
    namespace = "com.maphack.doublebogey.phone"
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
            buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
            buildConfigField("String", "SERVER_TOKEN", "\"$serverToken\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
            buildConfigField("String", "SERVER_TOKEN", "\"$serverToken\"")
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
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.health.connect)
    implementation(libs.guava)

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
