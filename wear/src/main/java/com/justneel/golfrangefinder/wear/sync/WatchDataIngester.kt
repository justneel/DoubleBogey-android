package com.justneel.golfrangefinder.wear.sync

import com.justneel.golfrangefinder.wear.debug.DebugLog
import android.content.Context
import com.google.android.gms.wearable.DataItem
import com.justneel.golfrangefinder.datalayer.items
import com.justneel.golfrangefinder.datalayer.readAsset
import com.justneel.golfrangefinder.datalayer.readJson
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.shared.round.Device
import com.justneel.golfrangefinder.shared.round.RoundSnapshotJson
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import com.justneel.golfrangefinder.wear.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.imagery.ImageryRepository
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Takes what the phone puts on the Data Layer and stores it on the watch: courses, imagery, the club bag, and the
 * phone's copy of the round in progress, and the phone settings the watch follows.
 */
@Singleton
class WatchDataIngester @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val clubBagRepository: ClubBagRepository,
    private val imageryRepository: ImageryRepository,
    private val roundSession: RoundSession,
    private val settingsRepository: WatchSettingsRepository,
) {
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
        listOf(SyncPaths.COURSES_PREFIX, SyncPaths.IMAGERY_PREFIX, SyncPaths.BAG, SyncPaths.SETTINGS, SyncPaths.ROUND_COPIES_PREFIX).forEach { prefix ->
            val found = runCatching { items(context, prefix) }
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
