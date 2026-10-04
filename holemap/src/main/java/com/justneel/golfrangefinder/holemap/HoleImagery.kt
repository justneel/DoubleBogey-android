package com.justneel.golfrangefinder.holemap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.justneel.golfrangefinder.shared.imagery.ImageBounds

/** An aerial image of one hole and where it sits on the map. */
class HoleImagery(val image: ImageBitmap, val bounds: ImageBounds) {
    companion object {
        /** Decodes [jpeg] and [boundsJson]. Returns null if the image can't be decoded. */
        fun decode(jpeg: ByteArray, boundsJson: String): HoleImagery? {
            // Aerial photos have no transparency, so 16-bit color halves the memory a big image takes. The map dims them anyway.
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options) ?: return null
            return HoleImagery(bitmap.asImageBitmap(), ImageBounds.decode(boundsJson))
        }
    }
}
