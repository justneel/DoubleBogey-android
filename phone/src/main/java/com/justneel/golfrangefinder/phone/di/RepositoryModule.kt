package com.justneel.golfrangefinder.phone.di

import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.bag.DataStoreClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.course.FileCourseRepository
import com.justneel.golfrangefinder.phone.data.location.CurrentLocationProvider
import com.justneel.golfrangefinder.phone.data.location.FusedCurrentLocationProvider
import com.justneel.golfrangefinder.phone.data.location.HeadingSource
import com.justneel.golfrangefinder.phone.data.location.SimulatableHeadingSource
import com.justneel.golfrangefinder.phone.data.location.SimulatableLocationSource
import com.justneel.golfrangefinder.phone.data.location.PlayerLocationSource
import com.justneel.golfrangefinder.phone.data.course.DecodingHoleImageryLoader
import com.justneel.golfrangefinder.phone.data.imagery.CourseImagery
import com.justneel.golfrangefinder.phone.data.imagery.CourseTileStore
import com.justneel.golfrangefinder.phone.data.imagery.EsriTileSource
import com.justneel.golfrangefinder.phone.data.imagery.FileCourseTileStore
import com.justneel.golfrangefinder.phone.data.imagery.TileCourseImagery
import com.justneel.golfrangefinder.phone.data.imagery.TileSource
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.sync.WatchDebugLink
import com.justneel.golfrangefinder.phone.sync.WatchLauncher
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.phone.data.health.ExerciseWriter
import com.justneel.golfrangefinder.phone.data.health.FileExerciseResults
import com.justneel.golfrangefinder.phone.data.health.HealthConnectExerciseWriter
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.data.settings.DataStoreAppSettingsRepository
import com.justneel.golfrangefinder.phone.sync.SettingsAwareWatchConnection
import com.justneel.golfrangefinder.phone.sync.SettingsAwareWatchDebugLink
import com.justneel.golfrangefinder.phone.sync.SettingsAwareWatchLauncher
import com.justneel.golfrangefinder.phone.sync.SettingsAwareWatchSync
import com.justneel.golfrangefinder.phone.sync.WatchConnection
import com.justneel.golfrangefinder.phone.data.round.FileInProgressRoundStore
import com.justneel.golfrangefinder.phone.data.round.FileRoundRepository
import com.justneel.golfrangefinder.phone.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.sync.WatchSync
import com.justneel.golfrangefinder.phone.data.server.ApiProvider
import com.justneel.golfrangefinder.phone.data.server.DataStoreServerSettingsRepository
import com.justneel.golfrangefinder.phone.data.server.ServerSettingsRepository
import com.justneel.golfrangefinder.phone.data.server.SettingsApiProvider
import com.justneel.golfrangefinder.phone.data.network.ConnectivityNetworkMonitor
import com.justneel.golfrangefinder.phone.data.network.NetworkMonitor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun courseRepository(impl: FileCourseRepository): CourseRepository

    @Binds
    fun clubBagRepository(impl: DataStoreClubBagRepository): ClubBagRepository

    @Binds
    fun roundRepository(impl: FileRoundRepository): RoundRepository

    @Binds
    fun inProgressRoundStore(impl: FileInProgressRoundStore): InProgressRoundStore

    @Binds
    fun watchSync(impl: SettingsAwareWatchSync): WatchSync

    @Binds
    fun exerciseResults(impl: FileExerciseResults): ExerciseResults

    @Binds
    fun exerciseWriter(impl: HealthConnectExerciseWriter): ExerciseWriter

    @Binds
    fun appSettingsRepository(impl: DataStoreAppSettingsRepository): AppSettingsRepository

    @Binds
    fun serverSettingsRepository(impl: DataStoreServerSettingsRepository): ServerSettingsRepository

    @Binds
    fun apiProvider(impl: SettingsApiProvider): ApiProvider

    @Binds
    fun networkMonitor(impl: ConnectivityNetworkMonitor): NetworkMonitor

    @Binds
    fun currentLocationProvider(impl: FusedCurrentLocationProvider): CurrentLocationProvider

    @Binds
    fun playerLocationSource(impl: SimulatableLocationSource): PlayerLocationSource

    @Binds
    fun headingSource(impl: SimulatableHeadingSource): HeadingSource

    @Binds
    fun watchConnection(impl: SettingsAwareWatchConnection): WatchConnection

    @Binds
    fun watchDebugLink(impl: SettingsAwareWatchDebugLink): WatchDebugLink

    @Binds
    fun watchLauncher(impl: SettingsAwareWatchLauncher): WatchLauncher

    @Binds
    fun holeImageryLoader(impl: DecodingHoleImageryLoader): HoleImageryLoader

    @Binds
    fun courseImagery(impl: TileCourseImagery): CourseImagery

    @Binds
    fun courseTileStore(impl: FileCourseTileStore): CourseTileStore

    @Binds
    fun tileSource(impl: EsriTileSource): TileSource
}
