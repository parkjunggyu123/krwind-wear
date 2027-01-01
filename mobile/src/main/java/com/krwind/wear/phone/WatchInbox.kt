package com.krwind.wear.phone

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Places
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.WatchLink
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 워치가 보낸 기록을 폰의 기록 목록에 넣는다 ([WatchLink] 참고) */
object WatchInbox {
    private val LOCK = Any()

    /** 폰에서 잰 기록과 번호가 겹치지 않게 앞에 붙인다 */
    private const val PRE = "w"
    private val ID = Regex("\\d{8}-\\d{6}-[A-Za-z]{1,20}")
    private val FIRST = Regex("<trkpt lat=\"([-\\d.]+)\" lon=\"([-\\d.]+)\">")

    /** 앱이 켜진 뒤로 받은 개수 — 화면이 이것을 보고 목록을 새로 그린다 */
    val count = MutableStateFlow(0)

    fun isWatch(id: String): Boolean = id.startsWith(PRE) && ID.matches(id.drop(PRE.length))

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("windlog_watch", Context.MODE_PRIVATE)

    /** 폰에서 지운 워치 기록은 다시 받지 않는다 */
    fun forget(context: Context, id: String) {
        if (isWatch(id)) prefs(context).run { edit().putStringSet("gone", getStringSet("gone", emptySet()).orEmpty() + id.drop(PRE.length)).commit() }
    }

    private fun gone(context: Context): Set<String> = prefs(context).getStringSet("gone", emptySet()).orEmpty()

    /** 기다리는 기록을 모두 받는다. 새로 넣은 개수 */
    fun collect(context: Context): Int = try {
        val items = Tasks.await(Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WatchLink.SESSION), DataClient.FILTER_PREFIX), WatchLink.WAIT_SEC, TimeUnit.SECONDS)
        try {
            take(context, items.map { it.freeze() })
        } finally {
            items.release()
        }
    } catch (e: Exception) {
        // 워치를 쓰지 않는 폰에서는 늘 여기로 온다
        Log.i("WindLog", "inbox: $e")
        0
    }

    /** 워치에 "폰에 없는 기록을 보내 줘"라고 한다. 이어져 있는 워치가 없으면 0 */
    fun ask(context: Context): Int {
        val have = SessionStorage.loadIndex(context).map { it.id }.filter { isWatch(it) }.map { it.drop(PRE.length) }
        return WatchLink.tell(context, WatchLink.WANT, JSONObject().put("have", JSONArray(have)).put("gone", JSONArray(gone(context))).toString())
    }

    fun take(context: Context, items: List<DataItem>): Int = synchronized(LOCK) {
        val client = Wearable.getDataClient(context)
        val got = ArrayList<String>()
        val added = ArrayList<String>()
        var n = 0
        for (item in items) {
            val id = WatchLink.idOf(item.uri.path) ?: continue
            try {
                val map = DataMapItem.fromDataItem(item).dataMap
                fun read(k: String): ByteArray = Tasks.await(client.getFdForAsset(map.getAsset(k)!!), 60L, TimeUnit.SECONDS).inputStream.use { it.readBytes() }
                if (id !in gone(context) && save(context, id, String(read(WatchLink.KEY_SUMMARY)), WatchLink.unzip(read(WatchLink.KEY_GPX)), map.getString(WatchLink.KEY_CLOUD))) {
                    n++
                    added.add(PRE + id)
                }
                got.add(id)
                // 저장한 뒤에만 지운다. 중간에 꺼지면 다음에 다시 받는다
                Tasks.await(client.deleteDataItems(item.uri), WatchLink.WAIT_SEC, TimeUnit.SECONDS)
            } catch (e: Exception) {
                Log.w("WindLog", "inbox: $e")
            }
        }
        if (got.isNotEmpty()) WatchLink.tell(context, WatchLink.GOT, got.joinToString("\n"))
        if (n > 0) {
            count.value += n
            Alerts.watchSaved(context, SessionStorage.loadIndex(context).filter { it.id in added })
        }
        n
    }

    /** 새로 넣었으면 true, 이미 있으면 false */
    internal fun save(context: Context, id: String, summary: String, gpx: ByteArray, cloudId: String?): Boolean {
        require(ID.matches(id)) { "bad id" }
        val s = SessionStorage.importOne(context, JSONObject(summary), gpx, PRE + id) ?: return false
        val at = FIRST.find(String(gpx, 0, minOf(gpx.size, 8192)))
        val spot = at?.let { Places.nearest(it.groupValues[1].toDouble(), it.groupValues[2].toDouble(), s.sportKey) }
        PhoneStore.put(context, s.id, "watch" to true, "spot" to spot, "cid" to cloudId)
        val prefs = AppPrefs(context)
        if (!s.trimSuggested && s.maxKts > prefs.getPb(s.sportKey)) prefs.setPb(s.sportKey, s.maxKts)
        return true
    }
}

/** 앱이 꺼져 있어도 워치 기록이 오면 시스템이 깨워 준다 */
class WatchListener : WearableListenerService() {
    override fun onCreate() {
        super.onCreate()
        PhoneStore.setup()
    }

    override fun onDataChanged(events: DataEventBuffer) {
        WatchInbox.take(this, events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() })
    }
}
