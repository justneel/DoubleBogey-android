package com.justneel.golfrangefinder.phone.data.server

import kotlinx.coroutines.flow.Flow

/** The token that lets the app use the server. The server's address is built in (`BuildConfig.SERVER_URL`). */
data class ServerSettings(val token: String = "")

interface ServerSettingsRepository {
    val settings: Flow<ServerSettings>
    suspend fun save(settings: ServerSettings)
}
