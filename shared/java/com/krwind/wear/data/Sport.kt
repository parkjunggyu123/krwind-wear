package com.krwind.wear.data

import androidx.annotation.DrawableRes
import com.krwind.wear.R

/** 미니앱(water-speed)과 동일한 4개 카테고리. */
enum class SportCategory(val label: String) {
    WIND("바람·세일"),
    FOIL("포일"),
    PADDLE("패들"),
    SURF("서핑·견인")
}

/**
 * 19개 종목 — 미니앱의 종목 목록 · 실루엣 아이콘 · 추천 화면 · 한 줄 설명을 그대로 옮겼다.
 * iconRes 는 mini-apps/water-speed/assets/sport_*.png 를 res/drawable 로 복사한 것.
 */
data class Sport(
    val key: String,
    val koreanName: String,
    val category: SportCategory,
    @DrawableRes val iconRes: Int,
    val subtitle: String,
    val recommendedFace: String,
    val foilSport: Boolean
)

object Sports {
    val ALL: List<Sport> = listOf(
        Sport("Windfoil", "윈드포일", SportCategory.WIND, R.drawable.sport_windfoil, "프로 · 포일링% · 자이브", "pro", true),
        Sport("Windsurf", "윈드서핑(핀)", SportCategory.WIND, R.drawable.sport_windsurf, "초대형 · 최고/평균 속도", "bigspeed", true),
        Sport("Wingfoil", "윙포일", SportCategory.WIND, R.drawable.sport_wingfoil, "프로 · 포일링% · 점프", "pro", true),
        Sport("Kite", "카이트서핑", SportCategory.WIND, R.drawable.sport_kitesurf, "프로 · 점프 5종", "pro", true),
        Sport("Kitefoil", "카이트포일", SportCategory.WIND, R.drawable.sport_kitefoil, "프로 · 점프 · 최고 속도", "pro", true),
        Sport("Parawing", "파라윙", SportCategory.WIND, R.drawable.sport_parawing, "프로 · 점프 · 비거리", "pro", true),
        Sport("Sailing", "세일링(요트)", SportCategory.WIND, R.drawable.sport_sailing, "클래식 · 최고/평균 속도", "classic", false),
        Sport("ProneFoil", "서프 포일", SportCategory.FOIL, R.drawable.sport_surffoil, "프로 · 포일링% · 심박", "pro", true),
        Sport("SUPFoil", "SUP 포일", SportCategory.FOIL, R.drawable.sport_supfoil, "프로 · 포일링% · 심박", "pro", true),
        Sport("DownwindFoil", "다운윈드 포일", SportCategory.FOIL, R.drawable.sport_downwind, "프로 · 포일링% · 거리", "pro", true),
        Sport("PumpFoil", "펌프 포일", SportCategory.FOIL, R.drawable.sport_pumpfoil, "프로 · 포일링% · 시간", "pro", true),
        Sport("Efoil", "eFoil", SportCategory.FOIL, R.drawable.sport_efoil, "초대형 · 최고/평균 속도", "bigspeed", true),
        Sport("SUP", "SUP", SportCategory.PADDLE, R.drawable.sport_sup, "클래식 · 평균/거리", "classic", false),
        Sport("Kayak", "카약", SportCategory.PADDLE, R.drawable.sport_kayak, "클래식 · 평균/거리", "classic", false),
        Sport("Surfski", "서프스키", SportCategory.PADDLE, R.drawable.sport_surfski, "클래식 · 평균/거리", "classic", false),
        Sport("Rowing", "조정", SportCategory.PADDLE, R.drawable.sport_rowing, "클래식 · 평균/거리", "classic", false),
        Sport("Surf", "서핑", SportCategory.SURF, R.drawable.sport_surf, "초대형 · 최고/평균 속도", "bigspeed", false),
        Sport("Wakeboard", "웨이크보드", SportCategory.SURF, R.drawable.sport_wakeboard, "초대형 · 최고/평균 속도", "bigspeed", false),
        Sport("Wakesurf", "웨이크서프", SportCategory.SURF, R.drawable.sport_wakeboard, "초대형 · 최고/평균 속도", "bigspeed", false)
    )

    /** 미니앱 기본 즐겨찾기 (★ 윈드포일 · 윈드서핑(핀) · 윙포일) */
    val DEFAULT_FAVORITES: List<String> = listOf("Windfoil", "Windsurf", "Wingfoil")

    /** 패들 종목 — 스트로크(spm · 총 스트로크 · 스트로크당 거리)와 페이스(/km)를 계산 · 표시한다. */
    val PADDLE_KEYS: Set<String> = setOf("SUP", "Kayak", "Surfski", "Rowing")

    /** 서핑/파도 종목 — 파도 라이딩 구간(총 파도 수 · 가장 긴 파도 · 서핑 시간)을 자동 감지한다. */
    val SURF_WAVE_KEYS: Set<String> = setOf("Surf", "SUPFoil", "ProneFoil", "Wakesurf")

    fun isPaddle(key: String?): Boolean = key != null && key in PADDLE_KEYS

    fun isSurfWave(key: String?): Boolean = key != null && key in SURF_WAVE_KEYS

    fun byKey(key: String?): Sport = ALL.firstOrNull { it.key == key } ?: ALL[0]

    fun inCategory(category: SportCategory): List<Sport> = ALL.filter { it.category == category }
}
