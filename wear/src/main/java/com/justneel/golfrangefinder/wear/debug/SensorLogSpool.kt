package com.justneel.golfrangefinder.wear.debug

import java.io.File

/**
 * The watch's holding area for the sensor log until the phone has it. The log is written to one open segment at a time
 * (`seg-<time>.part`). A segment is closed (renamed to `.jsonl`) when it gets to [maxSegmentBytes], when recording stops, or
 * when the app starts again after a crash. Only closed segments are sent to the phone, and a closed segment is deleted only by
 * [delete], which the caller does once the phone says it has it. Nothing else removes data.
 */
class SensorLogSpool(private val directory: File, private val maxSegmentBytes: Long = DEFAULT_SEGMENT_BYTES) {
    private var open: File? = null

    init {
        directory.mkdirs()
        // A segment still open from a run that ended without closing it is finished now.
        directory.listFiles { f -> f.extension == "part" }.orEmpty().forEach { it.renameTo(closedName(it)) }
    }

    /** Adds [text], whole lines, to the open segment, starting one if needed, and closes the segment when it's full. */
    @Synchronized
    fun append(text: String) {
        if (text.isEmpty()) return
        val file = open ?: File(directory, "seg-${System.currentTimeMillis()}.part").also { open = it }
        file.appendText(text)
        if (file.length() >= maxSegmentBytes) close()
    }

    /** Finishes the open segment, so it can be sent. */
    @Synchronized
    fun close() {
        val file = open ?: return
        open = null
        if (file.exists()) file.renameTo(closedName(file))
    }

    /** The finished segments, oldest first. */
    fun closed(): List<File> = directory.listFiles { f -> f.extension == "jsonl" }.orEmpty().sortedBy { it.name }

    /** Deletes the finished segment called [name], and returns whether there was one. */
    @Synchronized
    fun delete(name: String): Boolean {
        val file = File(directory, name)
        return file.parentFile == directory && file.extension == "jsonl" && file.delete()
    }

    /** What the watch has left to store. */
    fun freeBytes(): Long = directory.usableSpace

    private fun closedName(part: File): File {
        var target = File(directory, part.nameWithoutExtension + ".jsonl")
        var n = 1
        while (target.exists()) target = File(directory, "${part.nameWithoutExtension}-${n++}.jsonl")
        return target
    }

    companion object {
        const val DEFAULT_SEGMENT_BYTES = 2_000_000L
    }
}
