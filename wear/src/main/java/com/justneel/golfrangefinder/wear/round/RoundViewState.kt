package com.justneel.golfrangefinder.wear.round

import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.watch.WalkScene
import com.justneel.golfrangefinder.shared.watch.WatchScene
import com.justneel.golfrangefinder.wear.data.imagery.CourseImagery

enum class ConfirmStep { Club, Rating }

data class ClubOption(val id: String, val name: String, val shortName: String)

/** The swing the player is confirming. */
data class ConfirmState(
    val step: ConfirmStep,
    val clubs: List<ClubOption>,
    val suggestedClubId: String?,
    val selectedClub: ClubOption? = null,
    /** How many swings are waiting, including this one. */
    val pendingCount: Int = 1,
)

data class NextTeeState(
    val holeRef: Int,
    val par: Int,
    val scene: WalkScene,
) {
    val yards: Int get() = scene.yardsToTee
}

data class RoundViewState(
    val loading: Boolean = true,
    val error: String? = null,
    val phase: HolePhase = HolePhase.Playing,
    val holeRef: Int = 1,
    val holeLengthYards: Int = 0,
    val holePar: Int = 4,
    /** Confirmed shots on this hole. */
    val shots: Int = 0,
    /** How far the previous shot went, once the player has walked to the ball. */
    val lastShotYards: Int? = null,
    val scene: WatchScene? = null,
    /** Aerial imagery behind the hole map, if the course has any. */
    val imagery: CourseImagery? = null,
    val confirm: ConfirmState? = null,
    val puttSuggestion: Int = 2,
    val nextTee: NextTeeState? = null,
    /** Set when the round is saved, so the screen can show the summary. */
    val finishedRoundId: String? = null,
    val hasGpsFix: Boolean = false,
    val simulationEnabled: Boolean = false,
) {
    /** The stroke the player is about to hit. */
    val strokeNumber: Int get() = shots + 1
}
