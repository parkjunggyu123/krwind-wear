import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---------------------------------------------------------------------------
// 릴리스 서명 (Play 스토어 업로드용 .aab)
//  - keystore.properties 는 저장소에 커밋하지 않는다(.gitignore).
//  - 로컬 빌드: 프로젝트 루트에 keystore.properties + upload-keystore.jks 를 둔다.
//  - GitHub Actions: KEYSTORE_BASE64 등 Secrets 로 워크플로가 두 파일을 만든다.
//  - 둘 다 없으면 서명 없는 AAB 로 빌드된다 (빌드 검증용 · Play 업로드 불가).
// ---------------------------------------------------------------------------
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val releaseKeystore: File? = keystoreProps.getProperty("storeFile")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }

android {
    namespace = "com.krwind.wear"
    // Google Play 2026-08-31 부터 Wear OS 신규 앱은 targetSdk 35(Android 15) 이상 필수
    compileSdk = 35

    defaultConfig {
        applicationId = "com.krwind.wear"
        minSdk = 30          // Wear OS 3.0+ (Galaxy Watch 4 / 5 / 6 / 7 / 8 / Ultra)
        targetSdk = 35
        versionCode = 21
        versionName = "1.11.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    // 시계 화면의 '진행 중' 표시 (Ongoing Activity)
    implementation("androidx.wear:wear-ongoing:1.0.0")

    // 손목을 내렸을 때의 어두운 화면 (AOD)
    implementation("androidx.wear:wear:1.3.0")

    // 기록 보내기 화면의 QR 코드
    implementation("com.google.zxing:core:3.5.3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
