package com.justneel.golfrangefinder.phone.data.server

import com.justneel.golfrangefinder.shared.api.GolfApiClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The server address hasn't been set up yet. */
class ServerNotConfiguredException : Exception("Set the server address in Settings first.")

/** Builds a client for the server using the current settings, so a change in Settings takes effect right away. */
interface ApiProvider {
    suspend fun client(): GolfApiClient
}

@Singleton
class SettingsApiProvider @Inject constructor(
    private val settings: ServerSettingsRepository,
    private val http: HttpClient,
) : ApiProvider {
    override suspend fun client(): GolfApiClient {
        val current = settings.settings.first()
        if (!current.isConfigured) throw ServerNotConfiguredException()
        return GolfApiClient(http, current.baseUrl, current.token)
    }
}
