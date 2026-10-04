package com.justneel.golfrangefinder.phone

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.holemap.HoleMap
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame

/** A phone-sized frame: 200 units wide, as tall as the screen is relative to its width. */
private fun phoneFrame(widthDp: Int, heightDp: Int, margin: Double = 14.0) =
    SceneFrame.rectangle(width = 200.0, height = 200.0 * heightDp / widthDp, margin = margin)

@Composable
private fun PhoneHoleMap(holeRef: Int, fraction: Double) {
    val hole = Fixtures.course.holes.first { it.ref == holeRef }
    val player = hole.pointAlong(Geo.polylineLengthMeters(hole.line) * fraction)
    val scene = HoleLayout.build(hole, player, frame = phoneFrame(390, 844, margin = 22.0))
    PhonePreview { HoleMap(scene, sampleImagery(holeRef), Modifier.fillMaxSize()) }
}

@PreviewTest
@Preview(name = "Map hole 1 on the tee", widthDp = 390, heightDp = 844)
@Composable
fun PhoneMapHole1() = PhoneHoleMap(holeRef = 1, fraction = 0.0)

@PreviewTest
@Preview(name = "Map hole 3 after the tee shot", widthDp = 390, heightDp = 844)
@Composable
fun PhoneMapHole3() = PhoneHoleMap(holeRef = 3, fraction = 0.35)

@PreviewTest
@Preview(name = "Map hole 8 approach", widthDp = 390, heightDp = 844)
@Composable
fun PhoneMapHole8() = PhoneHoleMap(holeRef = 8, fraction = 0.6)
