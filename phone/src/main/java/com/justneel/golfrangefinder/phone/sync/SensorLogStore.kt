package com.justneel.golfrangefinder.phone.sync

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * The phone's copy of the watch's sensor log (debug builds): one file, `sensor-log.jsonl`, that only ever grows. The watch sends it a
 * finished segment at a time. [save] adds a segment to the end of the file and notes its name, so a segment that arrives
 * twice, because the phone's answer didn't reach the watch, is added once. A marker line before each segment says which one it is.
 */
class SensorLogStore(private val directory: File, private val nowMs: () -> Long = System::currentTimeMillis) {
    private val log get() = File(directory, "sensor-log.jsonl")
    private val index get() = File(directory, "sensor-log-segments.txt")
    private val incoming get() = File(directory, "sensor-log-incoming.tmp")

    /**
     * Adds the segment [name] from [input], which should hold [expectedBytes], to the log, and writes it to disk before
     * returning. Returns true when the phone has the segment, which is when the watch may delete its copy: it was added now,
     * or it was added before. Returns false when fewer or more bytes arrived than expected, and then adds nothing.
     */
    @Synchronized
    fun save(name: String, expectedBytes: Long, input: InputStream): Boolean {
        directory.mkdirs()
        val seen = index.takeIf { it.exists() }?.readLines()?.toSet().orEmpty()
        // The segment is read in full into a file of its own first, so a transfer that stops partway adds nothing to the log.
        val received = input.use { source -> incoming.outputStream().use { source.copyTo(it) } }
        if (name in seen) {
            incoming.delete()
            return received == expectedBytes
        }
        if (received != expectedBytes) {
            incoming.delete()
            return false
        }
        FileOutputStream(log, true).use { out ->
            out.write("[\"m\",${nowMs()},\"segment\",\"$name\"]\n".toByteArray())
            incoming.inputStream().use { it.copyTo(out) }
            out.fd.sync()
        }
        index.appendText(name + "\n")
        incoming.delete()
        return true
    }
}
