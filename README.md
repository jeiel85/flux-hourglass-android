# Flux Hourglass

> A glass hourglass timer for Android, and a lighter version for the web.
> The sand left in the top bulb is the time left. No ads, no analytics, no internet permission.
>
> **Try the web version:** <https://jeiel85.github.io/flux-hourglass-android/app/>

<p align="center">
  <img src="docs/assets/setup.png" alt="Flux Hourglass 2.0: choosing a time, sand running, and the glass laid on its side while paused" width="820">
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

## Highlights (Android 2.0)

- **The sand is the clock.** Grains only pass the neck when the clock says so, so the count left in the top bulb always matches the time left.
- **Up to 20,000 grains**, each one simulated: they fall, pile up, and slump when the slope gets too steep.
- **Real glass.** An OpenGL ES 3.0 scene refracts the wall behind the bulbs, reflects the window, and casts the hourglass's shadow.
- **It follows the device.** Tilt it and the sand leans; shake it and grains jump; rub the glass and they move aside.
- **Turn it over to start.** Flip the device (or press Flip). Flip it mid-run and it counts back the sand that already fell; this can be turned off.
- **Four fillings.** Sand, steel beads, night sea (glows blue where it moves), and embers that cool as they fall.
- **It ends on time.** An exact alarm announces the end with the screen off, in another app, after the process is killed, or after a reboot.
- **Set a time from 1 second to 99:59:59** with the marks engraved on the glass (1, 3, 5, 10, 25, 60 min) or the rolling digits beside the neck.

## Web version

The landing page and the web app are plain static files in [`docs/`](docs/),
served by GitHub Pages straight from `main` — no build step, no dependencies.

| Path | What it is |
|------|------------|
| [`docs/index.html`](docs/index.html) | Landing page (live hero hourglass, material previews, EN/KO) |
| [`docs/app/`](docs/app/) | The web app, its manifest and offline service worker |
| [`docs/js/sim/`](docs/js/sim/) | Canvas ports of the Sand, LED, Water and Fire visualizers from Android 1.x |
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
| [2.0.2](docs/releases/v2.0.2.md) | 2027-01-01 | Fix: the app could stop responding on slow devices while the glass was being drawn |
| [2.0.1](docs/releases/v2.0.1.md) | 2027-01-01 | Fix: the home screen showed the default Android icon instead of the hourglass |
| [2.0.0](docs/releases/v2.0.0.md) | 2027-01-01 | Rebuilt from scratch: a glass hourglass whose sand is the time left, started by turning it over, with an alarm that ends on time |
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

## Structure (Android)

The screen is a thin layer over plain state, so each part can be tested without a device.

| Package | Responsibility |
|---------|----------------|
| `sand/` | Glass outline and grain simulation. Plain Java, no Android classes. |
| `timer/` | The run itself: start, pause, flip, end. Saved on every change so a killed process picks up where it was. |
| `alarm/` | Exact alarm, notifications, the end sound, and re-arming after a reboot or update. |
| `glass/` | Tilt, the scene (run → glass angle and sand amount), and the OpenGL renderer. Shaders are in `assets/glass/`. |
| `sound/` | Synthesised sound of falling sand. |
| `ui/` | Compose controls drawn on top of the glass. |

The pattern is MVVM: `HourglassModel` exposes state from `timer/` and the preferences, and the UI only reads it and sends actions back.

Tools that made the bundled assets:

- `tools/glass/preview.py` renders the app's own shaders on a PC (needs Chrome).
- `tools/fonts/make.py` subsets the fonts to the characters in `strings.xml`. Run it again after changing any text.
- `tools/sound/chime.py` synthesises the end sound, and `tools/store/icon.py` cuts the launcher icon.

## Build

Requirements:

- Android Gradle Plugin 9.1 (the wrapper fetches the matching Gradle)
- JDK 21
- Android SDK 36

```powershell
# Debug APK -> app/build/outputs/apk/debug/
.\gradlew.bat assembleDebug

# Unit + Roborazzi screenshot tests
.\gradlew.bat test
```

Debug builds install as `com.flux.hourglass.debug`, next to the released app.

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

No `INTERNET`. No location, camera, microphone or storage.

| Permission | Why |
|------------|-----|
| `POST_NOTIFICATIONS` | Say that time is up, and show the time left while you are in another app. The timer still works if you refuse. |
| `USE_EXACT_ALARM` (`SCHEDULE_EXACT_ALARM` on Android 12) | Announce the end on time with the screen off. |
| `RECEIVE_BOOT_COMPLETED` | Set the alarm again after a restart. |
| `VIBRATE` | Vibrate when time is up. |

Android 7.0 or later with OpenGL ES 3.0.

## License

All rights reserved. See [`LICENSE`](LICENSE). Bundled fonts keep their own
licence ([`OFL`](app/src/main/assets/licenses/)).

---

<a id="kr"></a>

## 한국어 안내

회벽 앞에 세운 유리 모래시계로 시간을 재는 Android 타이머입니다. 위에 남은 모래의
양이 곧 남은 시간입니다. 광고·분석 도구·인터넷 권한이 없습니다.

### 주요 기능 (안드로이드 2.0)

- **모래가 곧 시계** — 시간이 흐른 만큼만 알갱이가 목을 지나므로, 위에 남은 알갱이 수가 남은 시간과 늘 맞습니다.
- **알갱이 2만 개** — 하나하나 떨어지고 쌓이며, 비탈이 가팔라지면 무너집니다.
- **유리** — OpenGL ES 3.0으로 뒤의 벽을 꺾어 보이고, 창이 비치며, 벽에 그림자가 집니다.
- **기기를 따르는 움직임** — 기울이면 모래가 쏠리고, 흔들면 튀고, 유리를 문지르면 비켜납니다.
- **뒤집어서 시작** — 기기를 뒤집거나 '뒤집기'를 누릅니다. 재는 중에 뒤집으면 내려간 모래만큼을 거꾸로 잽니다(설정에서 끌 수 있음).
- **네 가지 재료** — 모래, 쇠구슬, 움직이면 푸르게 빛나는 밤바다, 떨어지며 식는 불씨.
- **제시간에 알림** — 화면을 끄거나, 다른 앱을 쓰거나, 프로세스가 죽거나, 기기를 다시 켜도 정확한 알람으로 끝을 알립니다.
- **1초부터 99시간 59분 59초까지** — 유리에 새긴 1·3·5·10·25·60분을 누르거나 목 양옆의 숫자를 굴려 고릅니다.

권한은 알림, 정확한 알람, 부팅 완료, 진동입니다. 쓰는 까닭은 위의 [Permissions](#permissions) 표에 있습니다.

### 빌드·릴리즈 절차

이 저장소에서 새 버전을 만드는 정해진 절차는 [`RELEASE.md`](RELEASE.md)에
한국어로 정리되어 있습니다.

### 랜딩 페이지 · 웹 버전

[랜딩 페이지](https://jeiel85.github.io/flux-hourglass-android/)와
[웹 앱](https://jeiel85.github.io/flux-hourglass-android/app/)은 GitHub Pages가
`main` 브랜치의 `docs/` 폴더를 빌드 없이 그대로 호스팅합니다. 웹 앱은 안드로이드
1.x의 네 가지 모드를 Canvas로 옮긴 것이며, `?t=25m&m=fire`처럼 링크로 타이머를
공유할 수 있고 오프라인에서도 동작합니다. 구조와 테스트 방법은 위의
[Web version](#web-version) 절을 참고하세요.
