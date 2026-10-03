package com.justneel.golfrangefinder.phone.data.server

import kotlinx.coroutines.flow.Flow

/** Where the backend server is, and the token that lets the app use it. */
data class ServerSettings(val baseUrl: String = "", val token: String = "") {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()
}

interface ServerSettingsRepository {
    val settings: Flow<ServerSettings>
    suspend fun save(settings: ServerSettings)
}
