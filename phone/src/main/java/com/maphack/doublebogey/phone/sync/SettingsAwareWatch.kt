package com.maphack.doublebogey.phone.sync

import com.maphack.doublebogey.phone.data.flags.FlagConfigRepository
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.settings.WatchSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/*
 * When the player turns off "Use my watch" in Settings, the phone stops talking to the watch. These wrap the Data Layer
 * classes, so the round and the screens don't each have to check the setting.
 */

/** Sends to the watch only while the watch is enabled. The settings themselves always go, so the watch has them when it's enabled again. */
class SettingsAwareWatchSync @Inject constructor(
    private val delegate: DataLayerWatchSync,
    private val settings: AppSettingsRepository,
    private val flags: FlagConfigRepository,
) : WatchSync {
    private suspend fun enabled() = settings.settings.first().watchEnabled

    override suspend fun sendCourse(course: Course) { if (enabled()) delegate.sendCourse(course) }

    override suspend fun sendImagery(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) {
        if (enabled()) delegate.sendImagery(courseId, holeRef, jpeg, boundsJson)
    }

    // The bag goes at the start and the resume of every round, so the settings go with it. The watch then follows the phone's
    // Simulate location setting from the first moment of the round, not only after the player changes it.
    override suspend fun sendBag(bag: ClubBag) {
        if (!enabled()) return
        delegate.sendBag(bag)
        sendSettings(settings.settings.first().forWatch)
    }

    // The feature flag rules ride along with every send of the settings, so the watch decides its flags from the same rules and install.
    override suspend fun sendSettings(settings: WatchSettings) = delegate.sendSettings(settings.copy(flags = flags.config.first()))

    override suspend fun sendRoundCopy(copy: RoundSnapshot) { if (enabled()) delegate.sendRoundCopy(copy) }

    override suspend fun deleteCourseData() { if (enabled()) delegate.deleteCourseData() }

    override suspend fun deleteRoundCopies() { if (enabled()) delegate.deleteRoundCopies() }
}

class SettingsAwareWatchLauncher @Inject constructor(
    private val delegate: RemoteActivityWatchLauncher,
    private val settings: AppSettingsRepository,
) : WatchLauncher {
    override suspend fun openRound(roundId: String) {
        if (settings.settings.first().watchEnabled) delegate.openRound(roundId)
    }
}

class SettingsAwareWatchDebugLink @Inject constructor(
    private val delegate: DataLayerWatchDebugLink,
    private val settings: AppSettingsRepository,
) : WatchDebugLink {
    override suspend fun sendPosition(position: LatLng) {
        if (settings.settings.first().watchEnabled) delegate.sendPosition(position)
    }
}

/** Reports no watch while the watch is disabled. Screens that show the watch's state read the setting too, and hide it. */
class SettingsAwareWatchConnection @Inject constructor(
    private val delegate: DataLayerWatchConnection,
    private val settings: AppSettingsRepository,
) : WatchConnection {
    @kotlinx.coroutines.ExperimentalCoroutinesApi
    override fun connected(): Flow<Boolean> =
        settings.settings.flatMapLatest { if (it.watchEnabled) delegate.connected() else flowOf(false) }
}
