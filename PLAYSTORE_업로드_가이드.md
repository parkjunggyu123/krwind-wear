# 🛒 WindLog — Google Play 내부 테스트 배포 가이드 (v1.12.0 · `.aab`)

> **목표**: `Wear Installer 2` / `Bugjaeger` 무선 디버깅 없이, 구글 플레이스토어 **내부 테스트(Internal testing)** 로
> 갤럭시 워치에 WindLog 를 설치·자동 업데이트한다.
>
> **순서 요약**
> 1. (1회) 업로드 키(`upload-keystore.jks`) 만들기 → GitHub Secrets 4개 등록
> 2. GitHub 웹 UI에서 워크플로 파일 교체(GitHub App 에는 workflows 권한이 없어 코드로 못 올림)
> 3. Actions → **Build KR-WIND Wear (APK + Play AAB)** → `build-release-aab` → `krwind-wear-release-aab` 다운로드
> 4. Play Console 가입($25) → 앱 만들기 → 앱 서명 등록 → 스토어 등록정보 · 앱 콘텐츠 작성
> 5. 설정 → 고급 설정 → **형식: Wear OS** 추가 → **Wear OS 전용 트랙** 사용
> 6. 테스트 → **내부 테스트** → 새 버전 만들기 → `.aab` 업로드 → 테스터 이메일 등록 → 링크 공개
> 7. 폰(같은 구글 계정)에서 초대 링크 열기 → 테스터 참여 → 워치 Play 스토어에서 설치

---

## 0. 이번 버전(v1.12.0, versionCode 1001)에 들어간 것

- **v1.12.0**: 공개를 켠 사람만 「입수 중」·랭킹에 표시. 설정에서 별명·세일넘버·클럽, 서버 기록 지우기.
- **v1.11.0**: 내 장비를 크기(배는 폭까지)를 직접 넣어 등록하고, 기록 전에는 내 장비에서만 고름.
- **v1.10.0**: 처음 설치하면 종목·기록 화면·꼭 필요한 설정을 고르는 화면이 한 번 나옴.
- **v1.9.2**: 최고 속도·PB 알림도 속도 단위 설정(km/h)을 따름.
- **v1.9.1**: 멈췄다 출발할 때 속도가 바로 따라옴.
- **v1.9.0**: 설정 화면 정리 — 기록 화면을 그림으로 보고 고르기.
- **v1.8.0**: 워치 GPS 직접 사용, GPS 필터 강화, Wear OS 5 실행 오류 수정.
- **v1.7.1**: 잠금을 풀면 보던 기록 화면 그대로.
- **v1.7.0**: 기록 중 화면을 고른 화면과 컨트롤 두 개로 간단하게.
- **v1.6.2**: 기록 화면에서 왼쪽으로 한 번 밀면 컨트롤.
- **v1.6.1**: 기록 전 화면에도 순서 점 표시, 옆으로 밀어 넘기기.
- **v1.6.0**: 기록 화면 3종 새 디자인, 화면 수치 고르기.
- **v1.5.1**: 종목 선택에 즐겨찾기 방법 안내.
- **v1.5.0**: 기록 중 손목을 들 때만 화면 켜기, 어두운 화면(AOD) 지원.
- **v1.4.0**: 활동 기록에서 GPX 를 같은 Wi-Fi 의 폰으로 바로 보내기.
- **v1.3.1**: 위치가 튈 때 속도가 올라가던 문제 수정.
- **v1.3.0**: 화면을 꽉 채운 새 디자인, 장비 선택, 종료 길게 누르기.
- **v1.2.0**: 워치 표시 이름을 **윈드로그** 로, 아이콘을 "W 모양 이동 기록" 으로 변경. 기록 중 30초마다 임시 저장 · 꺼져도 복구, 화면 꺼짐 중 기록 유지, 정지 · 일시정지 거리 오류 수정, GPS 끊김 안내, 시계 화면 '진행 중' 표시.
- **v1.1.1**: 워치 표시 이름을 `KR-WIND` → **WindLog** 로 변경. 패키지명 `com.krwind.wear` 는 그대로라 기존 설치·저장 기록과 호환.
- 아래 표는 v1.1.0 에 추가된 기능입니다.

| 종목 | 새로 계산·표시하는 값 |
|---|---|
| **패들** `SUP` · `Kayak` · `Surfski` · `Rowing` | 총 스트로크 · 실시간/평균 스트로크 율(spm) · 스트로크당 거리(m) · 평균/이동/최고 페이스(`/km`) · 평균/이동 속도 |
| **서핑·파도** `Surf` · `SUPFoil` · `ProneFoil` · `Wakesurf` | 총 파도 수 · 가장 긴 파도(m) · 최고 속도(km/h) · 서핑 시간 · 세션 타임 |
| 나머지(윈드포일 · 윈드서핑 · 윙포일 등) | **변경 없음** (기존 로직·AMOLED 검정 3종 화면 그대로) |

- 스트로크는 워치 **가속도계 + 자이로** 피크 감지(기준 자세 편차 1.2 m/s² · 1.2 rad/s, **0.3초 미만 피크는 노이즈로 제외**, 최대 200 spm). 패들 종목일 때만 센서를 켠다(배터리).
- 파도는 GPS 속도가 **최고 속도의 42% 이상(최소 7.5 km/h)**, 하한 78% 히스테리시스, **5초 · 25m 미만 제외**.
- 기록 화면: 패들 종목은 **패들 페이지**(페이스 · spm · 평균/이동/최고 페이스 · 평균 spm · 총 스트로크 · 스트로크당 거리)가 첫 화면으로, 서핑 종목은 **서핑 페이지**가 첫 화면으로 끼워진다. 스와이프로 기존 클래식 · 초대형 · 프로 · 베스트 · 컨트롤 페이지를 그대로 쓸 수 있다.
- 종료하면 **활동 기록** 맨 위에 종료 요약 카드가 뜬다(패들/서핑 값 포함). 저장 파일 `index.json` · GPX 메타데이터에도 같은 값이 남는다.

### 폰 + 워치를 앱 1개로 올리는 규칙

| | 폰 `:mobile` | 워치 `:wear` |
|---|---|---|
| 패키지명 | `com.krwind.wear` | `com.krwind.wear` (같음) |
| 서명 키 | 같은 업로드 키 | 같은 업로드 키 |
| versionCode | **100 ~ 999** (지금 100) | **1000 ~** (지금 1001) |
| targetSdk | 36 | 35 |
| 올리는 파일 | `mobile-release.aab` | `wear-release.aab` |
| 올리는 트랙 | 일반(폰) 트랙 | Wear OS 전용 트랙 |

- 올릴 때마다 그쪽 `build.gradle.kts` 의 versionCode 만 +1. 폰과 워치는 따로 올려도 된다.
- 패키지명·서명·대역은 루트 `build.gradle.kts` 한 곳에서 정하고, 벗어나면 빌드가 멈춘다.
- 워치 versionCode 는 21 → 1000 으로 건너뛰었다. 한 번 1000 을 깔거나 올리면 더 작은 번호로는 업데이트할 수 없다.
- 폰 앱은 v0.2.0 부터 실제 화면이 있다. 실제 폰에서 확인한 뒤에 `mobile-release.aab` 를 올린다.
- 스토어에 공개하기 전에 확인: 위성사진(Esri)·지도(OpenStreetMap)·날씨(Open-Meteo)의 사용 조건. 광고나 유료 기능을 넣으면 조건이 달라진다.

---

## 1. 업로드 키(키스토어) 만들기 — **딱 한 번, 내 PC에서만**

> ⚠️ 키스토어(`upload-keystore.jks`)와 비밀번호는 **절대 GitHub 에 올리면 안 됩니다.** (`.gitignore` 에 막아 둠)
> 잃어버리면 Play Console 에서 "업로드 키 재설정"을 요청해야 하니, 만든 파일은 꼭 백업하세요(구글 드라이브 · 카카오톡 나와의 채팅 등).

### 1-1. PC 에 JDK 가 있으면 (명령 프롬프트 / PowerShell)

```powershell
keytool -genkeypair -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```

- 비밀번호 2번 입력 → 이름/조직/도시/국가(예: `Jeonggyu Park`, `WindLog`, `Suncheon`, `KR`) → `y`
- JDK 가 없다면 [Adoptium Temurin 17](https://adoptium.net/temurin/releases/?version=17) 설치 후 다시 실행(또는 Android Studio 의 내장 JDK 사용).

### 1-2. 키스토어를 base64 문자열로 복사

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("upload-keystore.jks")) | Set-Clipboard
```
(macOS/Linux: `base64 < upload-keystore.jks | pbcopy` 또는 `base64 -w0 upload-keystore.jks`)

### 1-3. GitHub Secrets 4개 등록

GitHub 저장소 → **Settings → Secrets and variables → Actions → New repository secret**

| Secret 이름 | 값 |
|---|---|
| `KEYSTORE_BASE64` | 1-2 에서 복사한 base64 문자열 전체 |
| `KEYSTORE_PASSWORD` | 키스토어 비밀번호 |
| `KEY_ALIAS` | `upload` |
| `KEY_PASSWORD` | 키 비밀번호 (보통 키스토어 비밀번호와 같게) |

---

## 2. GitHub Actions 워크플로 교체 (웹 UI에서 복사·붙여넣기)

GitHub App 권한에 `workflows` 가 없어 코드로는 `.github/workflows/*.yml` 을 못 올립니다.
GitHub 웹에서 파일을 열고 연필(Edit) 아이콘 → 아래 내용으로 **전체 교체** → Commit changes.

- 파일 경로: `.github/workflows/build-apk.yml`
- 전체 내용은 저장소의 [`docs/github-workflow-build-apk.yml`](docs/github-workflow-build-apk.yml) 을 그대로 붙여넣으면 됩니다.

바뀐 점: 기존 `build-debug-apk`(디버그 APK) 잡은 그대로 두고, **`build-release-aab`**(릴리스 AAB) 잡을 추가.

---

## 3. `.aab` 빌드 → 다운로드

1. 저장소 **Actions** 탭 → 왼쪽 **Build KR-WIND Wear (APK + Play AAB)** → **Run workflow** → 초록색 **Run workflow**.
2. `build-release-aab` 잡이 초록 체크 ✓ 가 되면 실행 항목 맨 아래 **Artifacts** → **`krwind-wear-release-aab`** 다운로드.
3. zip 을 풀면 **`wear-release.aab`** (서명된 릴리스 번들) — 이 파일이 Play Console 에 올릴 파일입니다.
   - Secrets 가 없으면 경고와 함께 **서명 없는** AAB 가 나옵니다(Play 업로드 불가, 빌드 확인용).

> 로컬 PC 빌드는 선택: 프로젝트 루트에 `keystore.properties`(예시: `keystore.properties.example`)와 `upload-keystore.jks` 를 두고
> `gradle :wear:bundleRelease` → `wear/build/outputs/bundle/release/wear-release.aab`.

---

## 4. Google Play Console — 계정 · 앱 만들기

1. https://play.google.com/console → **개발자 계정 만들기** → **$25(평생 1회)** 결제 → 신분증 · 주소 인증(영업일 기준 며칠 걸릴 수 있음).
   - ⚠️ 등록할 계정 이메일은 **인증 메일이 잘 들어오는 구글 계정**(예: `<본인 Gmail 주소>`)을 쓰세요. 용량이 꽉 찬 계정은 인증 메일이 안 올 수 있습니다.
   - 같은 계정으로 `햄찌 특공대` 등 다른 앱도 올릴 수 있습니다.
2. **앱 만들기**:
   - 앱 이름: `윈드로그`
   - 기본 언어: **한국어**
   - 앱/게임: **앱** · 무료/유료: **무료**
3. **앱 서명 등록(Play App Signing)**: 첫 AAB 업로드 때 화면이 뜨면 기본값 **Google 이 앱 서명 키 관리**로 계속하기 → 업로드 키는 1에서 만든 `upload-keystore.jks` 가정.
4. **스토어 등록정보**(테스트 공개 전에도 필요):
   - 앱 아이콘 **512×512 PNG** — `store/windlog_icon_512.png` 를 그대로 올리면 됩니다.
   - 그래픽 이미지 **1024×500 PNG**
   - Wear OS 스크린샷 **최소 1장**(정사각형, 예: 워치 화면 캡처 480×480 이상)
   - 짧은 설명(80자) / 전체 설명(4000자) — 설명에 **"Wear OS"** 문구를 꼭 넣으세요.
   - **개인정보 처리방침 URL** — 위치 권한을 쓰므로 필요. 저장소의 `docs/privacy.html` 을 GitHub Pages(설정 → Pages → main / docs)로 열어 그 주소를 넣거나, 아래 내용을 다른 곳에 올려 URL 로 넣어도 됩니다.
5. **앱 콘텐츠(정책 → 앱 콘텐츠)**:
   - 광고: **없음** · 앱 액세스: **모든 기능을 로그인 없이 사용 가능**
   - 콘텐츠 등급 설문(모두 "아니요" → 전체 이용가) · 타깃층: **18세 이상**(아동 대상 아님)
   - **데이터 보안** (v1.12.0 부터 바뀜 — 예전처럼 "수집하지 않음"으로 답하면 안 된다):
     - 데이터를 수집하나요 → **예**. 전송 중 암호화 → **예**. 삭제 요청 방법 → **예**(앱 안 「서버 기록 지우기」).
     - 수집 항목: **사용자 이름/ID**(별명·세일넘버·익명 번호), **운동 정보**(종목·거리·시간·속도), **대략적인 위치**(스팟 이름). 모두 **선택 사항**, 목적은 **앱 기능**. 정확한 위치 좌표와 심박은 보내지 않는다.
     - 공유: 공개를 켠 정보는 앱과 웹에서 누구나 볼 수 있다.
     - 계정 삭제: 익명 계정을 만들므로 삭제 방법을 묻는 칸에 개인정보 처리방침 주소를 넣는다.
   - 건강(Health) 관련 선언이 뜨면 "심박은 선택 센서, 기기 내 저장·진단 아님"으로 답변.

---

## 5. Wear OS 형식(Form factor) · 전용 트랙

1. **테스트 및 출시 → 고급 설정 → 형식(Form factors)** → `+ 형식 추가` → **Wear OS**.
   - 안내에 따라 **Wear OS 스크린샷**과 **`.aab`(테스트 트랙 업로드)** 를 넣습니다.
2. 고급 설정 → Wear OS → **관리** → **"Wear OS 전용 릴리스 트랙 사용"** 선택 → 저장.
3. **Wear OS 약관에 동의(Opt-in)** → 저장.
   - 지금은 내부 테스트용이라 공개 검토(프로덕션)까지 갈 필요는 없습니다.

---

## 6. 내부 테스트 트랙에 `.aab` 업로드

1. **테스트 및 출시 → 테스트 → 내부 테스트**.
2. 트랙 설정에서 **테스터 이메일 목록** 작성(최대 100명) — 정규 님의 **워치·폰에 로그인된 구글 계정 이메일**을 반드시 포함.
3. **새 버전 만들기 → 업로드** → 3에서 받은 `wear-release.aab` 선택 → 출시 노트(예: "SUP·서핑 지표 추가") → **다음 → 저장 → 내부 테스트 출시 시작**.
   - 형식 드롭다운이 보이면 **Wear OS** 를 고릅니다.
4. **테스터 초대 링크 복사**(`https://play.google.com/apps/testing/com.krwind.wear` 형태).

---

## 7. 워치에 설치

1. 폰(워치와 **같은 구글 계정**으로 로그인된) 브라우저에서 **초대 링크**를 엽니다 → **"테스터가 됩니다"** 수락.
2. 워치 Play 스토어(또는 폰 Play 스토어의 "워치 앱" 섹션)에서 **윈드로그** 검색 → **설치**.
   - 링크 공개 후 앱이 보이기까지 보통 **몇 분~몇 시간**(가끔 하루 가까이) 걸릴 수 있습니다. Play 스토어 캐시를 지우거나 워치를 재부팅해 보세요.
   - 폰에서 "함께 설치"가 안 뜨면: 폰 Play 스토어 → 검색 윈드로그 → 기기 선택에서 **갤럭시 워치 Ultra** 선택.
3. 이후 새 버전을 내부 테스트에 올리면 워치 Play 스토어에서 **자동 업데이트**됩니다.

---

## 8. 자주 걸리는 체크포인트

- **"targetSdk 34 는 이제 제출할 수 없습니다"** → 2026-08-31 부터 Wear OS 신규 앱도 **targetSdk 35 이상** 필수. 이 저장소는 이미 `compileSdk 35 · targetSdk 35 · AGP 8.6.1` 로 올려 두었습니다.
- **세요구/검토**: 내부 테스트 트랙은 공개 검토 전에 바로 테스트할 수 있습니다. `12명 × 14일` 조건은 **프로덕션 출시(개인 개발자 계정)** 에만 해당합니다.
- **키스토어 분실**: Play Console → 앱 서명 → 업로드 키 재설정 요청(며칠 소요). Play App Signing 덕분에 앱 서명 키는 Google 이 보관합니다.
- **AAB 용량**: 이 앱은 ~10MB 대, Play 한도(200MB)와 무관합니다. 네이티브 라이브러리가 없는 순수 Kotlin/Compose 라 16KB 페이지 크기 요구사항도 해당 없음.
- **공개 저장소 주의**: `upload-keystore.jks` · `keystore.properties` · 비밀번호를 커밋하지 마세요. (`.gitignore` 에 포함됨 · Actions 는 키를 아티팩트로 올리지 않고 빌드 후 삭제합니다)
