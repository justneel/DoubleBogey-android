package com.justneel.golfrangefinder.phone.di

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object NetworkModule {
    @Provides
    @Singleton
    fun provideHttpClient(): HttpClient = HttpClient {
        install(HttpTimeout) {
            // Imagery images are large, so give the server time.
            requestTimeoutMillis = 120_000
            connectTimeoutMillis = 10_000
        }
    }
}
