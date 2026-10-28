package com.maphack.doublebogey.phone.sync

import android.content.Context
import com.maphack.doublebogey.datalayer.deleteItems
import com.maphack.doublebogey.datalayer.sendJson
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.debug.DebugLog
import com.maphack.doublebogey.phone.di.ApplicationScope
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.shared.sync.SyncPaths
import com.maphack.doublebogey.shared.weather.OpenMeteoClient
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.shared.weather.windPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the wind over the course of the round in progress. While **Show the wind** is on and a round is under way, it asks Open-Meteo for the
 * wind at the course, again every [REFRESH_MS], and sends it to the watch at `SyncPaths.WIND`. Turning the setting off, or ending the round,
 * stops the requests, clears [wind] and removes the item from the Data Layer, so the watch stops showing it.
 *
 * A request that fails keeps the last wind (it is a forecast for the area, so a short gap changes little) and tries again in
 * [RETRY_MS]. After [STALE_AFTER_MS] without an answer the wind is dropped, since an old reading would mislead.
 */
@Singleton
class WindFeed @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
    session: RoundSession,
    appSettings: AppSettingsRepository,
    http: HttpClient,
) {
    private val client = OpenMeteoClient(http)
    private val windFlow = MutableStateFlow<Wind?>(null)

    /** The wind over the course, or null while it's off, not fetched yet, or out of date. */
    val wind: StateFlow<Wind?> = windFlow.asStateFlow()

    init {
        scope.launch {
            val enabled = appSettings.settings.map { it.showWind }.distinctUntilChanged()
            val course = session.state.map { it.round?.course }.distinctUntilChanged { a, b -> a?.osmId == b?.osmId }
            combine(enabled, course) { on, current -> current.takeIf { on } }
                .distinctUntilChanged { a, b -> a?.osmId == b?.osmId }
                .collectLatest { current ->
                    if (current == null) {
                        windFlow.value = null
                        runCatching { deleteItems(context, SyncPaths.WIND) }
                        return@collectLatest
                    }
                    val at = current.windPoint() ?: return@collectLatest
                    var lastAnswerMs = System.currentTimeMillis()
                    while (true) {
                        val result = runCatching { client.wind(at) }
                        val fresh = result.getOrNull()
                        if (fresh != null) {
                            lastAnswerMs = System.currentTimeMillis()
                            windFlow.value = fresh
                            val sent = runCatching { sendJson(context, SyncPaths.WIND, fresh.toJson()) }
                            DebugLog.log("Phone wind") { "${fresh.mph} mph from ${fresh.fromDegrees.toInt()} degrees, sent to the watch ok=${sent.isSuccess}" }
                        } else {
                            DebugLog.log("Phone wind") { "no wind: " + (result.exceptionOrNull()?.toString() ?: "the answer had none") }
                            if (System.currentTimeMillis() - lastAnswerMs > STALE_AFTER_MS && windFlow.value != null) {
                                windFlow.value = null
                                runCatching { deleteItems(context, SyncPaths.WIND) }
                            }
                        }
                        delay(if (fresh != null) REFRESH_MS else RETRY_MS)
                    }
                }
        }
    }

    private companion object {
        const val REFRESH_MS = 20 * 60_000L
        const val RETRY_MS = 60_000L
        const val STALE_AFTER_MS = 90 * 60_000L
    }
}
