package com.justneel.golfrangefinder.phone.licenses

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AttributionsTest {
    @Test
    fun `the data credits are the exact lines the sources ask for`() {
        val credits = Attributions.dataSources.mapNotNull { it.credit }
        assertThat(credits).contains("© OpenStreetMap contributors")
        assertThat(credits).contains("Contains data from OpenGolfAPI (opengolfapi.org)")
        assertThat(credits).contains("Esri, Vantor, Earthstar Geographics, and the GIS User Community")
    }

    @Test
    fun `the open data sources name their license and link to it`() {
        val odbl = Attributions.dataSources.filter { it.license == Attributions.ODBL }
        assertThat(odbl.map { it.name }).containsExactly("OpenStreetMap", "OpenGolfAPI")
        assertThat(odbl.all { it.url?.startsWith("https://") == true }).isTrue()
    }

    @Test
    fun `every entry says what the app uses it for and has a license`() {
        (Attributions.dataSources + Attributions.libraries).forEach {
            assertThat(it.name).isNotEmpty()
            assertThat(it.usedFor).isNotEmpty()
            assertThat(it.license).isNotEmpty()
        }
    }
}
