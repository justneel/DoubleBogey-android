package com.justneel.golfrangefinder.wear.debug

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SensorLogSpoolTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun anOpenSegmentIsNotReadyToSendUntilItIsClosed() {
        val spool = SensorLogSpool(folder.root, maxSegmentBytes = 1_000)

        spool.append("a\n")
        assertThat(spool.closed()).isEmpty()

        spool.close()
        assertThat(spool.closed().map { it.readText() }).containsExactly("a\n")
    }

    @Test
    fun aSegmentIsClosedWhenItIsFullAndTheNextLinesStartAnother() {
        val spool = SensorLogSpool(folder.root, maxSegmentBytes = 4)

        spool.append("aaaa\n")
        spool.append("b\n")
        spool.close()

        assertThat(spool.closed().map { it.readText() }).containsExactly("aaaa\n", "b\n").inOrder()
    }

    @Test
    fun aSegmentLeftOpenByACrashIsClosedWhenTheAppStartsAgain() {
        SensorLogSpool(folder.root).append("a\n")

        val after = SensorLogSpool(folder.root)

        assertThat(after.closed().map { it.readText() }).containsExactly("a\n")
    }

    @Test
    fun onlyAFinishedSegmentCanBeDeleted() {
        val spool = SensorLogSpool(folder.root)
        spool.append("a\n")
        assertThat(spool.delete("nothing.jsonl")).isFalse()
        spool.close()
        val name = spool.closed().single().name

        assertThat(spool.delete("../$name")).isFalse()
        assertThat(spool.delete(name)).isTrue()
        assertThat(spool.closed()).isEmpty()
    }
}
