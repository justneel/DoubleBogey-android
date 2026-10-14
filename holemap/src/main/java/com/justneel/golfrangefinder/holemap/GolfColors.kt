package com.justneel.golfrangefinder.holemap

import androidx.compose.ui.graphics.Color

/** Colors used by the hole map, matching the design mocks. */
object GolfColors {
    val Rough = Color(0xFF0A140C)
    val Fairway = Color(0xFF2D6A35)
    val FairwayEdge = Color(0xFF3D8A48)
    val Green = Color(0xFF5CC468)
    val GreenEdge = Color(0xFF9BE8A3)
    val Sand = Color(0xFFE2CF94)
    val SandEdge = Color(0xFFF4E8BD)
    val Water = Color(0xFF2F7FD1)
    val WaterEdge = Color(0xFF66AEF2)
    val Accent = Color(0xFFFFD54F)
    val Player = Color(0xFF4DA3FF)
    /** The player's arrow while the map guides them to the next tee. */
    val Navigation = Color(0xFF22C55E)
    val Pin = Color(0xFFFF5252)
    val GoodHit = Color(0xFF2D6A35)
    val BadHit = Color(0xFF7A2A2A)
    val Muted = Color(0xFF9BD3A0)

    /** The thin ring around the dot at the spot of a shot. */
    val ShotRing = Color(0xFF1E6B34)

    /** The dot at the spot of a shot the player rated a good hit, and a bad one. Shots that aren't rated keep the [Accent] dot. */
    val GoodShotDot = Color(0xFF3DDC61)
    val BadShotDot = Color(0xFFFF4D4D)
}
