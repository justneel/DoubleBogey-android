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

/** A saved round played back on the hole map. */
@Serializable
data class ReplayRoute(val roundId: String)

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
