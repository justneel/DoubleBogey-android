package com.justneel.golfrangefinder.phone.debug

import android.content.Context
import java.io.File

/**
 * Keeps the watch's labeled motion readings (see the watch's `SwingRecorder`) in `files/swing-data.jsonl`, one JSON line each.
 * Read it with `adb shell run-as com.justneel.golfrangefinder cat files/swing-data.jsonl`. Debug builds only.
 */
object SwingDataLog {
    private const val MAX_FILE_BYTES = 10_000_000L

    @Synchronized
    fun save(context: Context, data: ByteArray) {
        val file = File(context.filesDir, "swing-data.jsonl")
        if (file.exists() && file.length() > MAX_FILE_BYTES) file.renameTo(File(context.filesDir, "swing-data.jsonl.1"))
        file.appendBytes(data + '\n'.code.toByte())
        DebugLog.log("Swing data") { "received ${data.size} bytes from the watch" }
    }
}
