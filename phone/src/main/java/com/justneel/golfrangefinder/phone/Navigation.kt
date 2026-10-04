package com.justneel.golfrangefinder.phone

import kotlinx.serialization.Serializable

/** Type-safe navigation routes. */
@Serializable
object CoursesRoute

@Serializable
object BagRoute

@Serializable
object RoundsRoute

@Serializable
object NearbyRoute

@Serializable
data class CourseDetailRoute(val courseId: Long)

@Serializable
data class RoundDetailRoute(val roundId: String)

@Serializable
object RoundRoute

@Serializable
object ScorecardRoute

@Serializable
data class RoundSummaryRoute(val roundId: String)

@Serializable
object SettingsRoute
