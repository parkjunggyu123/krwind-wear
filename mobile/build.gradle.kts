import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 패키지명(com.krwind.wear)과 서명 키는 워치와 똑같아야 해서 루트 build.gradle.kts 에서 정한다.
// 공통 서버 주소와 공개용 키 (비밀 값이 아니다)
val server = Properties().apply { rootProject.file("server.properties").inputStream().use { load(it) } }

android {
    // 워치와 함께 쓰는 코드(shared)가 같은 이름의 R · BuildConfig 를 보도록 워치와 맞춘다
    namespace = "com.krwind.wear"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36       // Play 2026-08-31 부터 폰 앱은 36 이상 필수 (워치는 35)
        versionCode = 148    // 폰 대역 100~999 (워치는 1000~). 올릴 때마다 +1
        versionName = "0.19.1"
        buildConfigField("String", "SERVER_URL", "\"${server.getProperty("url")}\"")
        buildConfigField("String", "SERVER_KEY", "\"${server.getProperty("publishableKey")}\"")
        // 구글로 계속하기. 비어 있으면 버튼이 나오지 않는다
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${server.getProperty("googleWebClientId", "").trim()}\"")
        // 바로 오는 알림. google-services.json 이 하는 일을 여기서 한다
        for ((k, v) in mapOf("google_app_id" to "firebaseAppId", "gcm_defaultSenderId" to "firebaseSenderId", "project_id" to "firebaseProjectId", "google_api_key" to "firebaseApiKey"))
            resValue("string", k, server.getProperty(v, "").trim())
    }

    // 워치와 함께 쓰는 코드(GPS 계산 · 기록 저장 · 서버)와 종목 그림
    sourceSets["main"].java.srcDir("../shared/java")
    sourceSets["main"].res.srcDir("../shared/res")

    buildTypes {
        release { isMinifyEnabled = false }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.0")
    // 위치 라이브러리가 끌고 오는 옛 fragment 를 새것으로 (권한 창 · 파일 고르기 결과가 빠지지 않게)
    implementation("androidx.fragment:fragment:1.6.2")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // 워치 기록을 폰으로 옮기기 (워치 ↔ 폰 연결)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
    // 구글로 계속하기 (계정 고르기 창)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // 바로 오는 알림 (사용 분석 도구는 넣지 않는다)
    implementation("com.google.firebase:firebase-messaging:24.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
