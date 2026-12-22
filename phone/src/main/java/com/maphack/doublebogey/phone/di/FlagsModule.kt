package com.maphack.doublebogey.phone.di

import com.maphack.doublebogey.shared.flags.FeatureFlags
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object FlagsModule {
    @Provides
    @Singleton
    fun provideFeatureFlags(): FeatureFlags = FeatureFlags()
}
