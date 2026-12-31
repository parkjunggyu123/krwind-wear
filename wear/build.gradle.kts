import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 패키지명(com.krwind.wear)과 서명 키는 폰과 똑같아야 해서 루트 build.gradle.kts 에서 정한다.
// 공통 서버 주소와 공개용 키 (비밀 값이 아니다)
val server = Properties().apply { rootProject.file("server.properties").inputStream().use { load(it) } }

android {
    namespace = "com.krwind.wear"
    // Google Play 2026-08-31 부터 Wear OS 신규 앱은 targetSdk 35(Android 15) 이상 필수
    compileSdk = 35

    defaultConfig {
        minSdk = 30          // Wear OS 3.0+ (Galaxy Watch 4 / 5 / 6 / 7 / 8 / Ultra)
        targetSdk = 35
        versionCode = 1008   // 워치 대역 1000~ (폰은 100~999). 올릴 때마다 +1
        versionName = "1.16.0"
        buildConfigField("String", "SERVER_URL", "\"${server.getProperty("url")}\"")
        buildConfigField("String", "SERVER_KEY", "\"${server.getProperty("publishableKey")}\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // 폰과 함께 쓰는 코드(GPS 계산 · 기록 저장 · 서버)와 종목 그림
    sourceSets["main"].java.srcDir("../shared/java")
    sourceSets["main"].res.srcDir("../shared/res")

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        // Compose Compiler 1.5.14 <-> Kotlin 1.9.24 (official pairing)
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Compose BOM (ui/foundation/runtime 1.6.8) — matches Wear Compose 1.3.1 (built on Compose 1.6.x)
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")

    // Wear OS Compose (ScalingLazyColumn etc.)
    implementation("androidx.wear.compose:compose-material:1.4.1")
    implementation("androidx.wear.compose:compose-foundation:1.4.1")

    // Real GPS: FusedLocationProviderClient (LocationRequest.Builder, Priority)
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // 워치 기록을 폰으로 옮기기 (워치 ↔ 폰 연결)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")

    // 시계 화면의 '진행 중' 표시 (Ongoing Activity)
    implementation("androidx.wear:wear-ongoing:1.0.0")

    // 손목을 내렸을 때의 어두운 화면 (AOD)
    implementation("androidx.wear:wear:1.3.0")

    // 기록 보내기 화면의 QR 코드
    implementation("com.google.zxing:core:3.5.3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 서버로 보낼 것을 인터넷이 될 때까지 가지고 있다가 보내기
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // 별명 입력 (워치 키보드 · 음성)
    implementation("androidx.wear:wear-input:1.1.0")

    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
