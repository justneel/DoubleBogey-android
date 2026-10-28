package com.maphack.doublebogey.wear.di

import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.data.exercise.ExerciseRecorder
import com.maphack.doublebogey.wear.data.exercise.ExerciseResults
import com.maphack.doublebogey.wear.data.exercise.FileExerciseResults
import com.maphack.doublebogey.wear.data.exercise.HealthServicesExerciseRecorder
import com.maphack.doublebogey.wear.data.settings.InMemoryWatchSettingsRepository
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.bag.InMemoryClubBagRepository
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.wear.data.weather.InMemoryWindRepository
import com.maphack.doublebogey.wear.data.weather.WindRepository
import com.maphack.doublebogey.wear.data.club.InMemoryClubDistancesRepository
import com.maphack.doublebogey.wear.data.course.InMemoryCourseRepository
import com.maphack.doublebogey.wear.data.course.CourseRepository
import com.maphack.doublebogey.wear.data.imagery.InMemoryImageryRepository
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.round.InMemoryInProgressRoundStore
import com.maphack.doublebogey.wear.data.round.InMemoryRoundRepository
import com.maphack.doublebogey.wear.data.round.InProgressRoundStore
import com.maphack.doublebogey.wear.data.round.RoundRepository
import com.maphack.doublebogey.wear.sync.DataLayerPhoneSync
import com.maphack.doublebogey.wear.sync.PhoneSync
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun courseRepository(impl: InMemoryCourseRepository): CourseRepository

    @Binds
    fun imageryRepository(impl: InMemoryImageryRepository): ImageryRepository

    @Binds
    fun clubBagRepository(impl: InMemoryClubBagRepository): ClubBagRepository

    @Binds
    fun clubDistancesRepository(impl: InMemoryClubDistancesRepository): ClubDistancesRepository

    @Binds
    fun windRepository(impl: InMemoryWindRepository): WindRepository

    @Binds
    fun roundRepository(impl: InMemoryRoundRepository): RoundRepository

    @Binds
    fun exerciseResults(impl: FileExerciseResults): ExerciseResults

    @Binds
    fun exerciseRecorder(impl: HealthServicesExerciseRecorder): ExerciseRecorder

    @Binds
    fun phoneSync(impl: DataLayerPhoneSync): PhoneSync

    @Binds
    fun inProgressRoundStore(impl: InMemoryInProgressRoundStore): InProgressRoundStore

    @Binds
    fun watchSettingsRepository(impl: InMemoryWatchSettingsRepository): WatchSettingsRepository
}
