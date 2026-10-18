package com.maphack.doublebogey.wear.round

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.wear.compose.material3.TimeText
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.holemap.PlainMapStyle
import com.maphack.doublebogey.holemap.WalkMap
import com.maphack.doublebogey.holemap.rememberRouteProgress
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.holemap.GolfColors

/** After a hole: a map that leads the player to the next tee. */
@Composable
fun NextTeeUI(nextTee: NextTeeState, imagery: HoleImagery?, backdrop: HoleImagery?, unit: DistanceUnit = DistanceUnit.Yards) {
    Box(Modifier.fillMaxSize()) {
        NextTeeMapLayer(nextTee, imagery, backdrop, unit)
        NextTeeOverlay(nextTee)
    }
}

/** The map that leads the player to the next tee, drawn and nothing else. The round screen keeps it under its pages. */
@Composable
fun NextTeeMapLayer(nextTee: NextTeeState, imagery: HoleImagery?, backdrop: HoleImagery?, unit: DistanceUnit = DistanceUnit.Yards) {
    Box(
        Modifier
            .fillMaxSize()
            .background(GolfColors.Rough),
    ) {
        // The dot travels from the player to the tee, waits, and goes again.
        WalkMap(nextTee.scene, imagery, backdrop = backdrop, routeProgress = rememberRouteProgress(active = true), plainStyle = PlainMapStyle.Dark, unit = unit)
    }
}

/** The walk's page, over its map: the time, and the title that names the hole the round is already on. */
@Composable
fun NextTeeOverlay(nextTee: NextTeeState, showTime: Boolean = true) {
    Box(Modifier.fillMaxSize()) {
        if (showTime) TimeText()
        HoleInfoList(nextTee.holeRef, nextTee.par, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
    }
}
