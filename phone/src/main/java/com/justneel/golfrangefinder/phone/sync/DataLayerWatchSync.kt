package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.justneel.golfrangefinder.datalayer.deleteItems
import com.justneel.golfrangefinder.datalayer.sendImageryItem
import com.justneel.golfrangefinder.datalayer.sendJson
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.shared.round.Device
import com.justneel.golfrangefinder.shared.round.RoundSnapshot
import com.justneel.golfrangefinder.shared.round.RoundSnapshotJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

class DataLayerWatchSync @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchSync {
    override suspend fun sendCourse(course: Course) {
        sendJson(context, SyncPaths.course(course.osmId), CourseJson.encode(course))
    }

    override suspend fun sendImagery(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) {
        sendImageryItem(context, SyncPaths.imagery(courseId, holeRef), jpeg, boundsJson)
    }

    override suspend fun sendBag(bag: ClubBag) {
        sendJson(context, SyncPaths.BAG, Json.encodeToString(ClubBag.serializer(), bag))
    }

    override suspend fun sendSettings(settings: WatchSettings) {
        sendJson(context, SyncPaths.SETTINGS, settings.toJson())
    }

    override suspend fun sendRoundCopy(copy: RoundSnapshot) {
        sendJson(context, SyncPaths.roundCopy(copy.roundId, Device.Phone), RoundSnapshotJson.encode(copy))
    }

    override suspend fun deleteCourseData() {
        deleteItems(context, SyncPaths.COURSES_PREFIX)
        deleteItems(context, SyncPaths.IMAGERY_PREFIX)
    }

    override suspend fun deleteRoundCopies() {
        deleteItems(context, SyncPaths.ROUND_COPIES_PREFIX)
    }
}
