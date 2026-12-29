package com.krwind.wear.data

import kotlin.math.cos
import kotlin.math.hypot

/** 클럽·스팟. (lat, lon) 은 뭍, (seaLat, seaLon) 은 앞바다 */
data class Place(
    val name: String,
    val isClub: Boolean,
    val lat: Double,
    val lon: Double,
    val seaLat: Double,
    val seaLon: Double,
    val sports: String,
    val country: String,
    val region: String
)

/**
 * 지금 어느 스팟인지 워치 안에서만 찾는다. 서버에는 찾은 이름만 보내고 좌표는 보내지 않는다.
 * 목록에 없는 바다면 null — 그때는 스팟 없이 보낸다.
 */
object Places {
    private const val NEAR_KM = 5.0

    /** 나중에 더해진 클럽·스팟 (폰이 서버에서 받아 넣는다) */
    @Volatile
    var extra: List<Place> = emptyList()

    val clubs: List<String> = PLACE_LIST.filter { it.isClub }.map { it.name }

    private fun group(sportKey: String): String = when (sportKey) {
        "SUP", "SUPFoil", "Kayak", "Surfski", "Rowing" -> "sup"
        "Surf", "ProneFoil", "Wakesurf" -> "surf"
        else -> "windsurf"
    }

    private fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double =
        hypot((aLat - bLat) * 111.32, (aLon - bLon) * 111.32 * cos(Math.toRadians(aLat)))

    fun nearest(lat: Double, lon: Double, sportKey: String): String? {
        val near = (PLACE_LIST + extra)
            .map { it to minOf(km(lat, lon, it.lat, it.lon), km(lat, lon, it.seaLat, it.seaLon)) }
            .filter { it.second <= NEAR_KM }
            .sortedBy { it.second }
        // 같은 바다에 여러 이름이 있으면 그 종목을 타는 곳을 먼저
        val g = group(sportKey)
        return (near.firstOrNull { g in it.first.sports.split(' ') } ?: near.firstOrNull())?.first?.name
    }
}

/** 화면에 보여 줄 전체 목록 */
val PLACE_LIST_PUBLIC: List<Place> get() = PLACE_LIST
