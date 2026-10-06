package com.justneel.golfrangefinder.phone.data.imagery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.shared.geo.TileId
import com.justneel.golfrangefinder.shared.imagery.MosaicLayout
import java.io.ByteArrayOutputStream

/** Draws saved tiles into one image. */
object TileMosaics {
    private const val JPEG_QUALITY = 82

    /**
     * The image [layout] describes, cut from the tiles [read] gives. A tile it has none for is left dark, so the rest still shows.
     * The tiles are aerial photos with no transparency, so 16-bit color halves the memory a big image takes. The map dims them anyway.
     */
    fun build(layout: MosaicLayout, read: (TileId) -> ByteArray?): HoleImagery? {
        val bitmap = Bitmap.createBitmap(layout.bounds.width, layout.bounds.height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        var drawn = 0
        layout.tiles.forEach { tile ->
            val bytes = read(tile) ?: return@forEach
            val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return@forEach
            val (left, top) = layout.originOf(tile)
            canvas.drawBitmap(image, left.toFloat(), top.toFloat(), null)
            image.recycle()
            drawn++
        }
        if (drawn == 0) {
            bitmap.recycle()
            return null
        }
        return HoleImagery(bitmap.asImageBitmap(), layout.bounds)
    }

    /** [image] as JPEG bytes, for the watch. */
    fun encode(image: HoleImagery): ByteArray {
        val out = ByteArrayOutputStream()
        image.image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        return out.toByteArray()
    }
}
