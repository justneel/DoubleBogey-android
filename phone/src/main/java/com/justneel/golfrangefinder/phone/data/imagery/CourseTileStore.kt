package com.justneel.golfrangefinder.phone.data.imagery

import android.content.Context
import com.justneel.golfrangefinder.shared.geo.TileId
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The tiles saved on the phone for the round in progress, kept apart for each course so one can be deleted whole. */
interface CourseTileStore {
    fun has(courseId: Long, tile: TileId): Boolean

    fun read(courseId: Long, tile: TileId): ByteArray?

    fun write(courseId: Long, tile: TileId, jpeg: ByteArray)

    /** Deletes every tile saved for a course. */
    fun delete(courseId: Long)

    /** The courses that have tiles saved. */
    fun courseIds(): List<Long>
}

/** Keeps each tile as a file, `<root>/<course>/<z>/<x>/<y>.jpg`, in the app's private storage. */
@Singleton
class FileCourseTileStore(private val root: File) : CourseTileStore {
    @Inject
    constructor(@ApplicationContext context: Context) : this(File(context.filesDir, "tiles"))

    private fun file(courseId: Long, tile: TileId) = File(root, "$courseId/${tile.z}/${tile.x}/${tile.y}.jpg")

    override fun has(courseId: Long, tile: TileId) = file(courseId, tile).length() > 0

    override fun read(courseId: Long, tile: TileId): ByteArray? = file(courseId, tile).takeIf { it.length() > 0 }?.readBytes()

    override fun write(courseId: Long, tile: TileId, jpeg: ByteArray) {
        val target = file(courseId, tile).also { it.parentFile?.mkdirs() }
        // A tile is written whole or not at all, so a download cut off halfway never leaves a broken file that looks saved.
        val partial = File(target.parentFile, "${target.name}.part")
        partial.writeBytes(jpeg)
        if (!partial.renameTo(target)) {
            partial.delete()
            error("Couldn't save the tile $tile")
        }
    }

    override fun delete(courseId: Long) {
        File(root, "$courseId").deleteRecursively()
    }

    override fun courseIds(): List<Long> = root.list().orEmpty().mapNotNull { it.toLongOrNull() }
}
