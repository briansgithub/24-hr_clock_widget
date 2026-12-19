# Branch: `feature/desktop-compose-event-sync`

## Identity

- Tip: `6cf5371` + uncommitted implementation — Desktop Compose widget & Pixel 9 Pro event/task sync
- Parent/base: `main` at `6cf5371`
- Upstream: none
- Role: feature
- Worktree: `C:\Users\user1\Desktop\Projects\_worktrees\24-hr_clock_widget\feature-desktop-compose-event-sync`
- Owned paths: `relay/`, `shared/`, `desktop/`, `android/app/` (sync publisher, calendar raw-event exposure, `:shared` dependency), `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`, `local.properties.example`, `README.md`, and this branch's handoff/index records.
- History: [desktop-compose-event-sync.history.md](desktop-compose-event-sync.history.md)
- Last verified: `2026-12-18`

## Goal and scope

- Goal: Synchronize Android Calendar events (all enabled calendars) and Planned Tasks one-way from the Pixel 9 Pro to PC via the existing Cloudflare Worker + D1 relay, while upgrading the PC app from the monolithic Python/Tkinter widget to a cross-platform Kotlin / Compose Multiplatform Desktop app sharing core domain/math/sync code with Android.
- Included: Cloudflare Worker `/v1/events/snapshot` endpoint + D1 migration `0003_synced_events.sql`, `:shared` Kotlin JVM module extraction, Android `EventsSyncPublisher` + `EventsSyncWorker` + opt-in Settings toggle, Compose Desktop `:desktop` widget with 1:1 Meridian Observatory dial rendering, hover tooltips, right-click phantom hand inspector, tray icon, settings tabs, bedtime countdown, and local Python sleep-cache bridge.
- Excluded: Two-way PC → Android editing, live Cloudflare production deployment / secret rotation, ADB install on Pixel 9 Pro, deletion of legacy `python/` directory or analysis scripts.
- Acceptance criteria: All relay, `:shared`, `:app`, and `:desktop` automated tests and builds pass; `validate_handoffs.py` passes; primary `main` checkout remains untouched.

## Changes since branch creation

- `uncommitted`: Added `relay/migrations/0003_synced_events.sql`, `relay/src/events-sync.ts`, `relay/test/events-sync.test.ts`, and wired `/v1/events/snapshot` into `relay/src/index.ts`.
- `uncommitted`: Extracted 17 pure-Kotlin domain/math/health files plus `CalendarModels.kt` and `ClockSettingsModels.kt` into `:shared`, alongside `SyncedEventsModels.kt`, `EventsRelayClient.kt`, and `ClockVisualStyle.kt`.
- `uncommitted`: Updated `CalendarManager` and `SharedCalendarFeed` to expose raw timed calendar events; added `EventsSyncPublisher` + `EventsSyncWorker` (default OFF for multi-phone safety, 2s debounce, SHA-256 content-hash dedup, WorkManager retry) and **PC Event Sync** controls in `MainActivity.kt`.
- `uncommitted`: Added `:desktop` Compose Multiplatform 1.10.0 app (`Main.kt`, `DesktopClockCanvas.kt`, `DesktopEventsSyncManager.kt`, `DesktopConfigStore.kt`, `DesktopHealthManager.kt`, `DesktopHitTesting.kt`, `DesktopSettingsWindow.kt`, `BedtimeCountdownWindow.kt`, `DesktopEventsSyncTest.kt`) and updated `README.md`.

## Current status

- Working tree: dirty with verified implementation changes (awaiting owner review/authorization to commit, push, deploy relay, and install APK on Pixel 9 Pro).
- Base relationship: branched from local `main` at `6cf5371`.
- Validation: `relay` (`npm run check`, `npm test` 24/24, `npm run dry-run`), `:shared:test` (3/3), `:app:testDebugUnitTest` (167/167), `:app:assembleDebug`, `:desktop:compileKotlin`, and `:desktop:test` (3/3) all passed. `validate_handoffs.py --quiet` reported zero errors in the new handoff files and only a pre-existing `AGENTS.md` length violation from local `main` (already resolved on `origin/main`).
- Risks/blockers: Live relay requires one-time `wrangler d1 migrations apply clock-sleep-relay --remote`, `wrangler secret put EVENTS_SYNC_TOKEN`, `npm run deploy`, and adding `EVENTS_SYNC_TOKEN` to `local.properties`.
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
