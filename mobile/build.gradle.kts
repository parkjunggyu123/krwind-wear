plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 패키지명(com.krwind.wear)과 서명 키는 워치와 똑같아야 해서 루트 build.gradle.kts 에서 정한다.
android {
    namespace = "com.krwind.mobile"   // 코드 안에서만 쓰는 이름. Play·기기에 보이는 패키지명이 아니다
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36       // Play 2026-08-31 부터 폰 앱은 36 이상 필수 (워치는 35)
        versionCode = 100    // 폰 대역 100~999 (워치는 1000~). 올릴 때마다 +1
        versionName = "0.1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
