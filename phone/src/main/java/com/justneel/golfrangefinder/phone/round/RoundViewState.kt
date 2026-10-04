package com.justneel.golfrangefinder.phone.round

import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.HolePhase

enum class ConfirmStep { Club, Rating }

data class ClubOption(val id: String, val name: String, val shortName: String)

/** The swing the player is confirming as a shot. */
data class ConfirmState(
    val step: ConfirmStep,
    val clubs: List<ClubOption>,
    val suggestedClubId: String?,
    val selectedClub: ClubOption? = null,
    /** The stroke this shot will be. */
    val strokeNumber: Int,
    /** How far the swing was from the pin, when the hole has a green. */
    val yardsToPin: Int? = null,
    /** How many swings are waiting, including this one. */
    val pendingCount: Int = 1,
    /** True when the player closed the sheet. The map then offers a button to open it again. */
    val dismissed: Boolean = false,
)

/** The debug controls that move a virtual player along the hole. Only debug builds have them. */
data class SimulationState(
    /** True while the map uses the virtual player in place of the GPS. */
    val active: Boolean = false,
    /** How far along the hole's line of play the virtual player stands: 0 is the tee and 1 is the green. */
    val fraction: Float = 0f,
)

data class RoundViewState(
    val loading: Boolean = true,
    /** False once the round is over, or when there never was one. */
    val hasRound: Boolean = false,
    /** The hole on the map. It's the hole being played, unless the player looked at another one. */
    val hole: Hole? = null,
    val holeRef: Int = 1,
    val par: Int = 4,
    val lengthYards: Int = 0,
    val isCurrentHole: Boolean = true,
    /** The hole being played, for the way back after looking at another hole. */
    val currentHoleRef: Int = 1,
    val canGoToPreviousHole: Boolean = false,
    val canGoToNextHole: Boolean = false,
    val phase: HolePhase = HolePhase.Playing,
    /** Confirmed shots on the hole being played. */
    val shotsOnHole: Int = 0,
    /** How far the previous shot went, once the player has walked to the ball. */
    val lastShotYards: Int? = null,
    /** The player's position from the phone's GPS. */
    val position: LatLng? = null,
    val accuracyMeters: Float? = null,
    val imagery: HoleImagery? = null,
    val watchConnected: Boolean = false,
    /** The putts the stepper shows on the green. */
    val putts: Int = 2,
    val confirm: ConfirmState? = null,
    /** The hole after the one being played, or null on the last hole. */
    val nextHoleRef: Int? = null,
    /** Null in release builds. */
    val simulation: SimulationState? = null,
    /** Set when the round is saved, so the screen can move on. */
    val finishedRoundId: String? = null,
) {
    /** The stroke the player is about to hit. */
    val strokeNumber: Int get() = shotsOnHole + 1

    /** The score if the hole were saved now. */
    val holeStrokes: Int get() = shotsOnHole + putts
}
