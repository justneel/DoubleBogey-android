package com.justneel.golfrangefinder.phone.data.server

import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.shared.api.GolfApiClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Builds a client for the server using the current token, so a change in Settings takes effect right away. */
interface ApiProvider {
    suspend fun client(): GolfApiClient
}

@Singleton
class SettingsApiProvider @Inject constructor(
    private val settings: ServerSettingsRepository,
    private val http: HttpClient,
) : ApiProvider {
    override suspend fun client(): GolfApiClient {
        return GolfApiClient(http, BuildConfig.SERVER_URL, settings.settings.first().token)
    }
}
