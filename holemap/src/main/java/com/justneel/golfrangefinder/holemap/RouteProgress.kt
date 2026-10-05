package com.justneel.golfrangefinder.holemap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay

/**
 * How far along a walk the traveling dot is, from 0 to 1. The dot travels the route in [ROUTE_TRAVEL_MS], waits at the end
 * for [ROUTE_PAUSE_MS], then starts again, while [active]. It's a function so a map reads it as it draws, and only the map
 * is redrawn as the dot moves.
 */
@Composable
fun rememberRouteProgress(active: Boolean): () -> Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (!active) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(ROUTE_TRAVEL_MS, easing = LinearEasing))
            delay(ROUTE_PAUSE_MS)
        }
    }
    return { progress.value }
}

/** How long the dot takes to travel from the player to the end of the route, and how long it waits before it starts again. */
private const val ROUTE_TRAVEL_MS = 2_400
private const val ROUTE_PAUSE_MS = 2_400L
