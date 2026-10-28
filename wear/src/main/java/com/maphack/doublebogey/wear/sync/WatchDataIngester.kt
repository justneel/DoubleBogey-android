package com.maphack.doublebogey.wear.sync

import com.maphack.doublebogey.wear.debug.DebugLog
import android.content.Context
import com.google.android.gms.wearable.DataItem
import com.maphack.doublebogey.datalayer.items
import com.maphack.doublebogey.datalayer.readAsset
import com.maphack.doublebogey.datalayer.readJson
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.model.CourseJson
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.shared.round.RoundSnapshotJson
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.shared.round.ClubDistances
import com.maphack.doublebogey.shared.sync.SyncPaths
import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.data.course.CourseRepository
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.weather.WindRepository
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.wear.round.session.RoundSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Takes what the phone puts on the Data Layer and stores it on the watch: courses, imagery, the club bag, how far each club goes, and the
 * phone's copy of the round in progress, and the phone settings the watch follows.
 */
@Singleton
class WatchDataIngester @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val clubBagRepository: ClubBagRepository,
    private val imageryRepository: ImageryRepository,
    private val roundSession: RoundSession,
    private val clubDistancesRepository: ClubDistancesRepository,
    private val settingsRepository: WatchSettingsRepository,
    private val windRepository: WindRepository,
) {
    /** Forgets the wind when the phone removes it: the setting went off, or the round ended. */
    suspend fun onDeleted(path: String) {
        if (SyncPaths.isWind(path)) windRepository.save(null)
    }

    /** Stores one item the phone sent. Errors are dropped, so one bad item doesn't stop the rest. */
    suspend fun ingest(item: DataItem) {
        val path = item.uri.path ?: return
        val result = runCatching {
            when {
                SyncPaths.isImagery(path) -> saveImagery(path, item)
                SyncPaths.isCourse(path) -> {
                    val json = readJson(context, item) ?: return
                    val course = CourseJson.decode(json)
                    courseRepository.save(course)
                    roundSession.onCourseSaved(course.osmId)
                }
                SyncPaths.isBag(path) -> {
                    val json = readJson(context, item) ?: return
                    clubBagRepository.save(Json { ignoreUnknownKeys = true }.decodeFromString(ClubBag.serializer(), json))
                }
                SyncPaths.isClubStats(path) -> {
                    val distances = ClubDistances.fromJson(readJson(context, item) ?: return) ?: return
                    clubDistancesRepository.save(distances)
                }
                SyncPaths.isWind(path) -> windRepository.save(Wind.fromJson(readJson(context, item) ?: return))
                SyncPaths.isSettings(path) -> {
                    val json = readJson(context, item) ?: return
                    WatchSettings.fromJson(json)?.let { settingsRepository.save(it) }
                }
                SyncPaths.isRoundCopy(path) && SyncPaths.roundCopyDevice(path) == Device.Phone -> {
                    val json = readJson(context, item) ?: return
                    roundSession.onPhoneCopy(RoundSnapshotJson.decode(json))
                }
            }
        }
        DebugLog.log("Watch ingest") { "$path: " + result.fold({ "taken in" }, { "failed: $it" }) }
    }

    /**
     * Stores what the phone put on the Data Layer while this app wasn't running. Courses and imagery the watch
     * already has are skipped, because they're large. Everything else is small and is taken again.
     */
    suspend fun ingestExisting() {
        DebugLog.log("Watch ingest") { "looking at what's already on the Data Layer" }
        // The bag, the club distances and the settings are single items, found by their whole path. A prefix query finds none of them,
        // so a change that arrived while the app was busy or stopped was lost for good.
        listOf(
            SyncPaths.COURSES_PREFIX to false, SyncPaths.IMAGERY_PREFIX to false, SyncPaths.BAG to true, SyncPaths.CLUB_STATS to true,
            SyncPaths.WIND to true, SyncPaths.SETTINGS to true, SyncPaths.ROUND_COPIES_PREFIX to false,
        ).forEach { (prefix, exact) ->
            val found = runCatching { items(context, prefix, exact) }
            DebugLog.log("Watch ingest") { "$prefix: " + found.fold({ "${it.size} items ${it.map { item -> item.uri.path }.take(6)}" }, { "couldn't read: $it" }) }
            found.getOrNull().orEmpty().forEach { item ->
                val path = item.uri.path ?: return@forEach
                val alreadyHere = when {
                    SyncPaths.isCourse(path) -> courseRepository.course(path.substringAfterLast('/').toLongOrNull() ?: -1L) != null
                    SyncPaths.isImagery(path) -> SyncPaths.imageryKey(path)?.let { (courseId, holeRef) -> imageryRepository.has(courseId, holeRef) } == true
                    else -> false
                }
                if (!alreadyHere) ingest(item)
            }
        }
    }

    private suspend fun saveImagery(path: String, item: DataItem) {
        val (courseId, holeRef) = SyncPaths.imageryKey(path) ?: return
        val image = readAsset(context, item, SyncPaths.IMAGE_KEY) ?: return
        val bounds = readAsset(context, item, SyncPaths.IMAGE_BOUNDS_KEY) ?: return
        imageryRepository.save(courseId, holeRef, image, bounds.decodeToString())
    }
}
