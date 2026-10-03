package com.justneel.golfrangefinder.cli

import com.justneel.golfrangefinder.shared.watch.HazardMarker
import com.justneel.golfrangefinder.shared.watch.ScreenPoint
import com.justneel.golfrangefinder.shared.watch.WatchScene
import kotlin.math.max
import kotlin.math.roundToInt

/** Draws watch screens as SVG for the design mocks. All screens use a 200 x 200 round face. */
object MockSvg {
    private const val ROUGH = "#0a140c"
    private const val FAIRWAY = "#2d6a35"
    private const val FAIRWAY_EDGE = "#3d8a48"
    private const val GREEN = "#5cc468"
    private const val GREEN_EDGE = "#9be8a3"
    private const val SAND = "#e2cf94"
    private const val SAND_EDGE = "#f4e8bd"
    private const val WATER = "#2f7fd1"
    private const val WATER_EDGE = "#66aef2"
    private const val ACCENT = "#ffd54f"

    private fun n(v: Double) = "%.1f".format(v)
    private fun pts(points: List<ScreenPoint>) = points.joinToString(" ") { "${n(it.x)},${n(it.y)}" }

    private var ids = 0

    /** Wraps [body] in a round watch face. */
    private fun face(body: String): String {
        val clip = "face${ids++}"
        return """
        <svg viewBox="0 0 200 200" xmlns="http://www.w3.org/2000/svg" font-family="Roboto, 'Helvetica Neue', Arial, sans-serif">
          <defs><clipPath id="$clip"><circle cx="100" cy="100" r="97"/></clipPath></defs>
          <circle cx="100" cy="100" r="99" fill="#050505" stroke="#2b2b30" stroke-width="2"/>
          <g clip-path="url(#$clip)"><rect width="200" height="200" fill="$ROUGH"/>
          $body
          </g>
        </svg>""".trimIndent()
    }

    private fun text(x: Double, y: Double, s: String, size: Int, fill: String = "#fff", weight: Int = 400, anchor: String = "middle") =
        """<text x="${n(x)}" y="${n(y)}" fill="$fill" font-size="$size" font-weight="$weight" text-anchor="$anchor">$s</text>"""

    private fun pill(x: Double, y: Double, s: String, fill: String = "#fff", size: Int = 10): String {
        val w = max(18.0, s.length * size * 0.62 + 10)
        val h = size + 7.0
        return """<rect x="${n(x - w / 2)}" y="${n(y - h / 2)}" width="${n(w)}" height="${n(h)}" rx="${n(h / 2)}" fill="#000" fill-opacity=".72"/>""" +
            text(x, y + size * 0.36, s, size, fill, 600)
    }

    private fun header(title: String, sub: String? = null): String =
        text(100.0, 24.0, title, 11, "#cfd8cf", 600) + (sub?.let { text(100.0, 36.0, it, 9, "#8a968a") } ?: "")

    /** Where to put a hazard's label: on the side of the hazard that faces away from the line of play. */
    private fun hazardLabel(h: HazardMarker, scene: WatchScene, text: String, fill: String): String {
        val cx = h.outline.map { it.x }.average()
        val top = h.outline.minOf { it.y }
        val lineX = scene.line.map { it.x }.average()
        val right = cx >= lineX
        val maxX = h.outline.maxOf { it.x }
        val minX = h.outline.minOf { it.x }
        val x = if (right) maxX + 3 else minX - 3
        val y = top + (h.outline.maxOf { it.y } - top) / 2
        val w = max(18.0, text.length * 10 * 0.62 + 10)
        val px = if (right) x + w / 2 else x - w / 2
        return pill(px.coerceIn(w / 2 + 6, 194 - w / 2), y.coerceIn(48.0, 150.0), text, fill)
    }

    /** A hole map with distance markers, from the player's position. */
    fun holeScreen(scene: WatchScene, title: String, sub: String): String {
        val b = StringBuilder()
        b.append(header(title, sub))
        scene.fairways.forEach { b.append("""<polygon points="${pts(it)}" fill="$FAIRWAY" stroke="$FAIRWAY_EDGE" stroke-width="1.2" stroke-linejoin="round"/>""") }
        scene.water.forEach { b.append("""<polygon points="${pts(it.outline)}" fill="$WATER" stroke="$WATER_EDGE" stroke-width="1"/>""") }
        scene.green?.let {
            b.append("""<polygon points="${pts(it)}" fill="$GREEN" stroke="$GREEN_EDGE" stroke-width="1.6" stroke-linejoin="round"/>""")
        }
        scene.bunkers.forEach { b.append("""<polygon points="${pts(it.outline)}" fill="$SAND" stroke="$SAND_EDGE" stroke-width="1"/>""") }
        b.append("""<polyline points="${pts(scene.line)}" fill="none" stroke="#fff" stroke-opacity=".75" stroke-width="1.2" stroke-dasharray="3 3" stroke-linejoin="round"/>""")
        scene.pin?.let {
            b.append("""<line x1="${n(it.x)}" y1="${n(it.y)}" x2="${n(it.x)}" y2="${n(it.y - 11)}" stroke="#fff" stroke-width="1.2"/>""")
            b.append("""<polygon points="${n(it.x)},${n(it.y - 11)} ${n(it.x + 7)},${n(it.y - 8.5)} ${n(it.x)},${n(it.y - 6)}" fill="#ff5252"/>""")
            b.append("""<circle cx="${n(it.x)}" cy="${n(it.y)}" r="1.6" fill="#111"/>""")
        }
        scene.doglegs.forEach {
            b.append("""<polygon points="${n(it.point.x)},${n(it.point.y - 4.5)} ${n(it.point.x + 4.5)},${n(it.point.y)} ${n(it.point.x)},${n(it.point.y + 4.5)} ${n(it.point.x - 4.5)},${n(it.point.y)}" fill="$ACCENT" stroke="#000" stroke-width=".8"/>""")
            val right = it.point.x >= scene.player.x
            b.append(pill(it.point.x + if (right) 18 else -18, it.point.y, "${it.yardsFromPlayer}", ACCENT))
        }
        scene.bunkers.forEach { b.append(hazardLabel(it, scene, "${it.frontYards}-${it.carryYards}", SAND_EDGE)) }
        scene.water.forEach { b.append(hazardLabel(it, scene, "${it.frontYards}-${it.carryYards}", "#9ccbff")) }
        // Player: GPS accuracy halo, then the position dot.
        val p = scene.player
        b.append("""<circle cx="${n(p.x)}" cy="${n(p.y)}" r="9" fill="#4da3ff" fill-opacity=".28"/>""")
        b.append("""<circle cx="${n(p.x)}" cy="${n(p.y)}" r="4.5" fill="#fff" stroke="#2f7bd6" stroke-width="2"/>""")
        scene.greenDistances?.let { d ->
            b.append(text(100.0, 165.0, "${d.centerYards.roundToInt()}", 30, "#fff", 700))
            b.append(text(100.0, 181.0, "F ${d.frontYards.roundToInt()}  ·  B ${d.backYards.roundToInt()}", 10, "#9bd3a0", 500))
        }
        return face(b.toString())
    }

    fun clubScreen(): String = face(
        header("Hole 1 · Shot 1", "Which club?") +
            text(100.0, 70.0, "3 Wood", 13, "#6f786f") +
            """<rect x="32" y="80" width="136" height="40" rx="20" fill="#2d6a35"/>""" +
            text(100.0, 107.0, "Driver", 20, "#fff", 700) +
            text(100.0, 142.0, "5 Iron", 13, "#6f786f") +
            """<rect x="60" y="156" width="80" height="24" rx="12" fill="#26302a"/>""" +
            text(100.0, 172.0, "Not a shot", 10, "#cfd8cf", 500) +
            """<path d="M178 72 a96 96 0 0 1 0 56" fill="none" stroke="#3a443c" stroke-width="3" stroke-linecap="round"/>""" +
            """<path d="M178 82 a96 96 0 0 1 0 20" fill="none" stroke="#7bd88f" stroke-width="3" stroke-linecap="round"/>""",
    )

    private const val THUMB =
        "M-9 4 v-12 h6 l6 -11 q4 -1 4 4 l-1.5 7 h9 q4 0 3 4.5 l-2.5 11 q-1 3.5 -4.5 3.5 h-14z"

    fun ratingScreen(): String = face(
        header("Driver", "How was the hit?") +
            """<circle cx="62" cy="112" r="36" fill="#2d6a35"/>""" +
            """<g transform="translate(62 113) scale(1.35)"><path d="$THUMB" fill="#fff"/></g>""" +
            """<circle cx="138" cy="112" r="36" fill="#7a2a2a"/>""" +
            """<g transform="translate(138 111) scale(1.35) rotate(180)"><path d="$THUMB" fill="#fff"/></g>""" +
            text(100.0, 170.0, "Swipe right to undo", 9, "#6f786f"),
    )

    fun puttsScreen(strokes: Int, putts: Int, holeNumber: Int): String = face(
        header("Hole $holeNumber · On the green", "$strokes strokes so far") +
            text(100.0, 80.0, "Putts", 11, "#9bd3a0") +
            """<circle cx="48" cy="116" r="22" fill="#26302a"/>""" + text(48.0, 125.0, "−", 28, "#fff", 500) +
            text(100.0, 130.0, "$putts", 48, "#fff", 700) +
            """<circle cx="152" cy="116" r="22" fill="#26302a"/>""" + text(152.0, 125.0, "+", 28, "#fff", 500) +
            """<rect x="46" y="152" width="108" height="30" rx="15" fill="#2d6a35"/>""" +
            text(100.0, 172.0, "Save · ${strokes + putts}", 13, "#fff", 700),
    )

    /** An arrow pointing toward the next tee. [relativeBearing] is degrees clockwise from straight ahead. */
    fun nextTeeScreen(nextHole: Int, yards: Int, relativeBearing: Double): String = face(
        header("Next: Hole $nextHole", "Walk to the tee") +
            """<circle cx="100" cy="98" r="48" fill="none" stroke="#26302a" stroke-width="3"/>""" +
            """<g transform="translate(100 98) rotate(${n(relativeBearing)})"><path d="M0 -38 L17 16 L0 6 L-17 16 Z" fill="#5cc468" stroke="#9be8a3" stroke-width="1.5" stroke-linejoin="round"/></g>""" +
            text(100.0, 170.0, "$yards", 30, "#fff", 700) +
            text(100.0, 184.0, "yd to tee", 10, "#9bd3a0", 500),
    )

    /** Wraps screens in a page with captions. */
    fun page(screens: List<Triple<String, String, String>>): String {
        val cells = screens.joinToString("\n") { (title, caption, svg) ->
            """<figure><div class="watch">$svg</div><figcaption><b>$title</b>$caption</figcaption></figure>"""
        }
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Watch mocks</title>
<style>
  :root { color-scheme: light dark; --bg:#f4f5f4; --fg:#1d221e; --muted:#5d675e; }
  @media (prefers-color-scheme: dark) { :root { --bg:#121513; --fg:#e8ece8; --muted:#9aa59b; } }
  body { margin:0; padding:24px 16px 40px; background:var(--bg); color:var(--fg); font-family: system-ui, sans-serif; }
  h1 { font-size:18px; margin:0 0 4px; } p.sub { margin:0 0 20px; color:var(--muted); font-size:13px; }
  .grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(210px,1fr)); gap:24px 16px; }
  figure { margin:0; text-align:center; } .watch svg { width:100%; max-width:230px; filter:drop-shadow(0 6px 14px rgba(0,0,0,.35)); }
  figcaption { font-size:12px; color:var(--muted); margin-top:8px; line-height:1.4; } figcaption b { display:block; color:var(--fg); font-size:13px; }
</style></head><body>
<h1>Buchanan Fields on the watch</h1>
<p class="sub">Hole maps and distances are computed from OpenStreetMap data. The yardages on each map are real.</p>
<div class="grid">
$cells
</div></body></html>"""
    }
}
