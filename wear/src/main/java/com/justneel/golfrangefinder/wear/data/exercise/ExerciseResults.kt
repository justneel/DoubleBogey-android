package com.justneel.golfrangefinder.wear.data.exercise

import android.content.Context
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import com.justneel.golfrangefinder.wear.di.IODispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** What the watch measured during a round, kept so the round's summary can show it. */
interface ExerciseResults {
    suspend fun save(summary: ExerciseSummary)

    /** The exercise of [roundId], or null if it wasn't recorded. */
    suspend fun get(roundId: String): ExerciseSummary?
}

/** Keeps each exercise as a JSON file in the app's private storage. */
class FileExerciseResults @Inject constructor(
    @ApplicationContext private val context: Context,
    @IODispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExerciseResults {
    private val directory: File get() = File(context.filesDir, "exercise").also { it.mkdirs() }

    override suspend fun save(summary: ExerciseSummary) = withContext(ioDispatcher) {
        File(directory, "${summary.roundId}.json").writeText(summary.toJson())
    }

    override suspend fun get(roundId: String): ExerciseSummary? = withContext(ioDispatcher) {
        File(directory, "$roundId.json").takeIf { it.exists() }?.let { ExerciseSummary.fromJson(it.readText()) }
    }
}
