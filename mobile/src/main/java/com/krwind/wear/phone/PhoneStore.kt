package com.krwind.wear.phone

import android.content.Context
import com.krwind.wear.data.PLACE_LIST_PUBLIC
import com.krwind.wear.data.Place
import com.krwind.wear.data.SessionStorage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 기록마다 딸린 것: 스팟 이름 · 그날 예보 · 자른 구간. 기록 목록(index.json)과 따로 <id>.meta.json 에 둔다.
 */
object PhoneStore {
    private val LOCK = Any()

    private fun file(context: Context, id: String) = File(SessionStorage.dir(context), "$id.meta.json")

    fun meta(context: Context, id: String): JSONObject = synchronized(LOCK) {
        try {
            JSONObject(file(context, id).readText())
        } catch (_: Exception) {
            JSONObject()
        }
    }

    /** 값이 null 이면 그 항목을 지운다 */
    fun put(context: Context, id: String, vararg kv: Pair<String, Any?>) = synchronized(LOCK) {
        val o = meta(context, id)
        for ((k, v) in kv) if (v == null) o.remove(k) else o.put(k, v)
        val f = file(context, id)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) f.writeText(o.toString())
    }

    fun records(context: Context): JSONArray {
        val out = JSONArray()
        for (s in SessionStorage.loadIndex(context)) out.put(SessionStorage.toJson(s).put("meta", meta(context, s.id)))
        return out
    }

    private val PT = Regex("<trkpt lat=\"([-\\d.]+)\" lon=\"([-\\d.]+)\"><time>([^<]+)</time><extensions><krw:speedKts>([-\\d.]+)</krw:speedKts>(.*)")
    private val HR = Regex("<krw:hr>(\\d+)</krw:hr>")

    /** 이동 경로: {t0, p:[[초, 위도, 경도, 노트, 끊김, 심박]]} */
    fun track(context: Context, id: String): JSONObject {
        val s = SessionStorage.loadIndex(context).firstOrNull { it.id == id }
        val pts = JSONArray()
        var t0 = 0L
        var gap = false
        if (s != null) {
            val f = File(SessionStorage.dir(context), s.gpxFileName)
            if (f.exists()) f.forEachLine { line ->
                if ("<trkseg>" in line) gap = pts.length() > 0
                val m = PT.find(line) ?: return@forEachLine
                val t = Instant.parse(m.groupValues[3]).toEpochMilli()
                if (t0 == 0L) t0 = t
                val p = JSONArray().put((t - t0) / 1000.0).put(m.groupValues[1].toDouble()).put(m.groupValues[2].toDouble())
                    .put(m.groupValues[4].toDouble()).put(if (gap) 1 else 0)
                HR.find(m.groupValues[5])?.let { p.put(it.groupValues[1].toInt()) }
                pts.put(p)
                gap = false
            }
        }
        return JSONObject().put("t0", t0).put("p", pts)
    }

    /** 기록 전부를 압축 파일 하나로 */
    fun backup(context: Context, out: OutputStream) {
        ZipOutputStream(out).use { z ->
            for (f in SessionStorage.dir(context).listFiles().orEmpty()) {
                if (!f.isFile || f.name.endsWith(".tmp")) continue
                z.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    private val SAFE = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,80}")

    /** 백업 파일에서 지금 없는 기록만 더한다. 더한 개수, 윈드로그 백업이 아니면 -1 */
    fun restore(context: Context, input: java.io.InputStream): Int {
        val tmp = File(context.cacheDir, "restore").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            java.util.zip.ZipInputStream(input).use { z ->
                var total = 0L
                while (true) {
                    val e = z.nextEntry ?: break
                    // 파일 이름만 쓴다 (폴더를 벗어나는 이름은 버린다)
                    if (e.isDirectory || !SAFE.matches(e.name) || !(e.name.endsWith(".gpx") || e.name.endsWith(".json"))) continue
                    File(tmp, e.name).outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = z.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > 2_000_000_000L) throw java.io.IOException("too big")
                            o.write(buf, 0, n)
                        }
                    }
                }
            }
            return SessionStorage.addFrom(context, tmp)
        } catch (_: Exception) {
            return -1
        } finally {
            tmp.deleteRecursively()
        }
    }

    // ------------------------------------------------------------------ 그날 예보

    /**
     * 그날 하루치 예보(바람 · 돌풍 · 방향 · 기온 · 바다 높이)를 받아 기록에 붙인다.
     * 스팟을 아는 곳이면 그 스팟의 자리로, 모르면 약 10km 단위로 뭉뚱그린 자리로 물어본다 (정확한 내 위치는 보내지 않는다).
     */
    fun saveForecast(context: Context, id: String, startMs: Long, spot: String?, lat: Double?, lon: Double?): Boolean {
        val place: Place? = PLACE_LIST_PUBLIC.firstOrNull { it.name == spot }
        val la = place?.seaLat ?: lat?.let { Math.round(it * 10) / 10.0 } ?: return false
        val lo = place?.seaLon ?: lon?.let { Math.round(it * 10) / 10.0 } ?: return false
        return try {
            val zone = ZoneId.systemDefault()
            val day = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate().toString()
            val q = String.format(Locale.US, "?latitude=%.4f&longitude=%.4f&timezone=%s&start_date=%s&end_date=%s", la, lo, zone.id.replace("/", "%2F"), day, day)
            val w = get("https://api.open-meteo.com/v1/forecast$q&wind_speed_unit=ms&hourly=wind_speed_10m,wind_gusts_10m,wind_direction_10m,temperature_2m").getJSONObject("hourly")
            val sea = try {
                get("https://marine-api.open-meteo.com/v1/marine$q&hourly=sea_level_height_msl").getJSONObject("hourly").optJSONArray("sea_level_height_msl")
            } catch (_: Exception) {
                null
            }
            val fc = JSONObject().put("at", System.currentTimeMillis()).put("day", day)
                .put("w", w.getJSONArray("wind_speed_10m")).put("g", w.getJSONArray("wind_gusts_10m"))
                .put("d", w.getJSONArray("wind_direction_10m")).put("t", w.getJSONArray("temperature_2m")).put("sea", sea)
            put(context, id, "fc" to fc)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = 15_000
            if (c.responseCode != 200) throw java.io.IOException("weather " + c.responseCode)
            return JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally {
            c.disconnect()
        }
    }
}
