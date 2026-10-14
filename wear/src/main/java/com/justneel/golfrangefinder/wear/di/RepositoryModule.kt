package com.justneel.golfrangefinder.wear.di

import com.justneel.golfrangefinder.wear.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.wear.data.exercise.ExerciseRecorder
import com.justneel.golfrangefinder.wear.data.exercise.ExerciseResults
import com.justneel.golfrangefinder.wear.data.exercise.FileExerciseResults
import com.justneel.golfrangefinder.wear.data.exercise.HealthServicesExerciseRecorder
import com.justneel.golfrangefinder.wear.data.settings.DataStoreWatchSettingsRepository
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import com.justneel.golfrangefinder.wear.data.bag.DataStoreClubBagRepository
import com.justneel.golfrangefinder.wear.data.course.LocalCourseRepository
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.imagery.FileImageryRepository
import com.justneel.golfrangefinder.wear.data.imagery.ImageryRepository
import com.justneel.golfrangefinder.wear.data.round.FileInProgressRoundStore
import com.justneel.golfrangefinder.wear.data.round.FileRoundRepository
import com.justneel.golfrangefinder.wear.data.round.InProgressRoundStore
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import com.justneel.golfrangefinder.wear.sync.DataLayerPhoneSync
import com.justneel.golfrangefinder.wear.sync.PhoneSync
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
