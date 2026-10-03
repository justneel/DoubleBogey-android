package com.justneel.golfrangefinder.cli

import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.GreenGeometry
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.CourseJson
import com.justneel.golfrangefinder.shared.osm.OsmCourseParser
import com.justneel.golfrangefinder.shared.osm.OverpassClient
import com.justneel.golfrangefinder.shared.watch.WatchLayout
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.roundToInt

private const val BUCHANAN_FIELDS_WAY_ID = 31345297L

/**
 * Course tools.
 *
 * Usage:
 *   ./gradlew :cli:run                                      summarize Buchanan Fields, fetched from Overpass
 *   ./gradlew :cli:run --args="summary 12345678"            summarize the course with this OSM way ID
 *   ./gradlew :cli:run --args="summary file.json 31345297"  summarize a saved Overpass response
 *   ./gradlew :cli:run --args="mock file.json out.html"     write the watch UI mocks (use absolute paths)
 *   ./gradlew :cli:run --args="export file.json out.json"   write the parsed course as JSON, for bundling in an app
 */
fun main(args: Array<String>) = runBlocking {
    val command = args.firstOrNull()?.takeIf { it == "summary" || it == "mock" || it == "export" }
    val rest = if (command != null) args.drop(1) else args.toList()
    val source = rest.firstOrNull()
    val course = if (source != null && source.endsWith(".json")) {
        OsmCourseParser.parse(File(source).readText(), BUCHANAN_FIELDS_WAY_ID)
    } else {
        OverpassClient().fetchCourse(source?.toLong() ?: BUCHANAN_FIELDS_WAY_ID)
    }
    if (command == "export") {
        val out = File(rest.getOrNull(1) ?: error("export needs an output path"))
        out.parentFile?.mkdirs()
        out.writeText(CourseJson.encode(course))
        println("Wrote ${out.absolutePath}")
    } else if (command == "mock") {
        val out = File(rest.getOrNull(1) ?: error("mock needs an output path"))
        out.writeText(buildMocks(course))
        println("Wrote ${out.absolutePath}")
    } else {
        printSummary(course)
    }
}

private fun printSummary(course: Course) {
    println("${course.name ?: "(unnamed)"}  (OSM way ${course.osmId}), ${course.holes.size} holes")
    println("hole  yards  bends  green  pin  fairway  bunkers  water  tee-to-green (F/C/B)")
    for (h in course.holes) {
        val d = h.green?.let { GreenGeometry.distances(h.tee, it, h.pin) }
        val tee = d?.let { "%.0f / %.0f / %.0f".format(it.frontYards, it.centerYards, it.backYards) } ?: "-"
        println(
            "%4d  %5.0f  %5d  %5s  %3s  %7d  %7d  %5d  %s".format(
                h.ref, h.lengthYards, h.doglegs().size,
                if (h.green != null) "yes" else "no",
                if (h.pin != null) "yes" else "no",
                h.fairways.size, h.bunkers.size, h.water.size, tee,
            ),
        )
    }
}

/** Builds the watch mock page from real hole data. */
private fun buildMocks(course: Course): String {
    fun hole(ref: Int) = course.holes.first { it.ref == ref }
    val screens = mutableListOf<Triple<String, String, String>>()

    val h1 = hole(1)
    screens += Triple(
        "1. Tee, hole ${h1.ref}",
        "Straight hole. Pin and green distances from the tee.",
        MockSvg.holeScreen(WatchLayout.build(h1, h1.tee), "Hole ${h1.ref}", "Shot 1 · ${h1.lengthYards.roundToInt()} yd"),
    )

    val h3 = hole(3)
    screens += Triple(
        "2. Tee, dogleg",
        "The map points at the bend. The yellow marker shows the distance to the bend.",
        MockSvg.holeScreen(WatchLayout.build(h3, h3.tee), "Hole ${h3.ref}", "Shot 1 · dogleg"),
    )

    screens += Triple("3. Confirm club", "Crown scrolls clubs. The last club is preselected.", MockSvg.clubScreen())
    screens += Triple("4. Rate the hit", "One tap. Swipe back to undo.", MockSvg.ratingScreen())

    val h4 = hole(4)
    val approach = h4.pointAlong((h4.lengthYards - 120.0) / Geo.metersToYards(1.0))
    screens += Triple(
        "5. Approach, hole ${h4.ref}",
        "Same hole 120 yd out. The sand label is front to carry.",
        MockSvg.holeScreen(WatchLayout.build(h4, approach), "Hole ${h4.ref}", "Shot 2"),
    )

    val h8 = hole(8)
    screens += Triple(
        "6. Water on the line",
        "Hole ${h8.ref} from the tee. Water labels are front to carry.",
        MockSvg.holeScreen(WatchLayout.build(h8, h8.tee), "Hole ${h8.ref}", "Shot 1 · ${h8.lengthYards.roundToInt()} yd"),
    )

    screens += Triple("7. Green", "Putt suggestion. Use + and − to adjust.", MockSvg.puttsScreen(strokes = 3, putts = 2, holeNumber = h4.ref))

    val h2 = hole(2)
    val here = h1.pin ?: h1.line.last()
    val toTee = Geo.distanceYards(here, h2.tee).roundToInt()
    val heading = Geo.bearingDegrees(h1.tee, h1.line.last())
    val relative = (Geo.bearingDegrees(here, h2.tee) - heading + 360.0) % 360.0
    screens += Triple(
        "8. Walk to next tee",
        "Real distance from the hole 1 pin to the hole 2 tee. The arrow assumes you face down hole 1.",
        MockSvg.nextTeeScreen(h2.ref, toTee, relative),
    )

    return MockSvg.page(screens)
}
