package com.justneel.golfrangefinder.phone

// Modeled on the Async class in the Mavericks library:
// https://github.com/airbnb/mavericks/blob/main/mvrx-common/src/main/java/com/airbnb/mvrx/Async.kt

/**
 * The state of work that finishes later, such as a network request.
 *
 * Complete: [Success], [Fail]
 * Should load: [Uninitialized], [Fail]
 */
sealed class Async<out T>(val complete: Boolean, val shouldLoad: Boolean, private val value: T?) {
    /** The value, or null. Loading and Fail can carry the previous value, so the screen can keep showing it. */
    open operator fun invoke(): T? = value
}

object Uninitialized : Async<Nothing>(complete = false, shouldLoad = true, value = null), Incomplete

data class Loading<out T>(private val value: T? = null) : Async<T>(complete = false, shouldLoad = false, value = value), Incomplete

data class Success<out T>(private val value: T) : Async<T>(complete = true, shouldLoad = false, value = value) {
    override operator fun invoke(): T = value
}

data class Fail<out T>(val error: Throwable, private val value: T? = null) : Async<T>(complete = true, shouldLoad = true, value = value)

/** Lets a `when` handle both [Uninitialized] and [Loading] in one branch. */
interface Incomplete
