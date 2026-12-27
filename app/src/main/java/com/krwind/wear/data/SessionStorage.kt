package com.krwind.wear.data

import android.content.Context
import com.krwind.wear.gps.CleanPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.Locale

/**
 * 세션 저장소.
 *  - 각 세션: getExternalFilesDir("tracks")/<yyyyMMdd-HHmmss>-<sport>.gpx (GPX 1.1 + krw:* 확장)
 *  - 요약 인덱스: tracks/index.json (최신이 앞)
 *  - 외부 저장소 권한 불필요 (앱 전용 폴더: Android/data/com.krwind.wear/files/tracks)
 */
object SessionStorage {

    private const val INDEX_FILE = "index.json"
    private const val MAX_INDEX = 300

    fun dir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val d = File(base, "tracks")
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** GPX 파일을 쓰고 index.json 맨 앞에 요약을 추가한다. */
    fun save(context: Context, summary: SessionSummary, points: List<CleanPoint>): File {
        val d = dir(context)
        val gpx = File(d, summary.gpxFileName)
        gpx.writeText(buildGpx(summary, points), Charsets.UTF_8)

        val index = loadIndex(context).filter { it.id != summary.id }.toMutableList()
        index.add(0, summary)
        while (index.size > MAX_INDEX) index.removeAt(index.size - 1)

        val arr = JSONArray()
        for (s in index) arr.put(toJson(s))

        val tmp = File(d, "$INDEX_FILE.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        val target = File(d, INDEX_FILE)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            // rename 이 실패하면 직접 덮어쓰기
            target.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
        return gpx
    }

    fun loadIndex(context: Context): List<SessionSummary> {
        val f = File(dir(context), INDEX_FILE)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val out = ArrayList<SessionSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(fromJson(o))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ------------------------------------------------------------------ GPX 1.1

    private fun buildGpx(summary: SessionSummary, points: List<CleanPoint>): String {
        val sb = StringBuilder(points.size * 190 + 1024)
        val trackName = summary.gpxFileName.removeSuffix(".gpx")
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"WindLog Wear 1.1.1\"")
        sb.append(" xmlns=\"http://www.topografix.com/GPX/1/1\"")
        sb.append(" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"")
        sb.append(" xmlns:krw=\"https://krwind.app/gpx\"")
        sb.append(" xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd\">\n")
        sb.append("  <metadata>\n")
        sb.append("    <name>").append(escapeXml("WindLog " + summary.sportName + " " + trackName)).append("</name>\n")
        sb.append("    <time>").append(isoTime(summary.startTs)).append("</time>\n")
        val extra = StringBuilder()
        val p = summary.paddle
        if (p != null) {
            extra.append(", strokes ").append(p.strokes)
                .append(", avgSpm ").append(fmt1(p.avgSpm))
                .append(", distPerStrokeM ").append(fmt2(p.distPerStrokeM))
            p.avgPaceSecPerKm?.let { extra.append(", avgPaceSecPerKm ").append(fmt1(it)) }
            p.movingPaceSecPerKm?.let { extra.append(", movingPaceSecPerKm ").append(fmt1(it)) }
            p.bestPaceSecPerKm?.let { extra.append(", bestPaceSecPerKm ").append(fmt1(it)) }
        }
        val sf = summary.surf
        if (sf != null) {
            extra.append(", waves ").append(sf.waves)
                .append(", longestWaveM ").append(fmt2(sf.longestWaveM))
                .append(", surfSec ").append(fmt1(sf.surfSec))
                .append(", maxKmh ").append(fmt1(sf.maxKmh))
        }
        sb.append("    <desc>").append(
            escapeXml(
                "max " + fmt1(summary.maxKts) + " kts, avg " + fmt1(summary.avgKts) + " kts, dist " +
                    fmt2(summary.distNm) + " NM, foil " + summary.foilPct + "%, elapsed " + summary.elapsedSec + " s" +
                    extra.toString()
            )
        ).append("</desc>\n")
        sb.append("  </metadata>\n")
        sb.append("  <trk>\n")
        sb.append("    <name>").append(escapeXml(summary.sportName + " · " + trackName)).append("</name>\n")
        sb.append("    <type>").append(escapeXml(summary.sportKey)).append("</type>\n")
        sb.append("    <trkseg>\n")
        for (p in points) {
            sb.append("      <trkpt lat=\"").append(latLon(p.lat)).append("\" lon=\"").append(latLon(p.lon)).append("\">")
            sb.append("<time>").append(isoTime(p.tMs)).append("</time>")
            sb.append("<extensions>")
            sb.append("<krw:speedKts>").append(fmt3(p.speedKts)).append("</krw:speedKts>")
            sb.append("<krw:course>").append(fmt1(p.headingDeg)).append("</krw:course>")
            sb.append("<krw:accuracyM>").append(fmt1(p.accM)).append("</krw:accuracyM>")
            val hr = p.hrBpm
            if (hr != null && hr > 0) sb.append("<krw:hr>").append(hr).append("</krw:hr>")
            sb.append("</extensions>")
            sb.append("</trkpt>\n")
        }
        sb.append("    </trkseg>\n")
        sb.append("  </trk>\n")
        sb.append("</gpx>\n")
        return sb.toString()
    }

    private fun isoTime(ms: Long): String = try {
        Instant.ofEpochMilli(ms).toString()
    } catch (_: Exception) {
        ""
    }

    private fun latLon(v: Double): String = String.format(Locale.US, "%.7f", v)

    private fun fmt1(v: Float): String = String.format(Locale.US, "%.1f", v)

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun fmt3(v: Float): String = String.format(Locale.US, "%.3f", v)

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (ch in s) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ index.json

    private fun toJson(s: SessionSummary): JSONObject {
        val o = JSONObject()
        o.put("id", s.id)
        o.put("sportKey", s.sportKey)
        o.put("sportName", s.sportName)
        o.put("startTs", s.startTs)
        o.put("elapsedSec", s.elapsedSec)
        o.put("distM", s.distM)
        o.put("maxKts", s.maxKts.toDouble())
        o.put("avgKts", s.avgKts.toDouble())
        o.put("foilPct", s.foilPct)
        o.put("pbBroken", s.pbBroken)
        o.put("pbAtStartKts", s.pbAtStartKts.toDouble())
        o.put("trimSuggested", s.trimSuggested)
        if (s.trimNote != null) o.put("trimNote", s.trimNote)
        putOptFloat(o, "best2sKts", s.best.best2sKts)
        putOptFloat(o, "best5sKts", s.best.best5sKts)
        putOptFloat(o, "best10sKts", s.best.best10sKts)
        putOptFloat(o, "best20sKts", s.best.best20sKts)
        putOptFloat(o, "best100mKts", s.best.best100mKts)
        putOptFloat(o, "best500mKts", s.best.best500mKts)
        o.put("pointCount", s.pointCount)
        o.put("gpxFile", s.gpxFileName)

        // 패들 종목 통계 (SUP · Kayak · Surfski · Rowing)
        val p = s.paddle
        if (p != null) {
            o.put("strokes", p.strokes)
            o.put("avgSpm", p.avgSpm.toDouble())
            o.put("maxSpm", p.maxSpm.toDouble())
            o.put("distPerStrokeM", p.distPerStrokeM)
            o.put("movingSec", p.movingSec)
            o.put("movingDistM", p.movingDistM)
            putOptFloat(o, "avgPaceSecPerKm", p.avgPaceSecPerKm)
            putOptFloat(o, "movingPaceSecPerKm", p.movingPaceSecPerKm)
            putOptFloat(o, "bestPaceSecPerKm", p.bestPaceSecPerKm)
            o.put("avgKmh", p.avgKmh.toDouble())
            o.put("movingKmh", p.movingKmh.toDouble())
            o.put("maxKmh", p.maxKmh.toDouble())
        }

        // 서핑/파도 종목 통계 (Surf · SUPFoil · ProneFoil · Wakesurf)
        val sf = s.surf
        if (sf != null) {
            o.put("waves", sf.waves)
            o.put("longestWaveM", sf.longestWaveM)
            o.put("longestWaveSec", sf.longestWaveSec.toDouble())
            o.put("surfMaxKmh", sf.maxKmh.toDouble())
            o.put("surfSec", sf.surfSec.toDouble())
            o.put("sessionSec", sf.sessionSec)
        }
        return o
    }

    private fun putOptFloat(o: JSONObject, key: String, v: Float?) {
        if (v != null && !v.isNaN()) o.put(key, v.toDouble())
    }

    private fun optFloatOrNull(o: JSONObject, key: String): Float? {
        if (!o.has(key) || o.isNull(key)) return null
        val d = o.optDouble(key, Double.NaN)
        return if (d.isNaN()) null else d.toFloat()
    }

    private fun fromJson(o: JSONObject): SessionSummary {
        return SessionSummary(
            id = o.optString("id", ""),
            sportKey = o.optString("sportKey", "Windfoil"),
            sportName = o.optString("sportName", "윈드포일"),
            startTs = o.optLong("startTs", 0L),
            elapsedSec = o.optLong("elapsedSec", 0L),
            distM = o.optDouble("distM", 0.0),
            maxKts = o.optDouble("maxKts", 0.0).toFloat(),
            avgKts = o.optDouble("avgKts", 0.0).toFloat(),
            foilPct = o.optInt("foilPct", 0),
            pbBroken = o.optBoolean("pbBroken", false),
            pbAtStartKts = o.optDouble("pbAtStartKts", 0.0).toFloat(),
            trimSuggested = o.optBoolean("trimSuggested", false),
            trimNote = if (o.has("trimNote") && !o.isNull("trimNote")) o.optString("trimNote") else null,
            best = BestSpeeds(
                best2sKts = optFloatOrNull(o, "best2sKts"),
                best5sKts = optFloatOrNull(o, "best5sKts"),
                best10sKts = optFloatOrNull(o, "best10sKts"),
                best20sKts = optFloatOrNull(o, "best20sKts"),
                best100mKts = optFloatOrNull(o, "best100mKts"),
                best500mKts = optFloatOrNull(o, "best500mKts")
            ),
            pointCount = o.optInt("pointCount", 0),
            gpxFileName = o.optString("gpxFile", ""),
            paddle = if (o.has("strokes")) PaddleStats(
                strokes = o.optInt("strokes", 0),
                avgSpm = o.optDouble("avgSpm", 0.0).toFloat(),
                maxSpm = o.optDouble("maxSpm", 0.0).toFloat(),
                distPerStrokeM = o.optDouble("distPerStrokeM", 0.0),
                movingSec = o.optLong("movingSec", 0L),
                movingDistM = o.optDouble("movingDistM", 0.0),
                avgPaceSecPerKm = optFloatOrNull(o, "avgPaceSecPerKm"),
                movingPaceSecPerKm = optFloatOrNull(o, "movingPaceSecPerKm"),
                bestPaceSecPerKm = optFloatOrNull(o, "bestPaceSecPerKm"),
                avgKmh = o.optDouble("avgKmh", 0.0).toFloat(),
                movingKmh = o.optDouble("movingKmh", 0.0).toFloat(),
                maxKmh = o.optDouble("maxKmh", 0.0).toFloat()
            ) else null,
            surf = if (o.has("waves")) SurfStats(
                waves = o.optInt("waves", 0),
                longestWaveM = o.optDouble("longestWaveM", 0.0),
                longestWaveSec = o.optDouble("longestWaveSec", 0.0).toFloat(),
                maxKmh = o.optDouble("surfMaxKmh", 0.0).toFloat(),
                surfSec = o.optDouble("surfSec", 0.0).toFloat(),
                sessionSec = o.optLong("sessionSec", 0L)
            ) else null
        )
    }
}
