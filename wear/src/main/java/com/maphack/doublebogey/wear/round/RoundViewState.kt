package com.maphack.doublebogey.wear.round

import androidx.compose.runtime.Immutable
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.scene.WalkScene
import com.maphack.doublebogey.shared.scene.HoleScene
import com.maphack.doublebogey.shared.scene.ScreenPoint
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.holemap.MapMeasure
import com.maphack.doublebogey.holemap.ShotMarker

/** Which question the player is answering about a shot. The swing is only asked for a club that has swings. */
enum class ConfirmStep { Club, Swing, Rating }

@Immutable
data class SwingOption(val id: String, val name: String, val carryYards: Int)

@Immutable
data class ClubOption(val id: String, val name: String, val shortName: String, val swings: List<SwingOption> = emptyList(), val carryYards: Int = 0)

/** The swing the player is confirming. Immutable, so the picker isn't redrawn when a new but equal copy is published. */
@Immutable
data class ConfirmState(
    val step: ConfirmStep,
    val clubs: List<ClubOption>,
    val suggestedClubId: String?,
    val selectedClub: ClubOption? = null,
    /** The swing the suggested club should be hit with, when it has swings. The picker preselects it. */
    val suggestedSwingId: String? = null,
    /** The swing the player picked, for a club that has swings. Null is a full swing. */
    val selectedSwing: SwingOption? = null,
    /** The unit distances are shown in. */
    val unit: DistanceUnit = DistanceUnit.Yards,
    /** False when the phone's Settings turn rating off: the last step is then a screen that confirms the club, not the thumbs. */
    val rateHits: Boolean = true,
    /** How many swings are waiting, including this one. */
    val pendingCount: Int = 1,
)

data class NextTeeState(
    val holeRef: Int,
    /** Null when neither the scorecard nor the map gives the hole's par. */
    val par: Int?,
    val scene: WalkScene,
)

enum class RowStatus {
    /** Scored. */
    Played,

    /** An earlier hole with no score. */
    Skipped,

    /** The hole being played. */
    Current,

    /** A hole still to play. */
    Upcoming,
}

/** One hole on the scorecard. [shots] and [putts] are null until the hole has a score. */
data class ScorecardRow(val holeRef: Int, val par: Int?, val shots: Int?, val putts: Int?, val status: RowStatus, val penalties: Int = 0) {
    /** Shots, putts and penalty strokes. */
    val strokes: Int? get() = if (shots != null && putts != null) shots + putts + penalties else null

    /** True for a hole whose score can be fixed or entered: an earlier hole. */
    val editable: Boolean get() = status == RowStatus.Played || status == RowStatus.Skipped
}

data class RoundViewState(
    val loading: Boolean = true,
    /** The unit distances are shown in. */
    val unit: DistanceUnit = DistanceUnit.Yards,
    /** Keep the screen on while the round is open. */
    val keepScreenOn: Boolean = false,
    /** Mark the shots already taken on the map. */
    val showShotMarkers: Boolean = true,
    /** The map goes back to its usual view after 10 seconds without a touch. */
    val mapAutoReturn: Boolean = true,
    /** The phone's Settings: what the player can do to the hole map by touch. */
    val pinchZoom: Boolean = true,
    val panMap: Boolean = true,
    val tapToMeasure: Boolean = false,
    val error: String? = null,
    /** The player has reached the green, or marked it, so the hole can be saved. */
    val onGreen: Boolean = false,
    val holeRef: Int = 1,
    val holeLengthYards: Int = 0,
    /** Null when neither the scorecard nor the map gives the hole's par. */
    val holePar: Int? = null,
    /** Confirmed shots on this hole. */
    val shots: Int = 0,
    /** Shots added with no club and no position. They count as strokes, but have nothing to show on the map. */
    val untrackedShots: Int = 0,
    /** How far the previous shot went, once the player has walked to the ball. */
    val lastShotYards: Int? = null,
    val scene: HoleScene? = null,
    /** Aerial imagery behind the map of the hole being played, if the watch has it. */
    val imagery: HoleImagery? = null,
    /** Aerial imagery of the next hole, for the walk to its tee. */
    val nextImagery: HoleImagery? = null,
    val confirm: ConfirmState? = null,
    val puttSuggestion: Int = 2,
    /** The club the app recommends for the distance to the pin, such as "7i", or "PW · Half" for a swing. Null when there's nothing to recommend. */
    val recommendedClub: String? = null,
    /** How far the recommended shot plays with the climb or drop to the pin counted, when that changes it. Null when it plays as it measures. */
    val recommendedPlaysLike: Int? = null,
    /** The wind's speed in the player's unit ("9 mph") and how it meets the line to the pin. Null when the setting is off or the wind isn't known. */
    val windSpeed: String? = null,
    val windKind: com.maphack.doublebogey.shared.weather.WindKind? = null,
    /** Which way the wind blows, in degrees clockwise from the top of the map (the pin is up). */
    val windTowardDegrees: Float = 0f,
    /** Penalty strokes added so far on this hole. */
    val penaltyStrokes: Int = 0,
    val nextTee: NextTeeState? = null,
    /** Set when the round is saved, so the screen can show the summary. */
    val finishedRoundId: String? = null,
    val hasGpsFix: Boolean = false,
    /** True when the round is over, such as when the phone ended it, and the watch is about to close it out. */
    val roundComplete: Boolean = false,
    /** Every hole of the round, for the scorecard. */
    val scorecard: List<ScorecardRow> = emptyList(),
    /** True when there is a hole after this one, so the player can move on to it. */
    /** True when the player is on the green or close to it, so the distances to the hole's features are left off. */
    val closeToGreen: Boolean = false,
    /** True when the last shot has no end yet and the player is at the green, so they can say the ball is here. */
    val canMarkBall: Boolean = false,
    /** An image of the whole course, drawn under the hole's image so the ground between holes has a map. */
    val backdrop: HoleImagery? = null,
    /** The shots taken on this hole, where each was hit, for the map. */
    val shotMarkers: List<ShotMarker> = emptyList(),
    /** Where the player said the last shot ended, before putting. */
    val ball: ScreenPoint? = null,
    /** How far the player is from the pin, or from the middle of the green when the pin isn't mapped. Null until there's a position. */
    val yardsToPin: Int? = null,
    /** The yardage the course's scorecard prints for this hole from the tee being played. Null when there's no scorecard. */
    val cardYards: Int? = null,
    /** A spot the player tapped on the map, with the distances to it. Null when nothing is being measured. */
    val measure: MapMeasure? = null,
) {
    /** The stroke the player is about to hit. */
    val strokeNumber: Int get() = shots + untrackedShots + 1

    /**
     * What the player can see and press on the map page, as one line for the debug log: the hole, the shot, the distance to the pin,
     * and the button along the bottom (Finish tracking, Save hole, or none) with what decides it. Logged when it changes, so a log
     * shows why a button was or wasn't there.
     */
    val screenSummary: String
        get() {
            val screen = when {
                loading -> "loading"
                roundComplete -> "round over"
                confirm != null -> "shot confirmation, step ${confirm.step}"
                nextTee != null -> "walk to tee ${nextTee.scene.yardsToTee} yd"
                else -> "map"
            }
            val button = when {
                canMarkBall -> "Finish tracking"
                onGreen -> "Save hole"
                else -> "none"
            }
            return "hole $holeRef | $screen | shot $strokeNumber | pin ${yardsToPin ?: "?"} yd | bottom button: $button " +
                "(onGreen=$onGreen canMarkBall=$canMarkBall closeToGreen=$closeToGreen) | recommended=${recommendedClub ?: "none"} | gps=${if (hasGpsFix) "yes" else "no"}"
        }

    /** The scorecard's yardage, until the first shot is taken: at the tee, that is what the player wants to know. */
    val cardYardsAtTee: Int? get() = cardYards.takeIf { shots == 0 }
}
