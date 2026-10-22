package com.maphack.doublebogey.phone.debug

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.sync.SensorLogStore
import com.maphack.doublebogey.phone.sync.WatchLogStore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SensorLogStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = SensorLogStore(folder.root, nowMs = { 1_000L })
    private val log get() = folder.root.resolve("sensor-log.jsonl")

    private fun segment(text: String) = text.byteInputStream()

    @Test
    fun segmentsAreAddedToTheEndOfOneLogInTheOrderTheyArrive() {
        val store = store()

        assertThat(store.save("seg-1.jsonl", 6, segment("one\n\n\n"))).isTrue()
        assertThat(store.save("seg-2.jsonl", 4, segment("two\n"))).isTrue()

        assertThat(log.readText()).isEqualTo(
            "[\"m\",1000,\"segment\",\"seg-1.jsonl\"]\none\n\n\n" + "[\"m\",1000,\"segment\",\"seg-2.jsonl\"]\ntwo\n",
        )
    }

    @Test
    fun aSegmentSentAgainIsAcknowledgedButNotAddedTwice() {
        val store = store()
        store.save("seg-1.jsonl", 4, segment("one\n"))

        assertThat(store.save("seg-1.jsonl", 4, segment("one\n"))).isTrue()

        assertThat(log.readText().lines().count { it == "one" }).isEqualTo(1)
    }

    @Test
    fun aSegmentThatArrivesShortIsNotKeptAndIsNotAcknowledged() {
        val store = store()

        assertThat(store.save("seg-1.jsonl", 100, segment("cut off"))).isFalse()

        assertThat(log.exists()).isFalse()
        // It can come again whole.
        assertThat(store.save("seg-1.jsonl", 7, segment("cut off"))).isTrue()
        assertThat(log.readText()).contains("cut off")
    }

    @Test
    fun theLogKeepsGrowingAfterTheStoreIsMadeAgain() {
        store().save("seg-1.jsonl", 4, segment("one\n"))

        store().save("seg-2.jsonl", 4, segment("two\n"))

        assertThat(log.readText()).contains("one\n")
        assertThat(log.readText()).contains("two\n")
        // A fresh store still knows the first segment was added.
        assertThat(store().save("seg-1.jsonl", 4, segment("one\n"))).isTrue()
        assertThat(log.readText().lines().count { it == "one" }).isEqualTo(1)
    }

    @Test
    fun theWatchDebugLogIsKeptInItsOwnFileWithPlainMarkers() {
        val watchLog = WatchLogStore(folder.root, nowMs = { 1_000L })

        assertThat(watchLog.save("seg-1.jsonl", 14, "10-19 15:57 [A] x\n".take(14).byteInputStream())).isTrue()
        assertThat(watchLog.save("seg-2.jsonl", 4, "two\n".byteInputStream())).isTrue()
        // A segment sent again, because the answer to the watch was lost, is kept once.
        assertThat(watchLog.save("seg-2.jsonl", 4, "two\n".byteInputStream())).isTrue()

        val text = folder.root.resolve("watch-debug.log").readText()
        assertThat(text).contains("---- segment seg-1.jsonl received ")
        assertThat(text.split("---- segment seg-2.jsonl").size).isEqualTo(2)
        // It doesn't touch the sensor log.
        assertThat(log.exists()).isFalse()
    }

    @Test
    fun aWatchLogSegmentThatWasCutOffIsNotKept() {
        val watchLog = WatchLogStore(folder.root)

        assertThat(watchLog.save("seg-1.jsonl", 100, "short\n".byteInputStream())).isFalse()
        assertThat(folder.root.resolve("watch-debug.log").exists()).isFalse()
    }
}
