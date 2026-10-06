package com.justneel.golfrangefinder.phone.data.imagery

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.shared.geo.TileId
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileCourseTileStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tile = TileId(19, 83_000, 201_000)

    private fun store() = FileCourseTileStore(File(folder.root, "tiles"))

    @Test
    fun aSavedTileReadsBack() {
        val store = store()
        assertThat(store.has(7L, tile)).isFalse()

        store.write(7L, tile, byteArrayOf(1, 2, 3))

        assertThat(store.has(7L, tile)).isTrue()
        assertThat(store.read(7L, tile)).isEqualTo(byteArrayOf(1, 2, 3))
    }

    @Test
    fun courseTilesAreKeptApart() {
        val store = store()
        store.write(7L, tile, byteArrayOf(1))

        assertThat(store.has(8L, tile)).isFalse()
        assertThat(store.read(8L, tile)).isNull()
    }

    @Test
    fun deletingACourseRemovesOnlyItsTiles() {
        val store = store()
        store.write(7L, tile, byteArrayOf(1))
        store.write(8L, tile, byteArrayOf(2))

        store.delete(7L)

        assertThat(store.has(7L, tile)).isFalse()
        assertThat(store.has(8L, tile)).isTrue()
        assertThat(store.courseIds()).containsExactly(8L)
    }

    @Test
    fun aTileCutOffHalfwayDoesNotCountAsSaved() {
        val store = store()
        // A download that died leaves its partial file, never a tile.
        File(folder.root, "tiles/7/19/83000").apply { mkdirs() }.resolve("201000.jpg.part").writeBytes(byteArrayOf(9))

        assertThat(store.has(7L, tile)).isFalse()
    }

    @Test
    fun anEmptyStoreHasNoCourses() {
        assertThat(store().courseIds()).isEmpty()
    }
}
