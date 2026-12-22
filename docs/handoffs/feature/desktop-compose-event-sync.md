# Branch: `feature/desktop-compose-event-sync`

## Identity

- Tip: `1dd2a5a` — Increase Grogginess wedge arc sweep by 1.5x on Desktop and Android
- Parent/base: `main` at `6cf5371`
- Upstream: `origin/feature/desktop-compose-event-sync`
- Role: feature
- Worktree: `C:\Users\user1\Desktop\Projects\_worktrees\24-hr_clock_widget\feature-desktop-compose-event-sync`
- Owned paths: `relay/`, `shared/`, `desktop/`, `android/app/` (sync publisher, calendar raw-event exposure, `:shared` dependency, wedge gradient parity), `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`, `local.properties.example`, `README.md`, and this branch's handoff/index records.
- History: [desktop-compose-event-sync.history.md](desktop-compose-event-sync.history.md)
- Last verified: `2026-12-22`

## Goal and scope

- Goal: Synchronize Android Calendar events (all enabled calendars) and Planned Tasks one-way from the Pixel 9 Pro to PC via the existing Cloudflare Worker + D1 relay, while upgrading the PC app from the monolithic Python/Tkinter widget to a cross-platform Kotlin / Compose Multiplatform Desktop app sharing core domain/math/sync code with Android.
- Included: Cloudflare Worker `/v1/events/snapshot` endpoint + D1 migration `0003_synced_events.sql`, `:shared` Kotlin JVM module extraction, Android `EventsSyncPublisher` + `EventsSyncWorker` + opt-in Settings toggle, Compose Desktop `:desktop` widget with 1:1 Meridian Observatory dial rendering, hover tooltips, right-click phantom hand inspector, tray icon, settings tabs, bedtime countdown, and local Python sleep-cache bridge.
- Excluded: Two-way PC → Android editing, live Cloudflare production deployment / secret rotation, ADB install on Pixel 9 Pro, deletion of legacy `python/` directory or analysis scripts.
- Acceptance criteria: All relay, `:shared`, `:app`, and `:desktop` automated tests and builds pass; `validate_handoffs.py` passes; primary `main` checkout remains untouched.

## Changes since branch creation

- `304b528`: Added Cloudflare Worker `/v1/events/snapshot` sync (`0003_synced_events.sql`, `events-sync.ts`, Vitest suite), extracted `:shared` Kotlin JVM module, added Android `EventsSyncPublisher`, and built Compose Multiplatform `:desktop` widget.
- `d3012ca`: Fixed desktop dial rendering parity (Cyan→Red-Orange energy curve, awake segments, vibrant sleep wedges + stage curve, 2-triangle phase markers, outer-orbit sun/moon) and jitter-free window resizing.
- `62e9d10`: Added live day/night + real-time orange-hand system tray icon (`DesktopTrayIcon.kt`).
- `41b06b7`: Added `sleepLogs` (with stages & awake periods) and `bathyphaseHour` to the Pixel 9 Pro → Relay → PC snapshot sync; deployed Cloudflare D1 migration + `EVENTS_SYNC_TOKEN` secret + Worker (`a57d653f`) and verified live sync on BigBoy (`4` events, `1` task, `16` sleep logs, bathyphase `7.27`).
- `783ff3e`: Redesigned desktop Settings into compact Android-parity cards with bespoke `28.dp` display glyphs (`DesktopDisplayGlyphs.kt`) and normalized Cloudflare weak `W/` ETags.
- `25ca74f`: Applied monochrome Graphite & Silver Haze gradient symmetrically to Wind-down and Grogginess wedges + glyphs on both Desktop and Android.
- `1dd2a5a`: Increased Grogginess wedge arc sweep by `1.5×` (`2.25h` at default `tauInertia = 1.5h`) on both Desktop and Android.

## Current status

- Working tree: clean; ready to push and merge.
- Base relationship: branched from local `main` at `6cf5371`, merged with `origin/main`.
- Validation: `relay` (`tsc --noEmit`, 24/24 Vitest), `:shared:test`, `:app:testDebugUnitTest` (167/167), `:app:assembleDebug`, `:desktop:test`, `:desktop:createDistributable`, live Cloudflare deploy, Pixel 9 Pro ADB install, and BigBoy live desktop sync all verified.
- Risks/blockers: Primary checkout `main` has uncommitted edits in `DisplayElementGlyphs.kt` and `ClockRenderer.kt`; awaiting owner choice to stash/merge into `main` or merge via PR.
- Stashes: none.

## Next actions

1. Owner review of changes and authorization to commit/push `feature/desktop-compose-event-sync`.
2. Deploy `relay/` migration + secret + Worker, add `EVENTS_SYNC_TOKEN` to `local.properties`, install APK on Pixel 9 Pro via direct `adb install -r`, enable **Sync calendar & tasks to PC**, and launch `.\gradlew.bat :desktop:run`.

## Merge and cleanup

- PR base: `main`
- Readiness: ready after owner review & live end-to-end verification
- Required predecessor: none
- Primary checkout: `C:\Users\user1\Desktop\Projects\24-hr_clock_widget`
- After merge: verify reachability from the remote default branch; append closure history, archive this file and its history, update global HISTORY/index, remove the sibling worktree, then delete local/remote branch after authorization.
