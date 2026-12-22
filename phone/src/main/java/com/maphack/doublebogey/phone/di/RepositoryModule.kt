package com.maphack.doublebogey.phone.di

import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.bag.DataStoreClubBagRepository
import com.maphack.doublebogey.phone.data.course.CourseRepository
import com.maphack.doublebogey.phone.data.course.FileCourseRepository
import com.maphack.doublebogey.phone.data.location.CurrentLocationProvider
import com.maphack.doublebogey.phone.data.location.FusedCurrentLocationProvider
import com.maphack.doublebogey.phone.data.location.HeadingSource
import com.maphack.doublebogey.phone.data.location.SimulatableHeadingSource
import com.maphack.doublebogey.phone.data.location.SimulatableLocationSource
import com.maphack.doublebogey.phone.data.location.PlayerLocationSource
import com.maphack.doublebogey.phone.data.course.DecodingHoleImageryLoader
import com.maphack.doublebogey.phone.data.imagery.CourseImagery
import com.maphack.doublebogey.phone.data.imagery.CourseTileStore
import com.maphack.doublebogey.phone.data.imagery.EsriTileSource
import com.maphack.doublebogey.phone.data.imagery.FileCourseTileStore
import com.maphack.doublebogey.phone.data.imagery.TileCourseImagery
import com.maphack.doublebogey.phone.data.imagery.TileSource
import com.maphack.doublebogey.phone.data.course.HoleImageryLoader
import com.maphack.doublebogey.phone.sync.WatchDebugLink
import com.maphack.doublebogey.phone.sync.WatchLauncher
import com.maphack.doublebogey.phone.data.flags.DataStoreFlagConfigRepository
import com.maphack.doublebogey.phone.data.flags.FlagConfigRepository
import com.maphack.doublebogey.phone.data.health.ExerciseResults
import com.maphack.doublebogey.phone.data.health.ExerciseWriter
import com.maphack.doublebogey.phone.data.health.FileExerciseResults
import com.maphack.doublebogey.phone.data.health.HealthConnectExerciseWriter
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.data.settings.DataStoreAppSettingsRepository
import com.maphack.doublebogey.phone.sync.SettingsAwareWatchConnection
import com.maphack.doublebogey.phone.sync.SettingsAwareWatchDebugLink
import com.maphack.doublebogey.phone.sync.SettingsAwareWatchLauncher
import com.maphack.doublebogey.phone.sync.SettingsAwareWatchSync
import com.maphack.doublebogey.phone.sync.WatchConnection
import com.maphack.doublebogey.phone.data.round.FileInProgressRoundStore
import com.maphack.doublebogey.phone.data.round.FileRoundRepository
import com.maphack.doublebogey.phone.data.round.InProgressRoundStore
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.phone.data.server.ApiProvider
import com.maphack.doublebogey.phone.data.server.DataStoreServerSettingsRepository
import com.maphack.doublebogey.phone.data.server.ServerSettingsRepository
import com.maphack.doublebogey.phone.data.server.SettingsApiProvider
import com.maphack.doublebogey.phone.data.network.ConnectivityNetworkMonitor
import com.maphack.doublebogey.phone.data.network.NetworkMonitor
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
    fun flagConfigRepository(impl: DataStoreFlagConfigRepository): FlagConfigRepository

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
