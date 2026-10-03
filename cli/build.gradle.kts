plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.client.cio)
}

application {
    mainClass.set("com.justneel.golfrangefinder.cli.MainKt")
}
