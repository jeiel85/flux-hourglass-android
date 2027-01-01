# Changelog

All notable changes are recorded here. New entries go on top.

The format loosely follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [2.0.2] — 2027-01-01

### Fixed
- **"Flux Hourglass isn't responding" on slow devices.** The glass was prepared in one go and then drawn without a pause, so the digits and buttons waited behind it for seconds. It is now prepared in small steps and rests between frames when the graphics chip falls behind. The preparation also measures the chip, and a very slow one gets a much coarser glass from the first frame. Devices that keep up draw as before.

### Changed
- The emulator check fails if the glass never appears, and records what each thread was waiting for when the app stops responding.

## [2.0.1] — 2027-01-01

### Fixed
- **The app icon on the home screen.** 2.0.0 showed the default Android icon because one layer of the adaptive icon was an empty vector, which Android refuses to open. `IconTest` now opens and draws the icon.

## [2.0.0] — 2027-01-01

The Android app is rebuilt from scratch. The web version is unchanged.

### Added
- **A glass hourglass** drawn with OpenGL ES 3.0 in front of a plaster wall: refraction, window reflections and a cast shadow. Night and day walls follow the system theme or can be chosen.
- **Sand that is the clock.** Up to 20,000 simulated grains; they only pass the neck as time passes, so the amount left on top always equals the time left.
- **Flip to start.** Turning the device over (or pressing Flip) starts the timer. Turning it over mid-run counts back the sand that already fell. This can be turned off.
- **The end is announced on time** with the screen off, in another app, after the process is killed, or after a reboot (exact alarm + notification). 1.x only worked while it was on screen.
- **A notification with the time left** while you are in another app, with pause and stop.
- **Choice of end signal**: sound and vibration, vibration only, or silent. Korean and English text.

### Changed
- **The four modes became four fillings of the same glass**: LED is now steel beads, Water is night sea that glows where it moves, Fire is embers that cool as they fall and glow again when turned back up. The saved choice carries over.
- **Pausing lays the glass on its side**; the digits move to where the neck's colon was.
- **Rubbing the glass moves the grains** in place of drawing barrier lines.
- The last duration, filling, tilt sensitivity and grain size from 1.x carry over.

### Removed
- **Tilt calibration**: the app uses the direction of gravity itself, so there is no zero point to set.
- **Particle density slider**: grain size now decides how many grains fit.
- **Drawn barrier lines**, replaced by rubbing the glass.

### Permissions
- New: notifications, exact alarm, and start-up (to set the alarm again after a reboot). Still no internet permission.
- Requires OpenGL ES 3.0.

## [1.11.0] — 2026-12-07

### Fixed
- **Android Sand mode: tilting the phone pours the heap toward the low edge** (#3). The slump thresholds were clamped at zero and landing grains were nudged against the tilt, so tipping the phone only flattened the pile. Now, as in the web version, the thresholds can go negative (sand flows "uphill" on screen, downhill for real gravity), the edge columns take part in slumping, landing grains slide with the tilt, the slump runs enough passes per frame for the slope to travel across the heap, and grains that reach a screen edge pile against it instead of vanishing. The surface now leans with gravity. New `SandTiltPhysicsTest` covers it with a seeded simulation.
- **Old `/#kr` links open the landing page in Korean** again. The redesign replaced the Korean section with a language toggle, so those links had been landing on the English (or auto-detected) page.
- **Android CI smoke test can no longer hang for 6 hours.** The hangs came from the failure branch: after the emulator's adb connection closed, `adb logcat` waited for the device forever. The launch check is now `scripts/ci/smoke-launch.sh`: every adb call has a time limit, a dropped connection gets one retry after an adb-server restart, and a failure prints whether the app or the emulator died. The job is also capped at 30 minutes (the step at 20).

### Changed
- **New app icon.** A cleaner hourglass with curved glass bulbs, sand draining through the neck as a thin stream onto a domed pile — the same picture as the running Sand screen. The launcher background is plain black (the leftover keyline grid is gone), the themed (monochrome) icon uses the same silhouette, and the legacy mipmaps and the 512 px Play Store icon are rendered from the vector by `scripts/gen_store_icon.py`.
- **The web app and landing page use the new icon too**: favicon (SVG and 32 px), home-screen/PWA icons (192, 512, maskable) and the Apple touch icon come from the same generator, and the tab icon that fills with sand while a timer runs is redrawn in the new shape. The offline cache version is bumped so installed copies pick them up.
- The landing page's and README's Android version-history tables are generated from `docs/releases/versions.json` (`node scripts/web/versions.mjs`); Web CI fails if they drift.
- Guarded `localStorage` and toast helpers now live in one module (`docs/js/common.js`) shared by the app, the landing page and tilt. The offline cache version is bumped to pick it up.
- New `tests/web/sw.test.mjs` checks that every file the service worker precaches exists and that every module the app imports is precached.

## [Web 1.0.0] — 2026-09-25

The web version and a new landing page. The Android app is unchanged.

### Added
- **Web app** at [`/app/`](https://jeiel85.github.io/flux-hourglass-android/app/): the four visualizers (Sand, LED, Water, Fire) ported to Canvas 2D with the app's setup, running, paused and finished screens — presets, the HR/MIN/SEC picker (drag, wheel, arrows, keyboard), hold-to-reveal, drag-to-draw walls, sandbox physics sliders, procedural soundscapes and the completion chime (Web Audio), device-tilt gravity (DeviceMotion, ← → on a keyboard), wake lock while running, and a tab icon + title that count down.
- **Shareable timer links** — `?t=25m&m=fire` loads a duration and material; the setup screen's `SHARE` copies (or natively shares) the current one.
- **Installable and offline** — web app manifest and a network-first service worker scoped to `/app/`.
- **Landing page redesign** — the hero is a live one-minute hourglass synced to the visitor's clock, with live previews of all four materials, shareable preset links, and English/Korean.
- `tests/web/` (Node's built-in test runner) and a Web CI workflow.

### Changed (web port vs. the app)
- **Tilt settles the sand surface perpendicular to gravity.** The app clamps its slump thresholds at zero and biases landing grains against the tilt, so tipping the phone only ever flattens the heap; the port lets sand flow "uphill" on screen so the surface tilts like a real hourglass.
- **Drawn walls stop fast grains** with a swept collision test instead of letting them tunnel through, and grains that reach a screen edge under strong tilt slide down it instead of vanishing.
- **The density slider no longer changes the timer's pace** — each grain's share of the pile is divided by density.
- Fire flames are drawn as soft additive sprites that taper to a tip; water bubbles rise and pop at the surface.

## [1.10.0] — 2026-08-10

### Removed
- **11 visualizer modes cut.** Dropped Nebula, Moss, Ink, Crystal, Wax, Flip, Magnetic, Aurora, Rain, Black Hole, and Electric to refocus the app on its hourglass identity. Users who had one of these modes persisted as their last selection automatically fall back to Sand on next launch.

### Changed
- **LED mode reworked into a liquid-level dot matrix.** The 16×32 grid now fills bottom-up with a surface that tilts like a real liquid when the device tips (accelerometer is now actually used; the previous dead sensor/calibration code was removed), and the boundary cells carry a subtle pulse. The sound toggle is hidden in LED since it has no soundscape.
- **Sand soundscape added.** Procedural audio now synthesizes a soft falling-grain sound for Sand, alongside the existing campfire and wave sounds. The generic hum fallback for modes without a dedicated sound was removed.
- **Fire respects the Sandbox gravity setting.** The Gravity Sensitivity slider now meaningfully affects flame rise, ember turbulence, and tilt bias in Fire mode (behavior at 1.0× is unchanged).

## [1.9.1] — 2026-06-15

### Fixed
- **Setup Screen controls no longer disappear.** The time picker (`HR/MIN/SEC`), Quick Presets, and `START` button could be pushed off the bottom edge — and made unreachable — whenever the content was taller than the viewport (short/split screens, large font scale, tall insets). The content now lives in a min-height vertical scroll container: identical SpaceBetween layout when it fits, scrollable when it doesn't, so every control stays reachable.

## [1.9.0] — 2026-06-15

### Changed
- **Object selector → single swipe-through row.** Replaced the fixed three-row (3×5) object grid on the Setup Screen with one horizontally scrollable `LazyRow` filmstrip. Fixed one-row footprint regardless of object count, auto-centers the selected object, and edge-fade gradients hint that the strip continues off-screen — reclaiming the vertical space the time picker and `START` button need.

## [1.8.0] — 2026-06-15

### Added
- **Sandbox Settings Panel**: Sliders to adjust Gravity Sensitivity (0.3x to 2.5x), Particle Size (0.6x to 2.2x), and Particle Density (0.5x to 2.0x), accessible via the Setup Screen's `S E T T` button.
- **Procedural Soundscapes**: Real-time PCM audio synthesis using math-modeled white noise and wave filters to generate immersive environments for rain (low-pass noise), fire (crackles + pops), and water (amplitude-modulated wave noise) with zero APK bloat.
- **Interactive Obstacle Drawing**: Drag-to-draw temporary fading barrier lines that deflect sand particles, water splashes, and rain drops dynamically using elastic 2D collision physics.

## [1.7.0] — 2026-06-14

### Added
- 5 Premium interactive accelerometer-driven simulation modes:
  - **Magnetic Ferrofluid Mode (MAGNETIC)** featuring spiky fluid peaks, time-based sine wave micro-vibrations, and draggable virtual magnet attraction center.
  - **Aurora Flow Field Mode (AURORA)** featuring glowing color sweeps in a mathematical flow field, gravity-based sediment settling, and touch vortex swirl force.
  - **Rain & Ripples Mode (RAIN)** featuring sliding rain condensation drops on glass, collision raindrop merging, and radial wipe deflection on touch.
  - **Accretion Black Hole Mode (BLACKHOLE)** featuring orbiting star particles spiraling into a central gravitational singularity that grows stronger over time.
  - **Tesla Plasma Globe Mode (ELECTRIC)** featuring electric discharge arcs calculated by midpoint displacement recursion, convective anti-gravity rising, and touch-focused arcs with haptic micro-pulses.

## [1.6.0] — 2026-06-13

### Added
- Premium **Campfire-to-Embers (FIRE) Mode** featuring crossed firewood logs, progressive flame decay, breathing red-hot charcoal, and crackling spark particles.
- Accelerometer-driven **Interactive Tilt Physics** for fire flames and floating embers.

### Changed
- Upgraded the Gradle wrapper and project build configuration to **Gradle 9.5.1** to fix Windows Kotlin DSL script compilation conflicts.
- Converted calibration averages to Float inside `MainActivity.kt` to resolve Kotlin compilation type mismatches.

## [1.5.0] — 2026-05-28

### Added
- Premium **Water Mode** featuring double-layer translucent wave rendering, rising wobbly gaseous bubbles, and gravity-accelerated splashes.
- **Spring-Damper Tilt Physics** for realistic, fluid sloshing dynamics driven by device accelerometer tilting.
- **Full-Screen Immersive Mode** utilizing AndroidX's `WindowInsetsControllerCompat` to completely hide status and navigation bars with transient swipe-to-reveal gestures.

### Changed
- Aligned physical tilting scaling and gravity-lean calculation limits for falling water and splash particles to achieve high-fidelity visual alignment.

## [1.4.0] — 2026-05-28

### Added
- **Gravity-aware screen rotation** that snaps visual content to four physical 90° orientations so sand/LEDs always fall downward toward gravity.
- **Proportional pile rescaling** across orientation changes to keep filling volume layout balanced.

### Improved
- Bottom **PAUSE / RESET** control pill readability: added dark semi-transparent backdrops and increased text alpha.

## [1.3.0] — 2026-05-28

### Added
- **LED Grid Mode** featuring a beautiful retro 16×32 pixel art sand/light simulation, toggleable via the top screen tabs.
- Accelerometer-driven **gyro response** causing in-flight sand columns to bend and piles to slump organically toward gravity.

### Improved
- Sand accumulation expanded to **100% full height coverage** on timer completion.
- Smoother grain rendering with 90 particle columns.

## [1.2.0] — 2026-05-27

### Added
- Soft three-note completion chime via `ToneGenerator` on the notification
  stream, alongside the existing vibration pulse.
- Persisted last H R / M I N / S E C via a `Preferences` DataStore
  (`timer_prefs`). Pickers are pre-seeded with the last started duration on
  every launch.
- `TimerPreferences` helper with clamped read/save and the `LastDuration`
  data class.

### Changed
- `androidx.datastore.preferences` dependency activated.

## [1.1.0] — 2026-05-27

### Added
- Quick presets (`1m / 3m / 5m / 10m / 25m / 1h`) on the setup screen.
- `Paused` timer state with `P A U S E` / `R E S U M E` controls and a
  dedicated paused screen showing remaining time + percent left.
- `KeepScreenOn()` composable keeps the display awake during the running phase
  and releases the flag the moment the timer leaves Running.

### Changed
- Bottom controls on the running screen now host both `P A U S E` and
  `R E S E T` instead of just reset.

## [1.0.0] — 2026-05-27

### Added
- Particle-physics hourglass timer.
- Setup screen with HR / MIN / SEC drag-or-tap pickers.
- Accelerometer-driven sand pile slumping.
- Touch-and-hold reveal of exact remaining time.
- Completion vibration pulse + endless breathing background pulse on the
  finished screen.
- GitHub Actions CI (`android-ci.yml`) and release pipeline (`release.yml`).
- Gradle wrapper checked in.
- `scripts/build_release.ps1` and `scripts/export-play-store-release.ps1` for
  one-command desktop export.
- Unit tests for the timer state machine and the particle system, plus a
  Roborazzi screenshot baseline of the setup screen.
