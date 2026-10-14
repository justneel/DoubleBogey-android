package com.justneel.golfrangefinder.phone

import kotlinx.serialization.Serializable

/** Type-safe navigation routes. */
@Serializable
object HomeRoute

@Serializable
object CoursesRoute

@Serializable
object BagRoute

@Serializable
data class ClubDetailRoute(val clubId: String)

@Serializable
object StatsRoute

@Serializable
object NearbyRoute

@Serializable
data class CourseDetailRoute(val courseId: Long)

@Serializable
data class RoundDetailRoute(val roundId: String)

/** A saved round's shots on the hole map, starting at [holeRef], or at the first hole when it's null. */
@Serializable
data class ReplayRoute(val roundId: String, val holeRef: Int? = null)

@Serializable
object RoundRoute

@Serializable
object ScorecardRoute

@Serializable
data class RoundSummaryRoute(val roundId: String)

@Serializable
object SettingsRoute

/** The credits and licenses the app has to show. Opens from Settings. */
@Serializable
object LicensesRoute

/** The debug log screen. Only debug builds can reach it. */
@Serializable
object DebugLogRoute
