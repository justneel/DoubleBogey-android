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

/** A shot already taken, to show on the map where it was hit. */
data class ShotOnMap(val position: LatLng, val club: String)

/** A direction on the phone's screen. The map turns so the target is up, so Up walks toward it. */
enum class SimulationDirection { Up, Down, Left, Right }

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
    /** False when the player turned off the watch in Settings. */
    val watchEnabled: Boolean = true,
    /** The putts the stepper shows on the green. */
    val putts: Int = 2,
    /** True when the player swiped back from the panel that saves the hole. The map shows a Save score button to bring it back. */
    val greenPanelHidden: Boolean = false,
    /** Strokes the player added to, or took off, the shots to the green with the stepper. */
    val strokeAdjustment: Int = 0,
    val confirm: ConfirmState? = null,
    /** The hole after the one being played, or null on the last hole. */
    val nextHoleRef: Int? = null,
    /** The hole after the one being played, to draw the walk to its tee. */
    val nextHole: Hole? = null,
    /** The shots taken on the hole on the map, with the club of each. */
    val shots: List<ShotOnMap> = emptyList(),
    /** A spot the player tapped on the map, to measure to. */
    val measureTarget: LatLng? = null,
    /** True while the "Simulate location" setting is on, in debug builds. The map then offers the arrows that move the virtual player. */
    val simulating: Boolean = false,
    /** Set when the round is saved, so the screen can move on. */
    val finishedRoundId: String? = null,
) {
    /** The stroke the player is about to hit. */
    val strokeNumber: Int get() = shotsOnHole + 1

    /** True after the hole is saved, while the player walks to the next tee. The map then shows the way to it. */
    val walkingToNextTee: Boolean get() = isCurrentHole && phase == HolePhase.HoleComplete && nextHole != null

    /** The shots to the green the stepper shows: the shots the watch recorded, plus the player's changes. */
    val shotsToGreen: Int get() = (shotsOnHole + strokeAdjustment).coerceAtLeast(0)

    /** The score if the hole were saved now. */
    val holeStrokes: Int get() = shotsToGreen + putts
}
