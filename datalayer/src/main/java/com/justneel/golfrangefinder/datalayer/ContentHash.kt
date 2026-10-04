package com.justneel.golfrangefinder.datalayer

import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * A SHA-256 hash of [parts], as lowercase hex. Each part's length goes into the hash too, so moving bytes from
 * one part to the next gives a different hash.
 */
internal fun contentHash(vararg parts: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256")
    parts.forEach { part ->
        digest.update(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(part.size.toLong()).array())
        digest.update(part)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
