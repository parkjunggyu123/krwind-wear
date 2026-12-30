package com.krwind.wear.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.WatchLink
import com.krwind.wear.net.CloudPrefs
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 끝난 기록을 폰 앱으로 저절로 넘긴다 ([WatchLink] 참고). 워치의 기록은 그대로 남는다.
 * 폰 앱이 없거나 연결할 수 없으면 조용히 넘어가고, 다음에 앱을 열 때 다시 해 본다.
 */
object PhoneSync {
    private val LOCK = Any()

    /** 한 번에 올려 두는 개수. 폰이 받아 가면 다음 것을 올린다 */
    private const val BATCH = 5
    private const val KEEP = 2000

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("windlog_sync", Context.MODE_PRIVATE)
    private fun done(context: Context): Set<String> = prefs(context).getStringSet("done", emptySet()).orEmpty()
    private fun setDone(context: Context, ids: Set<String>) =
        prefs(context).edit().putStringSet("done", if (ids.size <= KEEP) ids else ids.sorted().takeLast(KEEP).toSet()).commit()

    /** 아직 폰에 없는 기록을 올린다. 오래 걸릴 수 있으니 화면 스레드에서 부르지 않는다 */
    fun run(context: Context) = synchronized(LOCK) {
        try {
            val client = Wearable.getDataClient(context)
            val items = Tasks.await(client.getDataItems(Uri.parse("wear://*" + WatchLink.SESSION), DataClient.FILTER_PREFIX), WatchLink.WAIT_SEC, TimeUnit.SECONDS)
            val waiting = try {
                items.mapNotNull { WatchLink.idOf(it.uri.path) }.toSet()
            } finally {
                items.release()
            }
            val had = done(context)
            val dir = SessionStorage.dir(context)
            val todo = SessionStorage.loadIndex(context).filter { it.id !in had && it.id !in waiting && it.id != SessionStorage.activeId && File(dir, it.gpxFileName).exists() }
                .sortedByDescending { it.startTs }.take((BATCH - waiting.size).coerceAtLeast(0))
            for (s in todo) {
                val req = PutDataMapRequest.create(WatchLink.SESSION + "/" + s.id)
                req.dataMap.putAsset(WatchLink.KEY_SUMMARY, Asset.createFromBytes(SessionStorage.toJson(s).toString().toByteArray()))
                req.dataMap.putAsset(WatchLink.KEY_GPX, Asset.createFromBytes(WatchLink.zip(File(dir, s.gpxFileName).readBytes())))
                req.dataMap.putString(WatchLink.KEY_CLOUD, CloudPrefs(context).cloudId(s.id))
                req.dataMap.putLong("at", System.currentTimeMillis())
                Tasks.await(client.putDataItem(req.asPutDataRequest().setUrgent()), 60L, TimeUnit.SECONDS)
            }
            Log.i("WindLog", "sync: put ${todo.size}, waiting ${waiting.size}")
        } catch (e: Exception) {
            Log.i("WindLog", "sync: $e")
        }
        Unit
    }

    /** 뒤에서 조용히 올린다. 서비스나 화면이 먼저 닫혀도 이어지게 따로 돈다 */
    fun later(context: Context) {
        val app = context.applicationContext
        Thread { run(app) }.start()
    }

    /** 폰이 받아 간 기록 */
    fun got(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(LOCK) { setDone(context, done(context) + ids) }
        run(context)
    }

    /** 폰이 가진 것(have)과 일부러 지운 것(gone)만 빼고 다시 올린다 */
    fun want(context: Context, json: String) {
        val o = JSONObject(json)
        val ids = listOf("have", "gone").flatMap { k -> o.optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty() }
        synchronized(LOCK) { setDone(context, ids.toSet()) }
        run(context)
    }
}

/** 폰에서 오는 신호. 앱이 꺼져 있어도 시스템이 깨워 준다 */
class PhoneListener : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        PhoneSync.got(this, events.filter { it.type == DataEvent.TYPE_DELETED }.mapNotNull { WatchLink.idOf(it.dataItem.uri.path) })
    }

    override fun onMessageReceived(e: MessageEvent) {
        try {
            when (e.path) {
                WatchLink.GOT -> PhoneSync.got(this, String(e.data).split('\n').filter { it.isNotEmpty() })
                WatchLink.WANT -> PhoneSync.want(this, String(e.data))
            }
        } catch (x: Exception) {
            Log.w("WindLog", "sync: $x")
        }
    }
}
