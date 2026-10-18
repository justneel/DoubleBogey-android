package com.maphack.doublebogey.wear.di

import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.data.exercise.ExerciseRecorder
import com.maphack.doublebogey.wear.data.exercise.ExerciseResults
import com.maphack.doublebogey.wear.data.exercise.FileExerciseResults
import com.maphack.doublebogey.wear.data.exercise.HealthServicesExerciseRecorder
import com.maphack.doublebogey.wear.data.settings.DataStoreWatchSettingsRepository
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.bag.DataStoreClubBagRepository
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.wear.data.club.DataStoreClubDistancesRepository
import com.maphack.doublebogey.wear.data.course.LocalCourseRepository
import com.maphack.doublebogey.wear.data.course.CourseRepository
import com.maphack.doublebogey.wear.data.imagery.FileImageryRepository
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.round.FileInProgressRoundStore
import com.maphack.doublebogey.wear.data.round.FileRoundRepository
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
    fun courseRepository(impl: LocalCourseRepository): CourseRepository

    @Binds
    fun imageryRepository(impl: FileImageryRepository): ImageryRepository

    @Binds
    fun clubBagRepository(impl: DataStoreClubBagRepository): ClubBagRepository

    @Binds
    fun clubDistancesRepository(impl: DataStoreClubDistancesRepository): ClubDistancesRepository

    @Binds
    fun roundRepository(impl: FileRoundRepository): RoundRepository

    @Binds
    fun exerciseResults(impl: FileExerciseResults): ExerciseResults

    @Binds
    fun exerciseRecorder(impl: HealthServicesExerciseRecorder): ExerciseRecorder

    @Binds
    fun phoneSync(impl: DataLayerPhoneSync): PhoneSync

    @Binds
    fun inProgressRoundStore(impl: FileInProgressRoundStore): InProgressRoundStore

    @Binds
    fun watchSettingsRepository(impl: DataStoreWatchSettingsRepository): WatchSettingsRepository
}
