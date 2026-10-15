package com.justneel.golfrangefinder.phone.debug

import com.justneel.golfrangefinder.shared.debug.ReportMeta
import com.justneel.golfrangefinder.shared.debug.WatchReport
import java.io.File

/**
 * Debug builds only: the reports from **Screenshot the watch**, kept in `files/watch-reports/<id>/` on the phone until the computer
 * pulls them (`tools/pull_watch_reports.sh`). A folder holds what the watch sent (`report.json`, `screenshot.png`, `course.json`,
 * `debug-log.txt`, `images/`), what the phone adds (`phone-state.json`, `phone-debug-log.txt`), and `report-meta.json` with the note.
 */
class WatchReportStore(filesDir: File) {
    private val root = File(filesDir, FOLDER)

    fun folder(id: String) = File(root, id)

    fun screenshot(id: String): File? = File(folder(id), WatchReport.SCREENSHOT_FILE).takeIf { it.exists() }

    fun meta(id: String): ReportMeta? = runCatching { ReportMeta.fromJson(File(folder(id), ReportMeta.FILE).readText()) }.getOrNull()

    fun writeMeta(meta: ReportMeta) {
        val folder = folder(meta.id)
        folder.mkdirs()
        File(folder, ReportMeta.FILE).writeText(meta.toJson())
    }

    fun delete(id: String) {
        folder(id).deleteRecursively()
    }

    /** The reports on the phone that no one has dealt with yet, oldest first. */
    fun waiting(): List<ReportMeta> = root.listFiles().orEmpty()
        .mapNotNull { meta(it.name) }
        .filter { !it.handled }
        .sortedBy { it.takenAtMs }

    private companion object {
        const val FOLDER = "watch-reports"
    }
}
