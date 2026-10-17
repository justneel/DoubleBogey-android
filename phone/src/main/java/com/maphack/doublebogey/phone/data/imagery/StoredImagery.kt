package com.maphack.doublebogey.phone.data.imagery

import com.maphack.doublebogey.shared.imagery.ImageBounds

/** An aerial image as JPEG bytes and the JSON that says where it sits on the map, which is what goes to the watch. */
class StoredImagery(val jpeg: ByteArray, val bounds: ImageBounds, val boundsJson: String)
