package com.krwind.wear.data

import android.content.Context
import com.krwind.wear.BuildConfig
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
 *  - 기록 중 임시 저장: tracks/active-<id>/ (30초마다) → 앱이나 워치가 꺼져도 다음 실행 때 복구
 *  - 외부 저장소 권한 불필요 (앱 전용 폴더: Android/data/com.krwind.wear/files/tracks)
 */
object SessionStorage {

    private const val INDEX_FILE = "index.json"
    private const val INDEX_BACKUP = "index.bak.json"
    private const val ACTIVE_PREFIX = "active-"
    private const val APP_VERSION = BuildConfig.VERSION_NAME

    /** 목록에 남기는 기록 수. 워치는 저장 공간이 작아 300개, 폰은 앱이 켜질 때 늘린다. */
    @Volatile
    var maxIndex = 300

    /** GPX 의 creator 앞부분 (폰은 앱이 켜질 때 바꾼다) */
    @Volatile
    var creator = "WindLog Wear"

    /** 지금 기록 중인 세션 id — 복구 대상에서 뺀다. */
    @Volatile
    var activeId: String? = null

    fun dir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val d = File(base, "tracks")
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** GPX 파일을 쓰고 index.json 맨 앞에 요약을 추가한다. */
    @Synchronized
    fun save(context: Context, s0: SessionSummary, points: List<CleanPoint>): File {
        val summary = if (s0.gearLog.isEmpty()) s0 else s0.copy(gearLog = GearLog.fill(s0.gearLog, points))
        val d = dir(context)
        val gpx = File(d, summary.gpxFileName)
        gpx.writeText(buildGpx(summary, points), Charsets.UTF_8)

        val index = loadIndex(context).filter { it.id != summary.id }.toMutableList()
        index.add(0, summary)
        while (index.size > maxIndex) index.removeAt(index.size - 1)
        writeIndex(d, index)
        return gpx
    }

    /** 목록에 있는 기록 하나를 고친다 (장비 바꾸기 등). 이동 경로 파일은 건드리지 않는다. */
    @Synchronized
    fun update(context: Context, id: String, change: (SessionSummary) -> SessionSummary) {
        val index = loadIndex(context)
        if (index.any { it.id == id }) writeIndex(dir(context), index.map { if (it.id == id) change(it) else it })
    }

    /** 기록 하나와 딸린 파일을 지운다 */
    @Synchronized
    fun delete(context: Context, id: String) {
        val index = loadIndex(context)
        val s = index.firstOrNull { it.id == id } ?: return
        val d = dir(context)
        writeIndex(d, index.filter { it.id != id })
        File(d, s.gpxFileName).delete()
        File(d, "$id.meta.json").delete()
    }

    /** 다른 폴더(백업)의 기록 중 없는 것만 옮겨 온다. 옮긴 개수, 목록이 없으면 -1 */
    @Synchronized
    fun addFrom(context: Context, from: File): Int {
        val old = parseIndex(File(from, INDEX_FILE)) ?: return -1
        val name = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,80}")
        val d = dir(context)
        val now = loadIndex(context)
        val have = now.map { it.id }.toSet()
        val add = old.filter { it.id !in have && name.matches(it.id) && name.matches(it.gpxFileName) && File(from, it.gpxFileName).exists() }
        for (s in add) {
            File(from, s.gpxFileName).copyTo(File(d, s.gpxFileName), overwrite = true)
            val m = File(from, "${s.id}.meta.json")
            if (m.exists()) m.copyTo(File(d, m.name), overwrite = true)
        }
        if (add.isNotEmpty()) writeIndex(d, (now + add).sortedByDescending { it.startTs }.take(maxIndex))
        return add.size
    }

    /** 워치에서 온 기록 하나를 [id] 로 넣는다. 이미 있으면 null */
    @Synchronized
    fun importOne(context: Context, o: JSONObject, gpx: ByteArray, id: String): SessionSummary? {
        val s = fromJson(o).copy(id = id, gpxFileName = "$id.gpx")
        val index = loadIndex(context)
        if (index.any { it.id == id }) return null
        val d = dir(context)
        val tmp = File(d, "$id.gpx.tmp")
        tmp.writeBytes(gpx)
        val f = File(d, s.gpxFileName)
        if (!tmp.renameTo(f)) {
            f.writeBytes(gpx)
            tmp.delete()
        }
        writeIndex(d, (index + s).sortedByDescending { it.startTs }.take(maxIndex))
        return s
    }

    private fun writeIndex(d: File, index: List<SessionSummary>) {

        val arr = JSONArray()
        for (s in index) arr.put(toJson(s))

        val tmp = File(d, "$INDEX_FILE.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        val target = File(d, INDEX_FILE)
        // 직전 목록을 백업해 두고, 새 목록은 한 번에 바꿔치기한다 (중간에 꺼져도 목록이 사라지지 않게)
        if (target.exists() && parseIndex(target) != null) {
            try {
                target.copyTo(File(d, INDEX_BACKUP), overwrite = true)
            } catch (_: Exception) {
            }
        }
        if (!tmp.renameTo(target)) {
            // rename 이 실패하면 직접 덮어쓰기
            target.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun loadIndex(context: Context): List<SessionSummary> {
        val d = dir(context)
        val f = File(d, INDEX_FILE)
        val main = parseIndex(f)
        if (main != null) return main
        // 목록 파일이 깨졌으면 원본은 따로 남겨 두고 백업으로 되돌린다
        if (f.exists()) {
            try {
                f.renameTo(File(d, "index.broken-" + System.currentTimeMillis() + ".json"))
            } catch (_: Exception) {
            }
        }
        return parseIndex(File(d, INDEX_BACKUP)) ?: emptyList()
    }

    /** 읽을 수 없으면 null. */
    private fun parseIndex(f: File): List<SessionSummary>? {
        if (!f.exists()) return null
        return try {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val out = ArrayList<SessionSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(fromJson(o))
            }
            out
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ 기록 중 임시 저장 · 복구

    private fun activeDir(context: Context, id: String): File = File(dir(context), ACTIVE_PREFIX + id)

    /** 기록 중 30초마다 호출: 새로 확정된 점은 이어 붙이고 요약은 새로 쓴다. */
    fun checkpoint(context: Context, summary: SessionSummary, newPoints: List<CleanPoint>): Boolean = try {
        val d = activeDir(context, summary.id)
        if (!d.exists()) d.mkdirs()
        if (newPoints.isNotEmpty()) {
            val sb = StringBuilder(newPoints.size * 96)
            for (p in newPoints) sb.append(TrackCsv.encode(p)).append('\n')
            File(d, "points.csv").appendText(sb.toString(), Charsets.UTF_8)
        }
        val tmp = File(d, "summary.tmp")
        tmp.writeText(toJson(summary).toString(), Charsets.UTF_8)
        tmp.renameTo(File(d, "summary.json"))
    } catch (_: Exception) {
        false
    }

    fun clearCheckpoint(context: Context, id: String) {
        try {
            activeDir(context, id).deleteRecursively()
        } catch (_: Exception) {
        }
    }

    /** 저장되지 못하고 끊긴 기록을 찾아 정식 기록으로 되살린다. 되살린 것 중 가장 최근 것을 돌려준다. */
    @Synchronized
    fun recoverInterrupted(context: Context): SessionSummary? {
        val dirs = dir(context).listFiles { f -> f.isDirectory && f.name.startsWith(ACTIVE_PREFIX) } ?: return null
        var latest: SessionSummary? = null
        for (d in dirs) {
            if (d.name == ACTIVE_PREFIX + (activeId ?: "")) continue
            try {
                val sf = File(d, "summary.json")
                val pf = File(d, "points.csv")
                val points = if (pf.exists()) pf.readLines(Charsets.UTF_8).mapNotNull { TrackCsv.decode(it) } else emptyList()
                if (!sf.exists() || points.size < 2) {
                    d.deleteRecursively()
                    continue
                }
                val s = fromJson(JSONObject(sf.readText(Charsets.UTF_8)))
                val isNew = loadIndex(context).none { it.id == s.id }
                if (isNew) save(context, s, points)
                d.deleteRecursively()
                val cur = latest
                if (isNew && (cur == null || s.startTs > cur.startTs)) latest = s
            } catch (_: Exception) {
                // 읽지 못한 기록은 지우지 않고 남겨 둔다
            }
        }
        return latest
    }

    // ------------------------------------------------------------------ GPX 1.1

    private fun buildGpx(summary: SessionSummary, points: List<CleanPoint>): String {
        val sb = StringBuilder(points.size * 190 + 1024)
        val trackName = summary.gpxFileName.removeSuffix(".gpx")
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"$creator $APP_VERSION\"")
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
        val bt = summary.battery
        if (bt != null) {
            sb.append("    <desc>").append(escapeXml(bt.line() + " · " + bt.detail(watch = creator == "WindLog Wear"))).append("</desc>\n")
        }
        sb.append("    <type>").append(escapeXml(summary.sportKey)).append("</type>\n")
        val gear = summary.gear?.filterValues { it.isNotEmpty() }
        val changes = summary.gearLog.drop(1)
        if (!gear.isNullOrEmpty() || changes.isNotEmpty()) {
            fun items(g: Map<String, String>) {
                for ((k, v) in g) sb.append("<krw:").append(k).append(">").append(escapeXml(v)).append("</krw:").append(k).append(">")
            }
            sb.append("    <extensions><krw:gear>")
            items(gear.orEmpty())
            sb.append("</krw:gear>")
            // 타는 중에 바꾼 장비. 위의 krw:gear(처음 장비)만 읽는 앱은 그대로 읽는다
            for (x in changes) {
                sb.append("<krw:gearChange time=\"").append(isoTime(x.tMs)).append("\">")
                items(x.gear)
                sb.append("</krw:gearChange>")
            }
            sb.append("</extensions>\n")
        }
        sb.append("    <trkseg>\n")
        for ((i, p) in points.withIndex()) {
            // 신호가 끊겼거나 위치가 늦게 따라온 자리에서는 선을 끊는다 → 다른 앱이 그 사이를 엄청난 속도로 계산하지 않는다
            if (p.gap && i > 0) sb.append("    </trkseg>\n    <trkseg>\n")
            sb.append("      <trkpt lat=\"").append(latLon(p.lat)).append("\" lon=\"").append(latLon(p.lon)).append("\">")
            sb.append("<time>").append(isoTime(p.tMs)).append("</time>")
            sb.append("<extensions>")
            sb.append("<krw:speedKts>").append(fmt3(p.speedKts)).append("</krw:speedKts>")
            val chip = p.chipKts
            if (chip != null) sb.append("<krw:gpsKts>").append(fmt3(chip)).append("</krw:gpsKts>")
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

    fun toJson(s: SessionSummary): JSONObject {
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

        val g = s.gear
        if (!g.isNullOrEmpty()) {
            val go = JSONObject()
            for ((k, v) in g) if (v.isNotEmpty()) go.put(k, v)
            o.put("gear", go)
        }
        if (s.gearLog.size > 1) o.put("gearLog", GearLog.toJson(s.gearLog))
        if (s.water != null) o.put("water", s.water)

        val bt = s.battery
        if (bt != null) {
            val log = JSONArray()
            for ((sec, pct) in bt.log) log.put(JSONArray().put(sec).put(pct))
            o.put(
                "battery",
                JSONObject().put("start", bt.startPct).put("end", bt.endPct).put("sec", bt.seconds)
                    .put("charged", bt.charged).put("alwaysOn", bt.alwaysOn).put("log", log)
            )
        }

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
            ) else null,
            gear = o.optJSONObject("gear")?.let { go ->
                Gear.KEYS.filter { go.has(it) }.associateWith { go.optString(it, "") }
            },
            battery = o.optJSONObject("battery")?.let { bo ->
                val a = bo.optJSONArray("log")
                BatteryUse(
                    startPct = bo.optInt("start"),
                    endPct = bo.optInt("end"),
                    seconds = bo.optLong("sec"),
                    charged = bo.optBoolean("charged"),
                    alwaysOn = bo.optBoolean("alwaysOn"),
                    log = (0 until (a?.length() ?: 0)).mapNotNull { i -> a?.optJSONArray(i)?.let { it.optLong(0) to it.optInt(1) } }
                )
            },
            gearLog = GearLog.fromJson(o.optJSONArray("gearLog")),
            water = if (o.has("water") && !o.isNull("water")) o.optBoolean("water") else null
        )
    }
}
