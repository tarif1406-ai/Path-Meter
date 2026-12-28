package com.tarif.pathmeter.core.export

import com.tarif.pathmeter.core.model.TripSummary
import com.tarif.pathmeter.core.tracking.TrackedPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin GPX 1.1 XML serializer.
 * Splits <trkseg> blocks cleanly wherever a pause/resume segment break occurred.
 */
object GpxExporter {

    fun buildGpx(
        trip: TripSummary,
        points: List<TrackedPoint>,
        includeAccuracyExtensions: Boolean,
    ): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder(points.size * 180 + 512)
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            """<gpx version="1.1" creator="Path Meter Android" """ +
                """xmlns="http://www.topografix.com/GPX/1/1" """ +
                """xmlns:pm="https://pathmeter.app/gpx/ext/1">""",
        )
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>${escapeXml(trip.title)}</name>")
        sb.appendLine("    <time>${isoFormat.format(Date(trip.startTimeMs))}</time>")
        sb.appendLine("  </metadata>")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>${escapeXml(trip.title)}</name>")
        sb.appendLine("    <type>${escapeXml(trip.mode.id)}</type>")

        var segOpen = false
        points.forEachIndexed { index, tracked ->
            val p = tracked.routePoint
            if (index == 0 || tracked.startsNewSegment) {
                if (segOpen) sb.appendLine("    </trkseg>")
                sb.appendLine("    <trkseg>")
                segOpen = true
            }
            val latStr = String.format(Locale.US, "%.7f", p.latitude)
            val lonStr = String.format(Locale.US, "%.7f", p.longitude)
            sb.appendLine("""      <trkpt lat="$latStr" lon="$lonStr">""")
            p.altitudeMeters?.takeIf { it.isFinite() }?.let { alt ->
                sb.appendLine("        <ele>${String.format(Locale.US, "%.2f", alt)}</ele>")
            }
            sb.appendLine("        <time>${isoFormat.format(Date(p.timestampMs))}</time>")

            val hasExt = includeAccuracyExtensions && (
                p.horizontalAccuracyMeters != null ||
                    p.speedAccuracyMs != null ||
                    p.speedMs != null
                )
            if (hasExt) {
                sb.appendLine("        <extensions>")
                p.speedMs?.takeIf { it.isFinite() }?.let { spd ->
                    sb.appendLine("          <pm:speed_ms>${String.format(Locale.US, "%.3f", spd)}</pm:speed_ms>")
                }
                p.horizontalAccuracyMeters?.takeIf { it.isFinite() }?.let { hAcc ->
                    sb.appendLine("          <pm:hacc_m>${String.format(Locale.US, "%.2f", hAcc)}</pm:hacc_m>")
                }
                p.speedAccuracyMs?.takeIf { it.isFinite() }?.let { sAcc ->
                    sb.appendLine("          <pm:sacc_ms>${String.format(Locale.US, "%.3f", sAcc)}</pm:sacc_ms>")
                }
                sb.appendLine("        </extensions>")
            }
            sb.appendLine("      </trkpt>")
        }
        if (segOpen) {
            sb.appendLine("    </trkseg>")
        }
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun suggestedFileName(trip: TripSummary): String {
        val safeTitle = trip.title
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "path_meter_trip" }
        return "$safeTitle.gpx"
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
