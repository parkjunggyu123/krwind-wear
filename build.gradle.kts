import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

// 윈드로그 — 폰(:mobile) + 갤럭시 워치(:wear). Play 콘솔에는 앱 1개로 올린다.
plugins {
    id("com.android.application") version "8.6.1" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}

// ---------------------------------------------------------------------------
// 폰·워치가 반드시 같아야 하는 것(패키지명·서명 키)과 versionCode 대역은 여기 한 곳에서만 정한다.
//  - 패키지명이나 서명이 다르면 Play 콘솔에서 앱 1개로 묶이지 않는다.
//  - versionCode 는 폰·워치를 통틀어 겹치면 안 되고, 올릴 때마다 커져야 한다.
// ---------------------------------------------------------------------------
val sharedApplicationId = "com.krwind.wear"
val versionCodeBands = mapOf(
    "mobile" to 100..999,
    "wear" to 1000..Int.MAX_VALUE,
)

// ---------------------------------------------------------------------------
// 릴리스 서명 (Play 스토어 업로드용 .aab) — 폰·워치가 같은 업로드 키를 쓴다
//  - keystore.properties 는 저장소에 커밋하지 않는다(.gitignore).
//  - 로컬 빌드: 프로젝트 루트에 keystore.properties + upload-keystore.jks 를 둔다.
//  - GitHub Actions: KEYSTORE_BASE64 등 Secrets 로 워크플로가 두 파일을 만든다.
//  - 둘 다 없으면 서명 없는 AAB 로 빌드된다 (빌드 검증용 · Play 업로드 불가).
// ---------------------------------------------------------------------------
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseKeystore = keystoreProps.getProperty("storeFile")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }

subprojects {
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension>("android") {
            defaultConfig.applicationId = sharedApplicationId
            if (releaseKeystore != null) {
                val release = signingConfigs.create("release") {
                    storeFile = releaseKeystore
                    storePassword = keystoreProps.getProperty("storePassword")
                    keyAlias = keystoreProps.getProperty("keyAlias")
                    keyPassword = keystoreProps.getProperty("keyPassword")
                }
                buildTypes.getByName("release").signingConfig = release
            }
        }
    }

    // 실수로 대역을 벗어나거나 패키지명을 바꾸면 빌드를 멈춘다
    afterEvaluate {
        val android = extensions.findByType(ApplicationExtension::class.java) ?: return@afterEvaluate
        val band = versionCodeBands[name] ?: error(":$name 의 versionCode 대역이 build.gradle.kts 에 없습니다.")
        val code = android.defaultConfig.versionCode
        check(code != null && code in band) {
            ":$name 의 versionCode($code)는 ${band.first}~${band.last} 안에 있어야 합니다."
        }
        check(android.defaultConfig.applicationId == sharedApplicationId) {
            ":$name 의 패키지명은 $sharedApplicationId 여야 합니다."
        }
    }
}
