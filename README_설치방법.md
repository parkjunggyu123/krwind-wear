# ⌚ 윈드로그(WindLog) — 갤럭시 워치(Wear OS) 앱 설치 방법

> **진짜 Wear OS 앱 프로젝트입니다.** Kotlin + Jetpack Compose(Wear) + 실제 GPS(FusedLocationProviderClient)로 만든
> **WindLog** 워치 앱이며, GitHub에 올리면 **GitHub Actions가 자동으로 `app-debug.apk`를 만들어 줍니다.**
> PC에 Android Studio를 설치할 필요가 **전혀 없습니다.**
>
> **v1.6.2 (versionCode 13)** — 기록 중 처음 화면에서 **왼쪽으로 한 번 밀면 바로 컨트롤**, 오른쪽으로 밀면 나머지 기록 화면.
>
> **v1.6.1 (versionCode 12)** — 기록 전에도 화면 아래 점으로 몇 번째 화면인지 표시. 종목 선택 · 활동 기록 · 설정을 옆으로 밀어 넘김.
>
> **v1.6.0 (versionCode 11)** — 기록 화면 3종을 미니앱과 같은 디자인으로 바꾸고, 자리마다 보여 줄 수치를 **설정**에서 고를 수 있음.
>
> **v1.5.1 (versionCode 10)** — 종목 선택의 ★ 즐겨찾기 바로 밑에 추가·빼는 방법을 표시.
>
> **v1.5.0 (versionCode 9)** — 기록마다 **배터리 사용량**(시작 → 끝, 시간당 %)을 남김. 기록 중 화면을 **손목 들 때만** 켜고 내리면 어두운 화면(AOD)으로 전환. 설정에서 "항상 밝게"로 바꿀 수 있음.
>
> **v1.4.0** — **폰으로 보내기**: 활동 기록에서 기록을 누르고 "폰으로 보내기" → 워치의 QR 을 폰 카메라로 비추면 GPX 를 바로 받음 (같은 Wi-Fi 필요, PC · ADB 불필요).
>
> **v1.3.2** — GPS 신호가 30초 넘게 끊겨도 그동안 움직인 직선 거리는 더함.
>
> **v1.3.1** — 걸을 때 위치가 튀면 속도가 혼자 올라가던 문제 수정(칩이 직접 잰 속도를 기준으로 하고 실제 움직인 거리로 확인), 설정에 "내 최고 지우기".
>
> **v1.3.0** — 모든 화면을 둥근 화면 끝까지 채우고 글자·그림을 크게, 종목 선택 다음에 **장비 선택**(윈드로그 미니앱과 같은 항목), GO 를 누르면 자동 화면 잠금(꾹 눌러 풀기), 종료는 1초 누르기, GPS 를 찾는 동안 속도는 `--`.
>
> **v1.2.0** — 기록 보호(30초마다 임시 저장 · 꺼져도 복구), 화면이 꺼져도 끊기지 않는 기록, 정지 중 거리 늘어남 · 일시정지 거리 · GPS 끊김 표시 수정, 시계 화면 '진행 중' 표시.
>
> **v1.1.1** — 앱 표시 이름을 **WindLog** 로 변경 (패키지명 `com.krwind.wear` 유지). v1.1.0 의 SUP·패들 스트로크/페이스 · 서핑 파도 지표와 Play 스토어 업로드용 `.aab` 빌드 포함.
> 플레이스토어 **내부 테스트**로 워치에 설치하는 방법은 **[`PLAYSTORE_업로드_가이드.md`](PLAYSTORE_업로드_가이드.md)** 를 보세요.

---

## 한눈에 보기 — 딱 3단계

| 단계 | 하는 일 | 걸리는 시간 |
|---|---|---|
| **1단계** | 이 폴더를 GitHub 저장소에 업로드 | 3분 |
| **2단계** | GitHub Actions가 APK 자동 빌드 → `krwind-wear-debug-apk` 다운로드 | 3~6분 |
| **3단계** | 폰의 **Wear Installer 2** 앱으로 워치에 APK 설치 | 5분 |

### 준비물
- 갤럭시 워치 (워치4 / 5 / 6 / 7 / 8 / 울트라 — **Wear OS 3.0 이상이면 모두 가능**)
- 갤럭시 폰 (Play 스토어 사용)
- GitHub 계정 (무료)
- 워치와 폰이 **같은 Wi-Fi 공유기**에 연결되어 있을 것

---

## 1단계 — GitHub에 프로젝트 올리기

1. `krwind-wear-os-project.zip` 압축을 풉니다. 폴더 안에 `settings.gradle.kts`, `app`, `.github` 등이 보입니다.
2. [github.com](https://github.com) 로그인 → 오른쪽 위 **`+` → New repository**.
3. 저장소 이름 `krwind-wear` 입력 → Public / Private 아무거나 선택 → **Create repository**.
4. 새 저장소 화면의 **"uploading an existing file"** 링크를 클릭합니다.
5. 압축을 푼 폴더 **안의 내용물 전체**를 브라우저 업로드 화면에 끌어다 놓습니다.
   - ⚠️ **zip 파일 자체를 올리면 안 됩니다.** 압축을 푼 내용물을 올리세요.
   - ⚠️ **`.github` 폴더가 반드시 포함되어야 합니다.** (점으로 시작하는 폴더는 숨김 폴더라 일부 환경에서 빠질 수 있으니, 업로드 목록에 `.github/workflows/build-apk.yml`이 보이는지 꼭 확인하세요. 빠졌다면 `Add file → Create new file`로 파일 이름에 `.github/workflows/build-apk.yml`을 입력해 같은 내용을 붙여넣어도 됩니다.)
   - 파일이 많아 한 번에 안 올라가면 두세 번 나눠 올려도 됩니다.
6. 아래로 스크롤 → **Commit changes**.

> 💡 GitHub 웹 업로드가 불편하면 **GitHub Desktop** 앱으로 폴더째 커밋·푸시해도 똑같이 동작합니다.

---

## 2단계 — GitHub Actions로 APK 받기

1. 저장소 위쪽 **Actions** 탭 클릭.
2. 왼쪽 목록에서 **"Build KR-WIND Wear (APK + Play AAB)"** 클릭 → 오른쪽 **"Run workflow"** 드롭다운 → 초록색 **Run workflow** 버튼.
   - (1단계에서 커밋하자마자 자동으로 한 번 실행되기도 합니다. 그 실행이 초록 체크면 바로 다음으로!)
3. 실행 목록에서 맨 위 항목이 **초록 체크 ✓**가 될 때까지 기다립니다 (3~6분, 첫 빌드는 Gradle·라이브러리 다운로드로 조금 더 걸릴 수 있음).
4. 실행 항목을 클릭 → 페이지 맨 아래 **Artifacts** → **`krwind-wear-debug-apk`** 클릭해 내려받습니다.
5. 받은 zip을 풀면 **`app-debug.apk`** 가 나옵니다. 이 파일을 폰으로 옮깁니다.
   - 카카오톡 **나와의 채팅**으로 보내기, 구글 드라이브, USB 케이블 등 아무 방법이나 좋습니다.

### 빌드가 빨간색 ✗ 로 실패하면
- 실행을 클릭 → **build-debug-apk** 잡 → 빨간 단계의 로그를 펼쳐 마지막 오류를 확인합니다.
- 대부분은 첫 실행 때 네트워크 다운로드가 잠깐 끊긴 것입니다. 오른쪽 위 **Re-run jobs → Re-run all jobs** 한 번이면 해결됩니다.
- `.github/workflows/build-apk.yml`이 저장소에 없으면 Actions 목록이 비어 있습니다. 1단계 5번을 다시 확인하세요.

---

## 3단계 — 워치에 설치 (Wear Installer 2)

> 워치는 스토어에서 직접 APK를 설치할 수 없어서, **폰에서 무선 디버깅으로 APK를 밀어 넣는** 방식입니다.
> PC 없이 폰만으로 하는 표준 방법이 **Wear Installer 2** 입니다.

### 3-1. 워치에서 개발자 옵션 · 무선 디버깅 켜기
1. 워치 **설정 → 워치 정보 → 소프트웨어 정보 → 빌드번호**를 **7번 연속 톡톡** → "개발자 모드가 켜졌습니다".
2. 워치 **설정 → 개발자 옵션** → **ADB 디버깅 ON**, **무선 디버깅 ON**.
   - 워치 **Wi-Fi가 켜져 있고 폰과 같은 공유기**에 연결되어 있어야 합니다 (LTE만 켜져 있으면 안 됩니다).
3. 워치 **개발자 옵션 → 무선 디버깅** 항목을 톡 누르면 창이 뜹니다.
   - **IP 주소 및 포트** (예: `192.168.0.25:5555`) → 적어 둡니다.
   - **페어링 코드로 기기 페어링**을 톡 누르면 **6자리 코드**와 **IP:포트**가 나옵니다 → 적어 둡니다 (화면이 꺼지면 코드가 바뀌니, 설치 직전에 다시 열어 확인).

### 3-2. 폰에서 Wear Installer 2로 설치
1. 폰 **Play 스토어**에서 **Wear Installer 2** 설치 (개발자 도구, 무료).
2. 앱 실행 → **"Confirm with Android"** 토글 **ON** → **"Download APK to phone"** 선택 → **Next**.
3. **IP 주소 및 포트** 칸에 워치 화면의 `IP:포트` 입력 → **Next**.
4. 워치 이름이 뜨면 확인 후 **Install APK** → 파일 선택에서 **`app-debug.apk`** 선택.
5. 워치에 뜨는 **페어링 코드 요청** 창에 6자리 코드 입력 → 설치 시작 (10~30초).
6. 처음 한 번 워치에 **"USB 디버깅 허용?"** 팝업이 뜨면 **항상 허용 체크 → 허용**.
7. 워치에서 **앱 목록(홈 화면에서 위로 스와이프)** → **윈드로그** 아이콘(바다색 바탕에 흰 W와 빨간 점)이 보이면 성공!

> ⚠️ 무선 디버깅은 워치가 재부팅되거나 Wi-Fi가 바뀌면 꺼집니다. 앱을 다시 설치할 때만 3-1을 다시 켜면 됩니다.
>
> 💡 **PC(adb) 대안**: 워치에서 무선 디버깅을 켠 뒤 PC에서
> `adb pair <IP:포트> <6자리코드>` → `adb connect <IP:포트>` → `adb install -r app-debug.apk`
> 로도 같은 파일을 설치할 수 있습니다.

---

## 앱 사용법

1. **첫 실행** → 팝업에서 **위치 권한 허용** (안 뜨면 워치 설정 → 앱 → 권한 → 윈드로그 → 위치 "허용").
2. **종목 선택 화면**
   - 19개 종목(윈드포일 · 윈드서핑(핀) · 윙포일 · 카이트서핑 · 카이트포일 · 파라윙 · 세일링(요트) · 서프 포일 · SUP 포일 · 다운윈드 포일 · 펌프 포일 · eFoil · SUP · 카약 · 서프스키 · 조정 · 서핑 · 웨이크보드 · 웨이크서프)이 미니앱과 같은 아이콘으로 나옵니다.
   - **짧게 터치** = 종목 선택 / **길게 누르기** = ★ 즐겨찾기 고정·해제 (즐겨찾기는 맨 위에 고정, 설정에 저장).
   - 맨 위 **기록**(활동 기록)·**설정** 칩.
3. **GPS 준비 화면** — 실시간 정확도(±m)가 표시되고 "GPS 준비 완료 ✓"가 되면 **GO**.
4. **기록 화면** — 좌우로 스와이프해 5개 페이지를 봅니다.
   - **클래식**: 시각 · 큰 속도 · 수치 4개(기본: 경과 시간 · 최고 · 평균/심박 · 거리)
   - **초대형 스피드**: 검정 바탕 + 속도 링 + 초대형 숫자 + 수치 2개
   - **프로 데이터**: 속도 + 2×2 타일(수치 4개) + 심박 · 방향
   - **베스트**: 롤링 베스트 2초 · 5초 · 10초 · 20초 · 100m · 500m
   - **컨트롤 (2×2)**: **종료**(3초 안에 한 번 더 터치해야 종료) · **일시정지/재개** · **화면 잠금**(물방울 터치 잠금, 길게 눌러 해제) · **뒤로**(기록은 계속됨)
   - 속도 숫자는 Windguru km/h 색상(0–30 초록 · 30–40 노랑/주황 · 40–48 빨강 · 48+ 보라)으로 바뀝니다.
   - 8.0 kts 이상이면 **"포일링 중 ✈"**, 새 최고/PB를 세우면 **진동 + 상단 배지**.
   - 화면이 꺼지거나 잠겨도 **Foreground Service**(상태 알림)가 GPS를 계속 기록합니다. 알림을 누르면 기록 화면으로 돌아옵니다.
5. **종료**하면 GPX 파일과 요약이 저장되고 **활동 기록** 화면으로 이동합니다.
   - 행을 터치하면 상세(포일링%, 포인트 수, 롤링 베스트, 트림 메모, GPX 파일명)가 펼쳐집니다.

### 기록 파일 위치
```
Android/data/com.krwind.wear/files/tracks/
  ├─ 20261225-141530-Windfoil.gpx   ← GPX 1.1 (속도 · 방위 · 정확도 · 심박 확장 포함)
  ├─ index.json                      ← 세션 요약 목록 (최신순)
  ├─ index.bak.json                  ← 직전 목록 백업 (목록이 깨지면 자동 복원)
  └─ active-<세션>/                  ← 기록 중 임시 저장(30초마다). 정상 저장되면 자동 삭제, 끊기면 다음 실행 때 복구
```
> 폰의 파일 앱에서 `Android/data`는 안드로이드 정책상 접근이 제한될 수 있습니다. 가장 쉬운 방법은 활동 기록의 **"폰으로 보내기"** 이고, PC에서 `adb pull`로 꺼낼 수도 있습니다. (다른 앱으로 공유하는 기능은 다음 버전에서 추가할 수 있습니다.)

### 설정 화면 (항목을 터치해 순환 · 즉시 저장)
| 항목 | 값 | 기본값 |
|---|---|---|
| 화면 스타일 | 클래식 / 초대형 스피드 / 프로 데이터 | 클래식 |
| 속도 단위 | km/h ↔ kts (km ↔ NM) | km/h |
| 심박 센서 | 켜짐 / 꺼짐 (OFF 시 배터리 약 25~30% 절약) | **꺼짐** |
| 진동 알림 | 켜짐 / 꺼짐 | 켜짐 |
| 진동 세기 | 약 60 · 중 120 · 강 180 · 최대 255 (진폭 1..255) | 강 180 |
| 진동 길이 | 200 ~ 1000 ms (100ms 단위) | 500 ms |
| 진동 횟수 | 1 ~ 3회 (회 사이 0.12초) | 2회 |
| 진동 최소 속도 | 5 / 8 / 10 / 12 / 15 kts | 10 kts |
| 진동 테스트 | 지금 설정으로 진동 울려보기 | — |
| 자동 트림 메모 | 켜짐 / 꺼짐 | 켜짐 |

---

## 앱 안에서 실제로 계산되는 것

### GPS 5단계 안티 스파이크 필터 (`GpsFilter.kt`)
| 단계 | 규칙 | 기본값 |
|---|---|---|
| L1 정확도 게이트 | accuracy > 15m 포인트 폐기 | 15 m |
| L2 위치 튐 | 칩 속도로 갈 수 없는 거리를 건너뛰면 최대 3번 폐기, 계속 그 자리면 튄 거리는 빼고 다시 시작 | 3회 |
| L3 속도 확인 | 칩 속도(Doppler)가 기준. 최근 6초 동안 실제 움직인 거리와 맞지 않게 크면 움직인 거리로 구한 속도 사용 | 1.4배 + 3kts |
| L4 이동평균 평활 | EMA(가중치 0.4)로 속도 흔들림 제거 | 0.4 |

| 정지 판정 | Doppler ≤ 0.8kts 이고 멈춘 자리 근처(12m 또는 정확도의 2.5배)면 거리를 더하지 않음 | 0.8 kts |

- 일시정지하면 구간을 끊어 쉬는 동안 움직인 거리는 더하지 않습니다.
- 쓸 만한 GPS 가 8초 넘게 안 들어오면 속도를 0 으로 바꾸고 "GPS 찾는 중…"을 띄웁니다.

### 실시간 지표
- 현재 속도(kts/km/h) · 세션 최고 · 종목별 PB(저장됨) · 평균 · 거리(NM/km) · 경과(일시정지 제외) · 방위(°) · **포일링%**(≥ 8.0 kts인 시간 비율) · 포인트 수
- **롤링 베스트**: 2초 / 5초 / 10초 / 20초(이동거리÷창 길이) · 100m / 500m(그 거리를 지난 실제 시간)
- **진동**: 최소 속도 이상에서 세션 최고 경신 시(쿨다운 5초, 0.3kts 히스테리시스), PB면 "PB 갱신!" — `VibrationEffect.createWaveform` (길이×횟수, 간격 120ms, 진폭 1..255)
- **자동 트림 감지**: 34kts(≈62km/h) 이상이 20초 넘게 이어지면 "차량 이동 등 지속 고속 구간 · 트림 권장" 메모를 기록에 남김

### 패들 종목 — `SUP` · `Kayak` · `Surfski` · `Rowing` (`StrokeDetector.kt` · `PaddleStatsCalculator.kt`)
| 항목 | 규칙 |
|---|---|
| 스트로크 감지 | 가속도계 합성 크기 \|a\| 와 자이로 크기 \|ω\| 를 각각 느린 EMA(기준 자세) 대비 편차로 바꿔 피크 감지 (가속도 1.2 m/s² · 자이로 1.2 rad/s 이상 → 최고점의 절반 아래로 내려오면 1회). 두 채널 중 먼저 완성된 피크 하나만 인정 |
| 노이즈 필터 | **0.3초(300ms) 미만 간격 피크는 버림** (최대 200 spm) · 6초 넘게 쉬면 새 구간 |
| 실시간 spm | 최근 스트로크 간격 최대 5개의 평균 → 60 ÷ 평균 간격. 3.5초 넘게 조용하면 0 |
| 평균 spm | 총 스트로크 ÷ 이동 시간(분) — 이동 = 속도 ≥ 1.0 km/h |
| 총 스트로크 · 스트로크당 거리 | 센서로 센 총 스트로크 · 전체 거리(m) ÷ 총 스트로크 |
| 페이스 (`/km`) | **평균** = 경과 시간 ÷ 거리(km) · **이동** = 움직인 시간 ÷ 그때 이동 거리 · **최고** = 가장 빠른 30초 롤링 창(창 60% 이상 · 20m 이상) |
| 실시간 페이스 | 최근 5개 GPS 속도 평균 → 0.8 km/h 미만이면 `—` |
| 기록 화면 | 패들 페이지가 **첫 화면**: 실시간 페이스 · 실시간 spm · 평균 페이스 · 이동 페이스 · 최고 페이스 · 평균 spm · 총 스트로크 · 스트로크당 거리 |
| 종료 요약 | 활동 기록 맨 위 요약 카드 + `index.json` · GPX `<desc>` 에 저장 |

### 서핑/파도 종목 — `Surf` · `SUPFoil` · `ProneFoil` · `Wakesurf` (`WaveDetector.kt`)
| 항목 | 규칙 |
|---|---|
| 파도 시작 | 속도 ≥ max(7.5, 최고 속도 × **0.42**) km/h |
| 파도 유지(히스테리시스) | 하한 = 상한 × 0.78 — 하한 아래로 **2샘플 연속** 떨어지면 종료 (GPS 공백이면 즉시 종료) |
| 최소 조건 | **5초 미만 또는 25m 미만은 파도로 세지 않음** · 세션 최고 속도 8 km/h 미만이면 파도 0개 |
| 기록 화면 | 서핑 페이지가 **첫 화면**: 총 파도 수 · 가장 긴 파도(m) · 최고 속도(km/h) · 서핑 시간 · 세션 타임 · "🌊 파도 타는 중!" 표시 |
| 종료 요약 | 활동 기록 맨 위 요약 카드: **총 파도 수 · 가장 긴 파도(m) · 최고 속도(km/h) · 서핑 시간 · 세션 타임** |

> 나머지 종목(윈드포일 · 윈드서핑 · 윙포일 · 카이트 …)의 계산과 AMOLED 검정 3종 화면(클래식 · 초대형 · 프로)은 **이전과 똑같습니다**.

---

## 프로젝트 구성

```
krwind-wear/
├── README_설치방법.md
├── PLAYSTORE_업로드_가이드.md              ← Play 스토어 내부 테스트 배포(.aab · 키스토어 · Secrets)
├── keystore.properties.example             ← 로컬 릴리스 서명 예시 (실제 비밀번호 파일은 커밋 금지)
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── docs/  privacy.html · index.html       ← 개인정보 처리방침 · GitHub Pages 용
│        · github-workflow-build-apk.yml   ← Play AAB 잡이 추가된 새 워크플로 (웹 UI에서 교체)
├── .github/workflows/build-apk.yml        ← GitHub Actions 워크플로 (Gradle 8.7 · JDK 17 → app-debug.apk → Artifact)
└── app/
    ├── build.gradle.kts                   ← AGP 8.6.1 · Kotlin 1.9.24 · Compose Compiler 1.5.14 · compileSdk 35 / targetSdk 35 / minSdk 30 · release 서명 설정
    └── src/main/
        ├── AndroidManifest.xml            ← 워치 standalone, 위치·심박·진동·알림·Foreground Service(location)
        ├── res/drawable/
        │   ├── sport_*.png (18종)          ← 미니앱 실루엣 아이콘 그대로 복사
        │   ├── ic_launcher.xml / ic_stat_krwind.xml
        │   └── res/values (strings · colors · themes)
        └── java/com/krwind/wear/
            ├── MainActivity.kt · KrWindApp.kt        ← 화면 전환(종목 → GPS → 기록 → 기록/설정)
            ├── data/  Sport.kt · AppPrefs.kt · SessionModels.kt · SessionStorage.kt (GPX 1.1 + index.json)
            ├── gps/   GpsFilter.kt · BestSpeeds.kt · RollingBest.kt · LiveSessionTracker.kt
            │          · StrokeDetector.kt · PaddleStatsCalculator.kt · WaveDetector.kt (v1.1.0)
            ├── service/ RecordingForegroundService.kt · RecordingStateHolder.kt
            ├── ui/    SportPickerScreen · GpsReadyScreen · RecordingScreen · HistoryScreen · SettingsScreen
            │          · SpeedColor · Theme · Components
            └── util/  Format.kt · Buzz.kt
```

### 버전 (호환성 검증 완료 조합)
| 항목 | 버전 |
|---|---|
| Android Gradle Plugin | 8.6.1 (Gradle 8.7 · JDK 17 필요 — 워크플로에서 자동 설치) |
| Kotlin / Compose Compiler | 1.9.24 / 1.5.14 (공식 짝) |
| Compose BOM | 2024.06.00 (ui·foundation·runtime 1.6.8) |
| Wear Compose (material · foundation) | 1.3.1 |
| Play Services Location | 21.3.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 30 (Wear OS 3.0+) — Play 신규 Wear 앱 targetSdk 35 요구사항 대응 |
| 앱 버전 | versionCode **13** · versionName **1.6.2** |
| 패키지명 · 앱 이름 | `com.krwind.wear` · **윈드로그**(WindLog) |

---

## 자주 묻는 질문

- **설치한 앱이 Play 스토어 앱이 아닌데 괜찮나요?** — 네. `app-debug.apk`는 디버그 서명 테스트 빌드입니다. v1.1.0 부터는 **플레이스토어 내부 테스트**로 설치할 수 있도록 `bundleRelease`(서명된 `.aab`) 설정과 워크플로가 준비되어 있습니다 → [`PLAYSTORE_업로드_가이드.md`](PLAYSTORE_업로드_가이드.md).
- **Actions 탭에 워크플로가 안 보여요** — `.github/workflows/build-apk.yml`이 저장소에 올라갔는지 확인하세요. Fork한 저장소라면 Actions 탭의 "I understand my workflows, go ahead and enable them" 버튼을 누르면 됩니다.
- **`gradlew` 파일이 없는데요?** — 의도된 것입니다. 워크플로가 `gradle/actions/setup-gradle`로 **Gradle 8.7을 자동 설치**한 뒤 `gradle :app:assembleDebug`를 실행하므로 `gradlew`/`gradle-wrapper.jar`가 필요 없습니다.
- **워치에서 "위치 권한" 팝업이 안 떠요** — 워치 **설정 → 앱 → 권한 → 윈드로그 → 위치**에서 직접 허용하세요.
- **심박이 0으로 표시돼요** — 설정에서 **심박 센서**를 켜고 신체 센서 권한을 허용해야 합니다 (기본 OFF — 배터리 절약).
- **기록이 중간에 끊기지 않나요?** — 화면이 꺼지거나 워터락(화면 잠금) 상태여도 Foreground Service가 GPS 업데이트를 계속 받습니다. 워치를 완전히 끄거나 앱 알림의 "종료"를 누를 때만 멈춥니다.
- **갤럭시 워치 8 / 울트라도 되나요?** — Wear OS 3.0 이상이면 기종과 관계없이 동일하게 설치·동작합니다.
- **Wear Installer 2가 Play 스토어에서 안 보여요** — 개발자 도구라 지역/계정에 따라 검색이 안 될 수 있습니다. 그때는 PC에서 `adb pair` / `adb connect` / `adb install -r app-debug.apk`로 설치하세요.
