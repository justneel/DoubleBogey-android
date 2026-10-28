package com.maphack.doublebogey.phone.round

import com.maphack.doublebogey.shared.weather.WindKind
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.round.ShotRating
import com.maphack.doublebogey.shared.route.PathRoute
import com.maphack.doublebogey.shared.model.Hole

enum class ConfirmStep { Club, Rating }

data class SwingOption(val id: String, val name: String, val carryYards: Int)

data class ClubOption(val id: String, val name: String, val shortName: String, val swings: List<SwingOption> = emptyList(), val carryYards: Int = 0)

/** The swing the player is confirming as a shot. */
data class ConfirmState(
    val step: ConfirmStep,
    val clubs: List<ClubOption>,
    val suggestedClubId: String?,
    val selectedClub: ClubOption? = null,
    /** The swing the suggested club should be hit with, when it has swings. Null is a full swing. */
    val suggestedSwingId: String? = null,
    /** The swing the player picked. Null is a full swing, once [swingPicked]. */
    val selectedSwingId: String? = null,
    /** True once the player has picked a swing, a full swing included. Until then, the suggested swing counts. */
    val swingPicked: Boolean = false,
    /** The stroke this shot will be. */
    val strokeNumber: Int,
    /** How far the swing was from the pin, when the hole has a green. */
    val yardsToPin: Int? = null,
    /** False when Settings turn rating off: the sheet then has no thumbs, and choosing a club confirms the shot. */
    val rateHits: Boolean = true,
    val unit: DistanceUnit = DistanceUnit.Yards,
)

/** A shot already taken, to show on the map where it was hit. */
data class ShotOnMap(
    val position: LatLng,
    val club: String,
    /** The stroke it is, for a confirmed shot of the hole being played. Zero for a shot on another hole. */
    val strokeNumber: Int = 0,
    val yards: Int? = null,
    val rating: ShotRating? = null,
) {
    /** Only the hole being played can have a shot taken away. */
    val canDelete: Boolean get() = strokeNumber > 0
}

/** A direction on the phone's screen. The map turns so the target is up, so Up walks toward it. */
enum class SimulationDirection { Up, Down, Left, Right }

data class RoundViewState(
    val loading: Boolean = true,
    /** The unit distances are shown in. */
    val unit: DistanceUnit = DistanceUnit.Yards,
    /** True when the player rates their hits, so the dot at each shot on the map is green or red. Otherwise it's yellow. */
    val rateHits: Boolean = true,
    /** False once the round is over, or when there never was one. */
    val hasRound: Boolean = false,
    /** The hole on the map. It's the hole being played, unless the player looked at another one. */
    val hole: Hole? = null,
    val holeRef: Int = 1,
    /** Null when neither the scorecard nor the map gives the hole's par. */
    val par: Int? = null,
    val lengthYards: Int = 0,
    val isCurrentHole: Boolean = true,
    /**
     * True when the hole on the map is an earlier hole than the one being played. The screen then shows its score to fix,
     * or to fill in if it was skipped, in place of the buttons for playing the hole.
     */
    val editingPastHole: Boolean = false,
    /** The hole being played, for the way back after looking at another hole. */
    val currentHoleRef: Int = 1,
    val canGoToPreviousHole: Boolean = false,
    val canGoToNextHole: Boolean = false,
    /** The player has reached the green, or marked it, so the hole can be saved. */
    val onGreen: Boolean = false,
    /** Confirmed shots on the hole being played. */
    val shotsOnHole: Int = 0,
    /** The club the app recommends for the distance to the pin, and how far the shot plays. Null when there's nothing to recommend. */
    val recommendation: ClubRecommendationState? = null,
    /** The wind over the course, as it meets the line to the pin. Null when the setting is off or the wind isn't known. */
    val wind: WindState? = null,
    /** How far the previous shot went, once the player has walked to the ball. */
    val lastShotYards: Int? = null,
    /** The shot the player tapped on the map, to delete it. */
    val selectedShot: ShotOnMap? = null,
    /** True when the player is on the green or close to it, so the distances to the hole's features are left off. */
    val closeToGreen: Boolean = false,
    /** True when the last shot has no end yet and the player is at the green, so they can say the ball is here. */
    val canMarkBall: Boolean = false,
    /** The player's position from the phone's GPS. */
    val position: LatLng? = null,
    val accuracyMeters: Float? = null,
    val imagery: HoleImagery? = null,
    /** An image of the whole course, drawn under [imagery] so the ground between holes has a map. */
    val backdrop: HoleImagery? = null,
    /** True after a hole is saved, until the player gets to the next tee. The screen then shows the next hole with the way to its tee. */
    val walkingToTee: Boolean = false,
    /** While [walkingToTee], the way to the tee along the course's paths, from the player to the tee. Null: the walk is a straight line. */
    val walkRoute: PathRoute? = null,
    /** The way the player faces, in degrees clockwise from true north. The map turns to it on the way to a tee. Null without a compass: the tee is up then. */
    val headingDegrees: Double? = null,
    val watchConnected: Boolean = false,
    /** False when the player turned off the watch in Settings. */
    val watchEnabled: Boolean = true,
    /** The putts the stepper shows on the green. */
    val putts: Int = 2,
    /** True when the player swiped back from the panel that saves the hole. The map shows a Save score button to bring it back. */
    val greenPanelHidden: Boolean = false,
    /** Penalty strokes added so far on the hole in play, for the map. */
    val penaltyStrokes: Int = 0,
    /** Penalty strokes on the hole, as the stepper shows them: the ones added so far on the hole, or what the player changed them to. */
    val penalties: Int = 0,
    /** Strokes the player added to, or took off, the shots to the green with the stepper. */
    val strokeAdjustment: Int = 0,
    val confirm: ConfirmState? = null,
    /** The hole after the one being played, or null on the last hole. */
    val nextHoleRef: Int? = null,
    /** The shots taken on the hole on the map, with the club of each. */
    val shots: List<ShotOnMap> = emptyList(),
    /** Where the player said the last shot ended, before putting. Only for the hole in play. */
    val ballAt: LatLng? = null,
    /** A spot the player tapped on the map, to measure to. */
    val measureTarget: LatLng? = null,
    /** True while the "Simulate location" setting is on, in debug builds. The map then offers the arrows that move the virtual player. */
    val simulating: Boolean = false,
    /** Set when the round is saved, so the screen can move on. */
    val finishedRoundId: String? = null,
) {
    /** The stroke the player is about to hit. */
    val strokeNumber: Int get() = shotsOnHole + 1

    /** The shots to the green the stepper shows: the shots the watch recorded, plus the player's changes. */
    val shotsToGreen: Int get() = (shotsOnHole + strokeAdjustment).coerceAtLeast(0)

    /** The score if the hole were saved now. */
    val holeStrokes: Int get() = shotsToGreen + putts + penalties
}

/**
 * A recommended club. [club] is its short name, such as "7i", or "PW · Half swing" for a swing. [playsLikeYards] is set only when the
 * climb or drop to the pin changes how far the shot plays, and then the club was picked for it rather than for [yardsToPin].
 */
data class ClubRecommendationState(val club: String, val yardsToPin: Int, val playsLikeYards: Int? = null) {
    /** Yards the shot plays beyond the measured distance: positive uphill, negative downhill. Null when it plays as it measures. */
    val adjustmentYards: Int? get() = playsLikeYards?.minus(yardsToPin)
}

/** The wind for the round screen: its speed in the player's unit ("9 mph"), how it meets the line from the player to the pin, and the way it blows (0 is toward the pin, the top of the map). */
data class WindState(val speed: String, val kind: WindKind, val towardDegrees: Float = 0f)
