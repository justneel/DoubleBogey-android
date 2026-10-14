package com.justneel.golfrangefinder.phone.data.health

import android.content.Context
import com.justneel.golfrangefinder.phone.di.IODispatcher
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What the watch measured during each round, kept so the round's summary can show it. Separate from what Health Connect holds. */
interface ExerciseResults {
    suspend fun save(summary: ExerciseSummary)

    /** Forgets the exercise of [roundId], when the round is deleted. */
    suspend fun delete(roundId: String)

    /** The exercise of [roundId], and again when it arrives or changes. Null until the watch has sent it. */
    fun observe(roundId: String): Flow<ExerciseSummary?>
}

/** Keeps each exercise as a JSON file in the app's private storage. */
@Singleton
class FileExerciseResults @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExerciseResults {
    private val directory: File get() = File(context.filesDir, "exercise").also { it.mkdirs() }
    private val saves = MutableStateFlow(0)

    override suspend fun save(summary: ExerciseSummary) {
        withContext(ioDispatcher) { File(directory, "${summary.roundId}.json").writeText(summary.toJson()) }
        saves.value++
    }

    override suspend fun delete(roundId: String) {
        withContext(ioDispatcher) { File(directory, "$roundId.json").delete() }
        saves.value++
    }

    override fun observe(roundId: String): Flow<ExerciseSummary?> =
        saves.map { File(directory, "$roundId.json").takeIf { it.exists() }?.let { ExerciseSummary.fromJson(it.readText()) } }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
}
