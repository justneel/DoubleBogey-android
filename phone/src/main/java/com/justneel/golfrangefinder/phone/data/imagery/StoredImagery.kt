package com.justneel.golfrangefinder.phone.data.imagery

import com.justneel.golfrangefinder.shared.imagery.ImageBounds

/** An aerial image as JPEG bytes and the JSON that says where it sits on the map, which is what goes to the watch. */
class StoredImagery(val jpeg: ByteArray, val bounds: ImageBounds, val boundsJson: String)
