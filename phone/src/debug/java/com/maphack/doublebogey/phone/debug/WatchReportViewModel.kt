package com.maphack.doublebogey.phone.debug

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.Async
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.Uninitialized
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.settings.WatchSettings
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

/** The watch's screenshot, as the dialog shows it: the picture, or why there isn't one. */
data class WatchScreenshotShown(val file: File?, val problem: String?)

data class WatchReportViewState(
    /** True while the dialog is up: from the tap on the button until the report is saved, discarded or has failed. */
    val open: Boolean = false,
    /** The watch's screenshot. [Loading] shows a placeholder, and it can arrive while the player is already typing. */
    val screenshot: Async<WatchScreenshotShown> = Uninitialized,
    /** What the player says is wrong with the screen. */
    val note: String = "",
    /** True once the player has saved and the rest of the report is still coming in from the watch. */
    val processing: Boolean = false,
    /** Why the report didn't arrive, for the player. */
    val error: String? = null,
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
 * Debug builds only: **Screenshot the watch**. The dialog opens at once, so the player can start writing what is wrong. The
 * watch's screenshot fills in when it arrives, ahead of the rest of the report. **Save** keeps the note with the report, and if the
 * rest is still on its way the dialog says it is processing until it lands (see [WatchReportStore]).
 */
@HiltViewModel
class WatchReportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: RoundSession,
    private val settings: AppSettingsRepository,
    private val source: WatchReportSource,
) : ViewModel() {
    private val store = WatchReportStore(context.filesDir)
    private val uiStateFlow = MutableStateFlow(WatchReportViewState(waiting = store.waiting().size))
    val uiState: StateFlow<WatchReportViewState> = uiStateFlow.asStateFlow()

    /** One tap on the button: the report being collected, and what the player has done with its dialog meanwhile. */
    private class Take(val id: String) {
        var reportReady = false
        var saveRequested = false
        var discarded = false
        var screenshotFile: File? = null
    }

    private var current: Take? = null

    fun onTakeScreenshot() {
        val state = uiStateFlow.value
        if (state.open && state.error == null) return
        // A try after a failure starts over.
        current?.let { abandon(it) }
        val take = Take("${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}")
        current = take
        uiStateFlow.value = WatchReportViewState(open = true, screenshot = Loading(), waiting = store.waiting().size)
        viewModelScope.launch {
            val request = runCatching { source.request(take.id) }.getOrElse { return@launch fail(take, it) }
            // The picture comes first and can arrive while the player is typing.
            launch {
                val shown = runCatching { request.screenshot() }
                    .map { WatchScreenshotShown(it.png, it.problem) }
                    // The report that follows says why there is no picture in report.json, so this isn't an error.
                    .getOrElse { WatchScreenshotShown(null, it.message) }
                take.screenshotFile = shown.file
                if (take.discarded || current !== take) shown.file?.delete() else uiStateFlow.update { it.copy(screenshot = Success(shown)) }
            }
            val folder = runCatching { request.report().also { withContext(Dispatchers.IO) { addPhoneState(it) } } }
                .getOrElse { return@launch fail(take, it) }
            take.reportReady = true
            when {
                take.discarded -> store.delete(take.id)
                take.saveRequested -> {
                    writeNote(take)
                    if (current === take) close()
                }
            }
        }
    }

    fun onNoteChanged(note: String) = uiStateFlow.update { it.copy(note = note) }

    /** Keeps the report with the note. With the rest of the report still arriving, it waits for it, and the dialog says it is processing. */
    fun onSave() {
        val take = current ?: return
        if (uiStateFlow.value.processing) return
        if (take.reportReady) {
            writeNote(take)
            close()
        } else {
            take.saveRequested = true
            uiStateFlow.update { it.copy(processing = true) }
        }
    }

    /** Deletes the report. If it hasn't all arrived yet, it is deleted when it does. */
    fun onDiscard() {
        current?.let { abandon(it) }
        close()
    }

    /** Closes the dialog after a report that failed. */
    fun onClose() {
        current?.let { abandon(it) }
        close()
    }

    private fun abandon(take: Take) {
        take.discarded = true
        if (take.reportReady) store.delete(take.id)
    }

    private fun writeNote(take: Take) {
        val meta = store.meta(take.id) ?: return
        store.writeMeta(meta.copy(note = uiStateFlow.value.note.trim()))
    }

    private fun fail(take: Take, error: Throwable) {
        if (current !== take || take.discarded) return
        uiStateFlow.update { it.copy(processing = false, error = error.message ?: "The watch didn't send a report.") }
    }

    private fun close() {
        current?.screenshotFile?.delete()
        current = null
        uiStateFlow.value = WatchReportViewState(waiting = store.waiting().size)
    }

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
