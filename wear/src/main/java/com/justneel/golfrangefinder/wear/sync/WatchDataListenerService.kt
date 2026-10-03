package com.justneel.golfrangefinder.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import com.justneel.golfrangefinder.datalayer.readAsset
import com.justneel.golfrangefinder.datalayer.readJson
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import com.justneel.golfrangefinder.wear.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.wear.data.course.CourseRepository
import com.justneel.golfrangefinder.wear.data.imagery.ImageryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Receives courses and the club bag from the phone and stores them on the watch. */
@AndroidEntryPoint
class WatchDataListenerService : WearableListenerService() {
    @Inject
    lateinit var courseRepository: CourseRepository

    @Inject
    lateinit var clubBagRepository: ClubBagRepository

    @Inject
    lateinit var imageryRepository: ImageryRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        scope.launch {
            items.forEach { item ->
                val path = item.uri.path ?: return@forEach
                if (SyncPaths.isImagery(path)) {
                    saveImagery(path, item)
                    return@forEach
                }
                val json = runCatching { readJson(this@WatchDataListenerService, item) }.getOrNull() ?: return@forEach
                runCatching {
                    when {
                        SyncPaths.isCourse(path) -> courseRepository.save(CourseJson.decode(json))
                        SyncPaths.isBag(path) -> clubBagRepository.save(
                            Json { ignoreUnknownKeys = true }.decodeFromString(ClubBag.serializer(), json),
                        )
                    }
                }
            }
        }
    }

    private suspend fun saveImagery(path: String, item: com.google.android.gms.wearable.DataItem) {
        val courseId = SyncPaths.imageryCourseId(path) ?: return
        runCatching {
            val image = readAsset(this, item, SyncPaths.IMAGE_KEY) ?: return
            val bounds = readAsset(this, item, SyncPaths.IMAGE_BOUNDS_KEY) ?: return
            imageryRepository.save(courseId, image, bounds.decodeToString())
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
