package com.krwind.wear.net

import android.content.Context
import android.graphics.BitmapFactory
import com.krwind.wear.BuildConfig
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.SessionSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.tan

/**
 * 물 위에서 탄 기록인지 이 기기 안에서 확인한다 (바다 · 강 · 호수).
 *  - 지나온 길에서 고르게 20곳을 골라 지도 그림(OpenStreetMap)의 그 자리가 물 색인지 본다. 60% 이상이면 물 위.
 *  - 우리 서버에는 "맞다"는 답만 보낸다. 좌표는 보내지 않는다. 지도 서버에는 화면에서 지도를 볼 때처럼 어느 그림 조각이 필요한지만 간다.
 *  - 인터넷이 없으면 답을 내지 않고(null) 다음에 다시 한다.
 */
object Water {
    const val SPOTS = 20
    private const val NEED = 0.6
    private const val ZOOM = 15
    private const val KEEP_MS = 30L * 24L * 3600L * 1000L
    private val PT = Regex("<trkpt lat=\"([-\\d.]+)\" lon=\"([-\\d.]+)\"")
    private val lock = Mutex()

    /** 목록의 기록 하나를 확인하고 답을 적어 둔다. 이미 답이 있으면 그대로, 아직 모르면 null */
    suspend fun of(context: Context, id: String, from: Int = 0, to: Int = Int.MAX_VALUE): Boolean? = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = SessionStorage.loadIndex(context).firstOrNull { it.id == id } ?: return@withLock null
            s.water?.let { return@withLock it }
            val w = check(points(File(SessionStorage.dir(context), s.gpxFileName), from, to)) { z, x, y -> tile(context, z, x, y) } ?: return@withLock null
            mark(context, s, w)
            w
        }
    }

    private fun mark(context: Context, s: SessionSummary, w: Boolean) {
        SessionStorage.update(context, s.id) { it.copy(water = w) }
        if (w) return
        // 이 기록이 세운 최고 속도였으면 물 위에서 탄 기록 가운데 최고로 되돌린다
        val prefs = AppPrefs(context)
        if (s.maxKts > 0f && s.maxKts >= prefs.getPb(s.sportKey)) prefs.setPb(
            s.sportKey, SessionStorage.loadIndex(context).filter { it.sportKey == s.sportKey && it.water != false && !it.trimSuggested }.maxOfOrNull { it.maxKts } ?: 0f
        )
    }

    /** 이동 경로 파일의 [from]..[to] 번째 자리들 */
    private fun points(gpx: File, from: Int, to: Int): List<DoubleArray> {
        val out = ArrayList<DoubleArray>()
        if (!gpx.exists()) return out
        var i = 0
        gpx.forEachLine { l ->
            PT.find(l)?.let { m -> if (i++ in from..to) out.add(doubleArrayOf(m.groupValues[1].toDouble(), m.groupValues[2].toDouble())) }
        }
        return out
    }

    /** 지나온 거리로 고르게 [n] 곳. 한자리에 오래 서 있던 점에 치우치지 않는다 */
    internal fun pick(p: List<DoubleArray>, n: Int = SPOTS): List<DoubleArray> {
        if (p.size <= 2) return p
        val d = DoubleArray(p.size)
        for (i in 1 until p.size) {
            val k = cos(p[i][0] * PI / 180)
            d[i] = d[i - 1] + kotlin.math.hypot(p[i][0] - p[i - 1][0], (p[i][1] - p[i - 1][1]) * k)
        }
        if (d.last() <= 0.0) return listOf(p[0])
        var j = 0
        return List(n) { i ->
            val want = d.last() * (i + 0.5) / n
            while (d[j] < want) j++
            p[j]
        }
    }

    /** 그림 조각 번호와 그 안의 픽셀 */
    internal fun at(lat: Double, lon: Double, z: Int = ZOOM): IntArray {
        val n = 1 shl z
        val x = (lon + 180) / 360 * n
        val y = (1 - asinh(tan(lat.coerceIn(-85.0, 85.0) * PI / 180)) / PI) / 2 * n
        return intArrayOf(x.toInt().mod(n), y.toInt().coerceIn(0, n - 1), ((x - Math.floor(x)) * 256).toInt().coerceIn(0, 255), ((y - Math.floor(y)) * 256).toInt().coerceIn(0, 255))
    }

    /** 지도에서 물(#aad3df)과 물 위에 겹쳐 그린 갯벌 색 */
    internal fun wet(c: Int): Boolean {
        val r = c shr 16 and 255
        val g = c shr 8 and 255
        val b = c and 255
        fun near(x: Int, y: Int, z: Int) = abs(r - x) <= 9 && abs(g - y) <= 9 && abs(b - z) <= 9
        return near(170, 211, 223) || near(180, 201, 202)
    }

    /** 해변 모래(#fff1ba)와 그 위의 무늬 */
    internal fun sand(c: Int): Boolean {
        val r = c shr 16 and 255
        val g = c shr 8 and 255
        val b = c and 255
        return r >= 235 && g in 218..246 && b in 165..212 && r - b >= 40
    }

    internal fun check(track: List<DoubleArray>, tile: (Int, Int, Int) -> ((Int, Int) -> Int)?): Boolean? {
        if (track.isEmpty()) return null
        val seen = HashMap<Long, (Int, Int) -> Int>()
        val spots = pick(track)
        var yes = 0
        for (p in spots) {
            val a = at(p[0], p[1])
            val t = seen.getOrPut(a[0].toLong() shl 32 or a[1].toLong()) { tile(ZOOM, a[0], a[1]) ?: return null }
            // 글자나 점선이 지나는 자리를 견디도록 둘레 7×7 픽셀의 절반을 본다
            fun count(r: Int, step: Int, hit: (Int) -> Boolean): Float {
                var n = 0
                var w = 0
                for (dx in -r..r step step) for (dy in -r..r step step) {
                    val x = a[2] + dx
                    val y = a[3] + dy
                    if (x !in 0..255 || y !in 0..255) continue
                    n++
                    if (hit(t(x, y))) w++
                }
                return if (n == 0) 0f else w / n.toFloat()
            }
            // 물가의 모래사장은 밀물 때 물이다. 서핑·SUP 는 이 위에서도 탄다 (둘레 100m 안에 물이 넉넉히 보일 때만)
            if (count(3, 1, ::wet) >= .5f || count(3, 1, ::sand) >= .3f && count(27, 3, ::wet) >= .15f) yes++
        }
        return yes >= spots.size * NEED
    }

    /** 지도 그림 한 조각. 받은 것은 한 달 동안 다시 받지 않는다 */
    private fun tile(context: Context, z: Int, x: Int, y: Int): ((Int, Int) -> Int)? {
        val dir = File(context.cacheDir, "water").apply { mkdirs() }
        val f = File(dir, "$z-$x-$y.png")
        try {
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > KEEP_MS) {
                dir.listFiles().orEmpty().filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }.forEach { it.delete() }
                val c = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 15_000
                    c.readTimeout = 15_000
                    c.setRequestProperty("User-Agent", "WindLog/${BuildConfig.VERSION_NAME} (https://github.com/parkjunggyu123/krwind-wear)")
                    if (c.responseCode != 200) return null
                    val b = c.inputStream.use { it.readBytes() }
                    val tmp = File(dir, f.name + ".tmp")
                    tmp.writeBytes(b)
                    tmp.renameTo(f)
                } finally {
                    c.disconnect()
                }
            }
            val m = BitmapFactory.decodeFile(f.path)
            if (m == null || m.width != 256 || m.height != 256) {
                f.delete()
                return null
            }
            return { px, py -> m.getPixel(px, py) }
        } catch (_: java.io.IOException) {
            return null
        }
    }

    /** 시험용: 자리 하나가 물인지 */
    suspend fun spot(context: Context, lat: Double, lon: Double): Boolean? = withContext(Dispatchers.IO) {
        check(listOf(doubleArrayOf(lat, lon))) { z, x, y -> tile(context, z, x, y) }
    }

    /** 아직 확인하지 않은 기록을 새것부터 확인한다. 답이 나온 개수 */
    suspend fun sweep(context: Context, max: Int = 30, skip: (String) -> Boolean = { false }): Int {
        var n = 0
        for (s in SessionStorage.loadIndex(context).filter { it.water == null && it.pointCount > 1 && !skip(it.id) && File(SessionStorage.dir(context), it.gpxFileName).length() > 0 }.take(max)) {
            if (of(context, s.id) == null) break
            n++
        }
        return n
    }
}
