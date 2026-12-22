# Agent rules: 24-hr_clock_widget

The global agent defaults apply. These are the rules specific to this repo.

## Launcher icon

Preserve the Meridian Observatory launcher icon, including its adaptive, themed, round, and legacy resources. Change it only when Brian explicitly requests a launcher icon change. Clock-face artwork requests apply to the renderer.

## Gradle

Run Gradle from the repo root; the app module is `:app`.

- Batch edits, then run the narrowest check first: one unit test (`.\gradlew.bat :app:testDebugUnitTest --tests '<Class>'`) before `assembleRelease`.
- If the Kotlin incremental cache reports errors in files you did not touch, run `.\gradlew.bat :app:clean` once. Do not retry the same compile.

## ADB

- Run `adb devices -l` right before installing; wireless device addresses change.
- Do not run `uiautomator dump` while accessibility services must stay up. Use `adb exec-out screencap -p` and `adb shell dumpsys accessibility` instead.
