package com.justneel.golfrangefinder.holemap

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.justneel.golfrangefinder.shared.imagery.ImageBounds

/** An aerial image of a course and where it sits on the map. */
class CourseImagery(val image: ImageBitmap, val bounds: ImageBounds) {
    companion object {
        /** Decodes [jpeg] and [boundsJson]. Returns null if the image can't be decoded. */
        fun decode(jpeg: ByteArray, boundsJson: String): CourseImagery? {
            val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
            return CourseImagery(bitmap.asImageBitmap(), ImageBounds.decode(boundsJson))
        }
    }
}
