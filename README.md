# Flux Hourglass

> An ultra-minimalist particle-physics hourglass timer — for Android and the web.
> Pure black-and-white, no analytics, no ads.
>
> **Try it in your browser:** <https://jeiel85.github.io/flux-hourglass-android/app/>

<p align="center">
  <img src="docs/assets/setup.png" alt="Flux Hourglass setup screen" width="280">
</p>

<p align="center">
  <a href="https://github.com/jeiel85/flux-hourglass-android/actions/workflows/android-ci.yml">
    <img src="https://github.com/jeiel85/flux-hourglass-android/actions/workflows/android-ci.yml/badge.svg" alt="Android CI">
  </a>
  <a href="https://github.com/jeiel85/flux-hourglass-android/releases">
    <img src="https://img.shields.io/github/v/release/jeiel85/flux-hourglass-android?include_prereleases&sort=semver" alt="Latest release">
  </a>
  <img src="https://img.shields.io/badge/min%20SDK-24-blue" alt="minSdk 24">
  <img src="https://img.shields.io/badge/target%20SDK-36-blue" alt="targetSdk 36">
</p>

## Highlights

- **Particle-physics hourglass.** Each grain is an independent particle that falls, collides, and is absorbed into a sand pile that grows toward 50% of the screen as the timer ends.
- **Tilt-aware.** The accelerometer feeds a live gravity vector into the slumping pass — tip the phone and the pile pours toward the lower edge.
- **Touch-to-reveal time.** Press anywhere on the running screen to fade in exact remaining `HH : MM : SS`; release to return to pure sand.
- **Quick presets.** `1m / 3m / 5m / 10m / 25m / 1h` chips seed the pickers in one tap.
- **Pause / Resume.** Faint controls opposite reset; pause shows exact remaining time + percent.
- **Remembers last duration.** A DataStore persists the last duration so pickers are pre-seeded.
- **Sandbox Settings Panel.** Real-time sliders to customize Gravity Sensitivity ($0.3\times$ to $2.5\times$), Particle Size ($0.6\times$ to $2.2\times$), and Particle Density ($0.5\times$ to $2.0\times$) in real-time.
- **Procedural Soundscapes.** Math-modeled real-time PCM audio synthesis for sand grains, campfire, and waves, utilizing zero-byte resource files.
- **Interactive Obstacle Drawing.** Drag-to-draw temporary fading barrier lines that deflect sand particles and water splashes dynamically using elastic 2D collision physics.
- **Four focused visualizer modes.** Includes Sand (particle-physics hourglass), LED (liquid-level dot matrix that tilts like a real surface), Water (sloshing waves, bubbles, splashes), and Fire (campfire that burns down to glowing embers).

## Web version

The landing page and the web app are plain static files in [`docs/`](docs/),
served by GitHub Pages straight from `main` — no build step, no dependencies.

| Path | What it is |
|------|------------|
| [`docs/index.html`](docs/index.html) | Landing page (live hero hourglass, material previews, EN/KO) |
| [`docs/app/`](docs/app/) | The web app, its manifest and offline service worker |
| [`docs/js/sim/`](docs/js/sim/) | Canvas ports of the Sand, LED, Water and Fire visualizers |
| [`docs/js/`](docs/js/) | App/landing controllers, tilt, Web Audio, duration parsing, shared storage/toast helpers (`common.js`) |
| [`tests/web/`](tests/web/) | Node test-runner tests for the physics, share links, offline precache list and version tables |

Timers are shareable links: `app/?t=25m&m=fire` (durations like `90s`,
`1h30m`, `1:30:00`; materials `sand`, `led`, `water`, `fire`).

```powershell
# Tests (Node 22+)
node --test "tests/web/*.test.mjs"

# Local preview: any static server that serves .js as text/javascript
npx --yes http-server docs -c-1
```

`docs/assets/og.png` (the share image) is rendered from the real sand
simulation by [`scripts/web/og.html`](scripts/web/og.html) — the command is in
that file's header. When the list of app files changes, add it to `SHELL` and
bump `VERSION` in [`docs/app/sw.js`](docs/app/sw.js) — `tests/web/sw.test.mjs`
fails if a precached file is missing or an imported module isn't precached.

The Android version-history tables (below, and in the landing page footer) are
generated from [`docs/releases/versions.json`](docs/releases/versions.json):
edit that file, then run `node scripts/web/versions.mjs`.

## Version history

<!-- versions:start — generated from docs/releases/versions.json by scripts/web/versions.mjs -->

| Version | Date | Notes |
|---------|------|-------|
| [1.11.0](docs/releases/v1.11.0.md) | 2026-12-07 | New app icon; tilting pours the Sand pile toward the low edge |
| [1.10.0](docs/releases/v1.10.0.md) | 2026-08-10 | Trim 15 modes to 4 (Sand/Water/Fire/LED); LED liquid-level rework, Sand soundscape, Fire gravity setting |
| [1.9.1](docs/releases/v1.9.1.md) | 2026-06-15 | Fix: time picker & START button could disappear on the setup screen |
| [1.9.0](docs/releases/v1.9.0.md) | 2026-06-15 | Swipeable single-row object selector |
| [1.8.0](docs/releases/v1.8.0.md) | 2026-06-15 | Sandbox Settings, Procedural Soundscapes, Interactive obstacle drawing |
| [1.7.0](docs/releases/v1.7.0.md) | 2026-06-14 | 5 premium modes: Magnetic, Aurora, Rain, Black Hole, Electric |
| [1.6.0](docs/releases/v1.6.0.md) | 2026-06-13 | Premium Fire Mode + interactive tilt physics |
| [1.5.0](docs/releases/v1.5.0.md) | 2026-05-28 | Premium Water Mode + spring-damper sloshing, Immersive Mode |
| [1.4.0](docs/releases/v1.4.0.md) | 2026-05-28 | Snapping gravity screen rotation & pile rescaling |
| [1.3.0](docs/releases/v1.3.0.md) | 2026-05-28 | Retro LED Grid Mode & gyro-based pile slumping |
| [1.2.0](docs/releases/v1.2.0.md) | 2026-05-27 | Completion chime + persisted last duration |
| [1.1.0](docs/releases/v1.1.0.md) | 2026-05-27 | Quick presets, pause/resume, keep-screen-on |
| [1.0.0](docs/releases/v1.0.0.md) | 2026-05-27 | Initial release — particle hourglass core |

<!-- versions:end -->

See [`CHANGELOG.md`](CHANGELOG.md) for the full log.

## Build

Requirements:

- Android Studio Hedgehog+ (Android Gradle Plugin 9.1)
- JDK 21
- Android SDK 36

```powershell
# Debug APK -> app/build/outputs/apk/debug/
.\gradlew.bat assembleDebug

# Unit + Roborazzi screenshot tests
.\gradlew.bat test
```

The repo ships `debug.keystore.base64`. Decode it once with
`certutil -decode debug.keystore.base64 debug.keystore` so debug builds are
signed with a stable SHA.

## Release

A signed release needs four environment variables — `KEYSTORE_PATH`,
`STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (CI also accepts the `RELEASE_*`
variants). The end-to-end procedure is documented in [`RELEASE.md`](RELEASE.md).

```powershell
$env:KEYSTORE_PATH = "$HOME\.keystore\flux-hourglass-upload.jks"
$env:STORE_PASSWORD = "***"
$env:KEY_ALIAS = "upload"
$env:KEY_PASSWORD = "***"

.\scripts\build_release.ps1 -Version 1.2.0
```

This runs tests, produces signed APK + AAB, and copies the
AAB + release notes to `Desktop\Build\` for inspection. Play upload itself is
done by `play-release.yml` when the tag is pushed.

## CI

- [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) — unit tests + `assembleDebug` on every push/PR.
- [`.github/workflows/release.yml`](.github/workflows/release.yml) — signed APK + AAB build, GitHub Release published from `docs/releases/vX.Y.Z.md` when a `vX.Y.Z` tag is pushed.

- [`.github/workflows/play-release.yml`](.github/workflows/play-release.yml) — on the same `vX.Y.Z` tag, builds the Play AAB, checks it is signed with the pinned Play upload key, and uploads it to the Play `alpha` track with the notes from `play_store/release_notes/vX.Y.Z.txt`. Runs in the `play` environment (approval by jeiel85, `main`/`v*` only). Can also be started by hand with `dry_run` (build + signature check + track listing, no upload).

`release.yml` only publishes the GitHub Release and `play-release.yml` only uploads to Play, so one tag never uploads the same build twice. Do not also upload that version to Play Console by hand. `release.yml` uses the repository secrets `RELEASE_*`; `play-release.yml` uses the `play` environment secrets `PLAY_UPLOAD_KEYSTORE_B64`, `PLAY_UPLOAD_STORE_PASSWORD`, `PLAY_UPLOAD_KEY_ALIAS`, `PLAY_UPLOAD_KEY_PASSWORD` and `PLAY_SERVICE_ACCOUNT_JSON`. See [`RELEASE.md`](RELEASE.md) §3.

## Permissions

`VIBRATE` only. No `INTERNET`. No location. No camera. No storage.

## License

This repository is the personal codebase of [@jeiel85](https://github.com/jeiel85).
All rights reserved unless an explicit license is added.

---

<a id="kr"></a>

## 한국어 안내

칠흑 같은 배경에 입자 물리 기반의 모래시계 한 개만 있는 Android 타이머입니다.
네트워크·광고·분석 코드 없음, 권한은 `VIBRATE` 하나뿐.

### 주요 기능

- **입자 물리 모래시계** — 각 모래알이 독립 입자로 떨어지고 충돌하며 화면 절반 높이까지 쌓입니다.
- **기기 기울임 인식** — 가속도계가 중력 벡터를 실시간으로 넘겨 기울이면 모래가 낮은 쪽으로 쏠립니다.
- **꾹 누르면 시간 표시** — 화면을 누르고 있는 동안 정확한 `HH : MM : SS`가 나타납니다.
- **빠른 프리셋** — `1m / 3m / 5m / 10m / 25m / 1h` 한 번 탭으로 시·분·초가 채워집니다.
- **일시정지/재개** — `P A U S E` 후 남은 시간과 잔여 비율을 표시, `R E S U M E`으로 그 시점부터 다시 카운트다운.
- **타이머 동안 화면 켜짐** — 실행 상태에서만 `FLAG_KEEP_SCREEN_ON`을 걸고, 일시정지·완료·리셋 즉시 해제.
- **마지막 시간 기억** — 종료 후 다시 켜도 직전에 시작했던 시·분·초가 그대로 채워져 있습니다.
- **부드러운 완료음** — 알림 스트림에 세 음짜리 톤을 짧게 울려 진동과 함께 종료를 알립니다. 무음/방해금지 설정을 그대로 따릅니다.
- **샌드박스 설정 패널**: 중력 감도(0.3x ~ 2.5x), 입자 크기(0.6x ~ 2.2x), 입자 밀도(0.5x ~ 2.0x)를 자유롭게 실시간 조절 (Setup 화면의 S E T T 버튼).
- **실시간 알고리즘 사운드**: 알고리즘에 기반해 모래알 떨어지는 소리, 모닥불 장작 소리, 파도 소리를 리소스 없이 실시간 PCM 합성 (SOUND 토글).
- **인터랙티브 장애물 그리기**: 화면을 문질러 임시 장애물 선을 그리면 모래알과 물보라가 탄성 물리로 튕겨 나감 (드래그 드로잉).
- **4가지 비주얼라이저 모드**: 입자 물리 모래시계(Sand), 액체 수면처럼 기울어지는 도트 매트릭스(LED), 슬로싱 파도·버블·스플래시(Water), 타다가 잔불로 꺼지는 모닥불(Fire)을 탑재.

### 빌드·릴리즈 절차

이 저장소에서 새 버전을 만드는 정해진 절차는 [`RELEASE.md`](RELEASE.md)에
한국어로 정리되어 있습니다.

### 랜딩 페이지 · 웹 버전

[랜딩 페이지](https://jeiel85.github.io/flux-hourglass-android/)와
[웹 앱](https://jeiel85.github.io/flux-hourglass-android/app/)은 GitHub Pages가
`main` 브랜치의 `docs/` 폴더를 빌드 없이 그대로 호스팅합니다. 웹 앱은 안드로이드
앱의 네 가지 모드를 Canvas로 옮긴 것이며, `?t=25m&m=fire`처럼 링크로 타이머를
공유할 수 있고 오프라인에서도 동작합니다. 구조와 테스트 방법은 위의
[Web version](#web-version) 절을 참고하세요.
