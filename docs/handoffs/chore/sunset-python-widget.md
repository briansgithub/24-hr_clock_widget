# Branch: `chore/sunset-python-widget`

## Identity

- Tip: uncommitted working tree from `c5b9ec5` (tag `legacy-python-widget-final`)
- Parent/base: `main` at `c5b9ec5`
- Upstream: none (local worktree branch)
- Role: chore
- Worktree: `C:\Users\user1\Desktop\Projects\_worktrees\24-hr_clock_widget\chore-sunset-python-widget`
- Owned paths: `python/legacy_widget/`, `python/README.md`, `python/export_energy_model.py`, `README.md`, `settings.gradle.kts`, `desktop/src/main/kotlin/com/example/a24_hr_clock/desktop/{DesktopConfigStore,DesktopHealthManager,DesktopSettingsWindow,Main}.kt`, and this branch's handoff/index records.
- History: [sunset-python-widget.history.md](sunset-python-widget.history.md)
- Last verified: `2026-12-23`

## Goal and scope

- Goal: Archive the legacy Python/Tkinter desktop widget (`clock_widget.py` and GUI-only companions) under `python/legacy_widget/`, fix `export_energy_model.py`'s stale `:shared` output path, remove hardcoded `python/*.json` fallback probes from `:desktop`, and cut over `machine1` shortcuts + `system-scripts/scripts.json` to `24-Hour Clock.exe`.
- Included: `legacy-python-widget-final` annotated tag at `c5b9ec5`, `git mv` of 5 legacy GUI files into `python/legacy_widget/`, doc updates (`README.md`, `python/README.md`, `python/legacy_widget/README.md`, `settings.gradle.kts`), `export_energy_model.py` target fix, `:desktop` `pythonHealthStatePath` → `sleepCachePath` cleanup.
- Excluded: Deleting offline circadian research/model-fitting scripts in `python/`, touching gitignored secrets/caches, direct PC Fitbit/Google Health OAuth wiring on `:desktop` (future optional follow-up), pushing/merging to `main`.
- Acceptance criteria: Python compileall + `test_debt_logic.py` + `export_energy_model.py --check` pass, `:shared:test :desktop:test :desktop:createDistributable` pass, `validate_handoffs.py --quiet` passes, `24-Hour Clock.exe` deployed to BigBoy and `machine1`, `machine1` Startup/Taskbar/Start Menu shortcuts renamed and repointed to `24-Hour Clock.exe`.

## Changes since branch creation

- Tagged `c5b9ec5` as `legacy-python-widget-final` (local annotated tag).
- Moved `clock_widget.py`, `google_calendar_client.py`, `google_calendar_integration.txt`, `test_celestial_rendering.py`, and `test_drag_coalescing.py` into `python/legacy_widget/` with `git mv`.
- Added `python/legacy_widget/README.md`; updated `python/README.md`, `README.md`, and `settings.gradle.kts`.
- Fixed `python/export_energy_model.py` default output path from `android/app/src/main/java/...` to `shared/src/main/kotlin/.../GeneratedEnergyModel.kt`.
- Renamed `pythonHealthStatePath` → `sleepCachePath` and removed hardcoded `python/health_state.json` / `python/fitbit_sleep_logs.json` fallback lookups in `:desktop`.

## Current status

- Working tree: changes staged/uncommitted pending owner review to commit and merge.
- Base relationship: branched from `main` at `c5b9ec5`.
- Validation: `compileall`, `test_debt_logic.py`, `export_energy_model.py --check` passed; full Gradle build/test in progress. Host `C:\Python314` lacks `pandas`/`requests`, and gitignored `personal_energy_fit.json` is not copied into the worktree.
- Risks/blockers: none.
- Stashes: none.

## Next actions

1. Owner review and authorization to commit, merge `chore/sunset-python-widget` into `main`, and push branch + `legacy-python-widget-final` tag.
2. Optional follow-up: wire direct Fitbit/Google Health OAuth into `:desktop` using `:shared`'s existing clients if phone-free PC sync is ever desired.

## Merge and cleanup

- PR base: `main`
- Readiness: pending Gradle verification & deployment
- Required predecessor: none
- Primary checkout: `C:\Users\user1\Desktop\Projects\24-hr_clock_widget`
- After merge: verify reachability from `origin/main`, archive handoff/history, remove worktree, and delete branch after authorization.
