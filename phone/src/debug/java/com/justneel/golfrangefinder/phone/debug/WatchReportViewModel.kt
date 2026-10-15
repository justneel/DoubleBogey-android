package com.justneel.golfrangefinder.phone.debug

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.shared.debug.WatchReport
import com.justneel.golfrangefinder.shared.round.HoleTracking
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundSnapshot
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** A report the watch sent, as the dialog shows it. */
data class WatchReportShown(val id: String, val screenshot: File?, val problem: String?)

data class WatchReportViewState(
    /** The report being asked for or reviewed. [Uninitialized] means the dialog is closed. */
    val report: Async<WatchReportShown> = Uninitialized,
    /** What the player says is wrong with the screen. */
    val note: String = "",
    /** Reports on the phone that no one has pulled to the computer yet. */
    val waiting: Int = 0,
)

/** What the phone knew when the report was taken, saved beside the watch's report in `phone-state.json`. */
@Serializable
private data class PhoneState(
    val round: RoundSnapshot?,
    val tracking: HoleTracking,
    val finishedRoundId: String?,
    val roundDiscarded: Boolean,
    val watchSyncFailed: Boolean,
    val watchSettings: WatchSettings,
)

/**
 * Debug builds only: **Screenshot the watch**. It asks the watch for a report, shows the screenshot so the player can write what is
 * wrong with it, and keeps the report and the note on the phone (see [WatchReportStore]).
 */
@HiltViewModel
class WatchReportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: RoundSession,
    private val settings: AppSettingsRepository,
) : ViewModel() {
    private val store = WatchReportStore(context.filesDir)
    private val uiStateFlow = MutableStateFlow(WatchReportViewState(waiting = store.waiting().size))
    val uiState: StateFlow<WatchReportViewState> = uiStateFlow.asStateFlow()

    fun onTakeScreenshot() {
        if (uiStateFlow.value.report is Loading<*>) return
        uiStateFlow.update { it.copy(report = Loading(), note = "") }
        viewModelScope.launch {
            val id = "${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}"
            val result = runCatching {
                val folder = WatchReportReceiver.request(context, id)
                withContext(Dispatchers.IO) { addPhoneState(folder) }
                WatchReportShown(id, store.screenshot(id), problem = problemOf(folder))
            }
            uiStateFlow.update { it.copy(report = result.fold<Async<WatchReportShown>, WatchReportShown>({ shown -> Success(shown) }, { error -> Fail(error) })) }
        }
    }

    fun onNoteChanged(note: String) = uiStateFlow.update { it.copy(note = note) }

    /** Keeps the report with the note. */
    fun onSave() {
        val shown = uiStateFlow.value.report() ?: return
        val meta = store.meta(shown.id)
        if (meta != null) store.writeMeta(meta.copy(note = uiStateFlow.value.note.trim()))
        close()
    }

    /** Deletes the report. */
    fun onDiscard() {
        uiStateFlow.value.report()?.let { store.delete(it.id) }
        close()
    }

    /** Closes the dialog after a report that failed. */
    fun onClose() = close()

    private fun close() = uiStateFlow.update { WatchReportViewState(waiting = store.waiting().size) }

    private fun problemOf(folder: File): String? =
        runCatching { WatchReport.fromJson(File(folder, WatchReport.FILE).readText()).screenshotProblem }.getOrNull()

    /** The phone's side of the same moment: its copy of the round, what it tracks, the settings it sends, and the end of its debug log. */
    private suspend fun addPhoneState(folder: File) {
        val state = session.state.value
        val phone = PhoneState(
            round = state.round?.let(RoundEngine::snapshot),
            tracking = state.tracking,
            finishedRoundId = state.finishedRoundId,
            roundDiscarded = state.roundDiscarded,
            watchSyncFailed = state.watchSyncFailed,
            watchSettings = settings.settings.first().forWatch,
        )
        File(folder, "phone-state.json").writeText(Json { prettyPrint = true; encodeDefaults = true }.encodeToString(PhoneState.serializer(), phone))
        File(folder, "phone-debug-log.txt").writeText(DebugLog.entries().asReversed().joinToString("\n"))
    }
}
