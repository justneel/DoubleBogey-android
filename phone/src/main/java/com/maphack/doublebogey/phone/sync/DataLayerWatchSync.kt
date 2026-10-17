package com.maphack.doublebogey.phone.sync

import android.content.Context
import com.maphack.doublebogey.datalayer.deleteItems
import com.maphack.doublebogey.datalayer.sendImageryItem
import com.maphack.doublebogey.datalayer.sendJson
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.CourseJson
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.shared.round.RoundSnapshot
import com.maphack.doublebogey.shared.round.RoundSnapshotJson
import com.maphack.doublebogey.shared.sync.SyncPaths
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
