package com.maphack.doublebogey.phone.licenses

/** One credit the app shows: who it is for, what the app uses it for, the credit line they ask for, and the license. */
data class Attribution(
    val name: String,
    val usedFor: String,
    /** The line the source asks to be shown. Kept exactly as they give it. */
    val credit: String?,
    val license: String,
    val url: String?,
)

/**
 * Everything the app has to credit. Data sources come first because their licenses (ODbL, Esri's terms) ask for a visible credit.
 * Add an entry here when the app starts using another source of data or a library with another license.
 */
object Attributions {
    const val OPENSTREETMAP_CREDIT = "© OpenStreetMap contributors"
    const val OPENGOLF_CREDIT = "Contains data from OpenGolfAPI (opengolfapi.org)"
    const val OPEN_METEO_CREDIT = "Weather data by Open-Meteo.com"
    const val ESRI_CREDIT = "Esri, Vantor, Earthstar Geographics, and the GIS User Community"

    const val ODBL = "Open Database License (ODbL) 1.0"
    const val APACHE_2 = "Apache License 2.0"

    val dataSources = listOf(
        Attribution(
            name = "OpenStreetMap",
            usedFor = "The shapes of courses, holes, greens, fairways, bunkers, and water.",
            credit = OPENSTREETMAP_CREDIT,
            license = ODBL,
            url = "https://www.openstreetmap.org/copyright",
        ),
        Attribution(
            name = "OpenGolfAPI",
            usedFor = "Golf course data.",
            credit = OPENGOLF_CREDIT,
            license = ODBL,
            url = "https://opengolfapi.org",
        ),
        Attribution(
            name = "Open-Meteo",
            usedFor = "The wind over the course, when Show the wind is on.",
            credit = OPEN_METEO_CREDIT,
            license = "Creative Commons Attribution 4.0 (CC BY 4.0)",
            url = "https://open-meteo.com",
        ),
        Attribution(
            name = "Esri World Imagery",
            usedFor = "The aerial photos behind the hole maps.",
            credit = ESRI_CREDIT,
            license = "Esri terms of use",
            url = null,
        ),
    )

    val libraries = listOf(
        Attribution("Kotlin, coroutines, and serialization", "The language and its core libraries.", null, APACHE_2, "https://kotlinlang.org"),
        Attribution("Ktor and OkHttp", "Talking to the course server.", null, APACHE_2, "https://ktor.io"),
        Attribution("AndroidX and Jetpack Compose", "The screens, navigation, settings storage, and watch connection.", null, APACHE_2, "https://developer.android.com/jetpack/androidx"),
        Attribution("OpenFeature Kotlin SDK", "Turning features on and off.", null, APACHE_2, "https://openfeature.dev"),
        Attribution("Dagger and Hilt", "Wiring the app together.", null, APACHE_2, "https://dagger.dev"),
    )
}
