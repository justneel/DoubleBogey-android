package com.justneel.golfrangefinder.wear.debug

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay

/** The debug log, newest line first. Debug builds only: release builds have an empty version of this screen. */
class DebugLogUI(private val onBack: () -> Unit) {
    @Composable
    fun Content() {
        BackHandler(onBack = onBack)
        var lines by remember { mutableStateOf(DebugLog.entries().take(MAX_SHOWN)) }
        LaunchedEffect(Unit) {
            while (true) {
                lines = DebugLog.entries().take(MAX_SHOWN)
                delay(1_000)
            }
        }
        val listState = rememberTransformingLazyColumnState()
        ScreenScaffold(scrollState = listState) { contentPadding ->
            TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
                item { Text("Debug log", fontSize = 14.sp) }
                item { Button(onClick = { DebugLog.clear(); lines = emptyList() }, Modifier.fillMaxWidth()) { Text("Clear") } }
                lines.forEach { line ->
                    item { Text(line, fontSize = 9.sp, fontFamily = FontFamily.Monospace) }
                }
            }
        }
    }

    private companion object {
        const val MAX_SHOWN = 60
    }
}
