package com.maphack.doublebogey.phone.debug

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.round.session.SessionState
import com.maphack.doublebogey.shared.debug.ReportMeta
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** **Screenshot the watch**: the dialog opens at once, the picture fills in when it arrives, and a save waits for the rest of the report. */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchReportViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** A watch the test answers for: the picture and the report come when the test says. */
    private class FakeWatch : WatchReportSource {
        val screenshot = CompletableDeferred<EarlyShot>()
        val report = CompletableDeferred<File>()
        var asked: String? = null
        var unreachable: String? = null

        override suspend fun request(id: String): ReportRequest {
            unreachable?.let { error(it) }
            asked = id
            return object : ReportRequest {
                override suspend fun screenshot() = this@FakeWatch.screenshot.await()
                override suspend fun report() = this@FakeWatch.report.await()
            }
        }
    }

    private val watch = FakeWatch()
    private val store get() = WatchReportStore(files)
    private val files get() = folder.root.resolve("files").also { it.mkdirs() }

    private fun viewModel(): WatchReportViewModel {
        val context = mockk<Context>()
        every { context.filesDir } returns files
        every { context.cacheDir } returns folder.root
        val session = mockk<RoundSession>()
        every { session.state } returns MutableStateFlow(SessionState())
        val settings = mockk<AppSettingsRepository>()
        every { settings.settings } returns flowOf(AppSettings())
        return WatchReportViewModel(context, session, settings, watch)
    }

    /** The phone writes its own files on an IO thread before it finishes with a report, so wait for what the test expects. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertThat(condition()).isTrue()
    }

    /** What the watch sends: the report's folder with its meta file, as the receiver leaves it. */
    private fun arrivingReport(): File {
        val id = watch.asked!!
        store.writeMeta(ReportMeta(id = id, takenAtMs = 1L))
        return store.folder(id)
    }

    @Test
    fun theDialogOpensAtOnceWithThePictureStillOnItsWay() {
        val viewModel = viewModel()

        viewModel.onTakeScreenshot()

        val state = viewModel.uiState.value
        assertThat(state.open).isTrue()
        assertThat(state.screenshot).isInstanceOf(Loading::class.java)
        assertThat(watch.asked).isNotNull()
    }

    @Test
    fun thePictureArrivesWhileThePlayerIsTypingAndTheNoteStays() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()
        viewModel.onNoteChanged("The tee is behind me")

        val png = folder.newFile("shot.png")
        watch.screenshot.complete(EarlyShot(png, problem = null))

        val state = viewModel.uiState.value
        assertThat(state.screenshot).isInstanceOf(Success::class.java)
        assertThat(state.screenshot()!!.file).isEqualTo(png)
        assertThat(state.note).isEqualTo("The tee is behind me")
        assertThat(state.processing).isFalse()
    }

    @Test
    fun aMissingPictureSaysWhy() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()

        watch.screenshot.complete(EarlyShot(png = null, problem = "the watch screen was off"))

        assertThat(viewModel.uiState.value.screenshot()!!.problem).isEqualTo("the watch screen was off")
        assertThat(viewModel.uiState.value.open).isTrue()
    }

    @Test
    fun savingBeforeTheReportArrivesShowsProcessingThenKeepsTheNoteAndCloses() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()
        viewModel.onNoteChanged("  Wrong way  ")

        viewModel.onSave()

        assertThat(viewModel.uiState.value.processing).isTrue()
        assertThat(viewModel.uiState.value.open).isTrue()

        val report = arrivingReport()
        watch.report.complete(report)

        waitFor("the dialog to close") { !viewModel.uiState.value.open }
        assertThat(store.meta(watch.asked!!)!!.note).isEqualTo("Wrong way")
        // The phone added its side of the moment.
        assertThat(File(report, "phone-state.json").exists()).isTrue()
    }

    @Test
    fun savingAfterTheReportArrivedClosesAtOnce() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()
        viewModel.onNoteChanged("Too late")
        watch.report.complete(arrivingReport())
        waitFor("the phone's files") { File(store.folder(watch.asked!!), "phone-state.json").exists() }
        assertThat(viewModel.uiState.value.open).isTrue()

        viewModel.onSave()

        assertThat(viewModel.uiState.value.open).isFalse()
        assertThat(store.meta(watch.asked!!)!!.note).isEqualTo("Too late")
    }

    @Test
    fun discardingBeforeTheReportArrivesDeletesItWhenItDoes() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()

        viewModel.onDiscard()
        assertThat(viewModel.uiState.value.open).isFalse()

        watch.report.complete(arrivingReport())

        waitFor("the report to be deleted") { !store.folder(watch.asked!!).exists() }
    }

    @Test
    fun aReportThatDoesNotArriveShowsTheReason() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()

        watch.report.completeExceptionally(IllegalStateException("The watch didn't answer."))

        assertThat(viewModel.uiState.value.error).isEqualTo("The watch didn't answer.")
        assertThat(viewModel.uiState.value.open).isTrue()
    }

    @Test
    fun aWatchThatCantBeReachedShowsTheReasonAtOnce() {
        watch.unreachable = "No watch is connected."
        val viewModel = viewModel()

        viewModel.onTakeScreenshot()

        assertThat(viewModel.uiState.value.error).isEqualTo("No watch is connected.")
    }

    @Test
    fun aSecondTapWhileTheDialogIsUpDoesNotAskAgain() {
        val viewModel = viewModel()
        viewModel.onTakeScreenshot()
        val first = watch.asked

        viewModel.onTakeScreenshot()

        assertThat(watch.asked).isEqualTo(first)
    }
}
