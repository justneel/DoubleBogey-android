package com.justneel.golfrangefinder.phone.data.imagery

import com.justneel.golfrangefinder.shared.geo.TileId
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpStatusCode
import java.io.IOException
import javax.inject.Inject

/** Where the aerial imagery tiles come from. */
interface TileSource {
    /** The credit line to show wherever the imagery is drawn. */
    val attribution: String

    /**
     * One tile as JPEG bytes, or null if the source has no imagery there.
     * @throws IOException if the source can't be reached.
     */
    suspend fun fetch(tile: TileId): ByteArray?
}

/**
 * Esri World Imagery, asked for directly by the phone. It's a commercial service: check Esri's terms before shipping
 * the app, because they limit storing and passing on tiles.
 */
class EsriTileSource @Inject constructor(private val http: HttpClient) : TileSource {
    override val attribution = ATTRIBUTION

    override suspend fun fetch(tile: TileId): ByteArray? {
        val response = http.get("$BASE/tile/${tile.z}/${tile.y}/${tile.x}")
        return when {
            response.status == HttpStatusCode.NotFound -> null
            response.status.value in 200..299 -> response.bodyAsBytes()
            else -> throw IOException("Esri answered ${response.status.value} for $tile")
        }
    }

    companion object {
        const val ATTRIBUTION = "Esri, Vantor, Earthstar Geographics, and the GIS User Community"
        private const val BASE = "https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer"
    }
}
