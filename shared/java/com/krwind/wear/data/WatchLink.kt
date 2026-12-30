package com.krwind.wear.data

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 워치 → 폰 기록 옮기기의 약속. 갤럭시 워치와 폰의 연결(블루투스)로만 오가고 우리 서버는 거치지 않는다.
 *
 *  1. 워치가 기록 하나를 [SESSION]/<기록 번호> 에 올려 둔다. 폰이 멀리 있으면 시스템이 가지고 있다가 다시 연결될 때 넘긴다.
 *  2. 폰이 저장하고 나서 그것을 지운다. 지워진 것이 "잘 받았다"는 뜻이고, 워치는 다시 보내지 않는다.
 *  3. 폰에서 [WANT] 를 보내면 워치가 폰에 없는 기록을 다시 올린다.
 *
 * 폰과 워치 앱의 패키지명과 서명이 같아야 서로 보인다.
 */
object WatchLink {
    const val SESSION = "/windlog/session"
    const val GOT = "/windlog/got"
    const val WANT = "/windlog/want"
    const val KEY_SUMMARY = "summary"
    const val KEY_GPX = "gpx"
    const val KEY_CLOUD = "cid"
    const val WAIT_SEC = 20L

    fun idOf(path: String?): String? = path?.takeIf { it.startsWith("$SESSION/") }?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }

    fun zip(b: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()

    /** 푼 크기가 [max] 를 넘으면 깨진 것으로 본다 */
    fun unzip(b: ByteArray, max: Int = 40_000_000): ByteArray = GZIPInputStream(ByteArrayInputStream(b)).use { i ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        while (true) {
            val n = i.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= max) { "too big" }
        }
        out.toByteArray()
    }

    /** 지금 이어져 있는 상대 기기. 없거나 쓸 수 없는 폰이면 빈 목록 */
    fun nodes(context: Context): List<Node> = try {
        Tasks.await(Wearable.getNodeClient(context).connectedNodes, WAIT_SEC, TimeUnit.SECONDS)
    } catch (e: Exception) {
        Log.i("WindLog", "link: $e")
        emptyList()
    }

    /** 상대에게 짧은 말을 보낸다. 보낸 기기 수 */
    fun tell(context: Context, path: String, text: String): Int = nodes(context).count { n ->
        try {
            Tasks.await(Wearable.getMessageClient(context).sendMessage(n.id, path, text.toByteArray()), WAIT_SEC, TimeUnit.SECONDS)
            true
        } catch (e: Exception) {
            Log.i("WindLog", "link: $e")
            false
        }
    }
}
