package com.justneel.golfrangefinder.datalayer

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ContentHashTest {
    @Test
    fun sameContentGivesTheSameHash() {
        assertThat(contentHash("course".toByteArray())).isEqualTo(contentHash("course".toByteArray()))
    }

    @Test
    fun differentContentGivesADifferentHash() {
        assertThat(contentHash("course".toByteArray())).isNotEqualTo(contentHash("courses".toByteArray()))
    }

    @Test
    fun movingBytesBetweenPartsGivesADifferentHash() {
        val joined = contentHash("ab".toByteArray(), "c".toByteArray())
        val shifted = contentHash("a".toByteArray(), "bc".toByteArray())
        assertThat(joined).isNotEqualTo(shifted)
    }

    @Test
    fun theHashIsSixtyFourHexCharacters() {
        assertThat(contentHash("x".toByteArray())).matches("[0-9a-f]{64}")
    }

    @Test
    fun theHashCoversTheLengthThenTheBytesOfEachPart() {
        // A part's length goes in first, as eight bytes, big end first. "abc" is three bytes long.
        val expected = java.security.MessageDigest.getInstance("SHA-256")
            .digest(ByteArray(7) + byteArrayOf(3) + "abc".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertThat(contentHash("abc".toByteArray())).isEqualTo(expected)
    }
}
