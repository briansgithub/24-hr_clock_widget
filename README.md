# 24-Hour Clock Hub

A monorepo containing a 24-hour analog clock implemented as an **Android Live Wallpaper** (`:app`) and a **Compose Multiplatform Desktop Widget** (`:desktop`), sharing core domain logic, math, visual style, and relay sync via `:shared`. Both versions feature deep Fitbit/Google Health integration and a research-backed "Two-Process Model of Alertness" to visualize your circadian rhythm and energy levels.

## Overview: Streamlined Features & Energy Updates (2024)

The project has been unified to use the latest sleep research and high-precision algorithms across both platforms.

-   **Research-Standard Model**: Updated the Two-Process model constants to 2024 performance standards ($\tau_{wake}$ = 23.0h, $\tau_{sleep}$ = 4.0h) for a more resilient and accurate energy curve.
-   **Precision Bathyphase**: Implemented a **Parabolic Vertex Fit** for heart rate nadir detection, providing sub-hour accuracy for circadian anchoring.
-   **Dynamic Acrophase**: Both apps now scan your personalized curve to identify and display your true peak alertness point (Acrophase).
-   **Unified Efficiency**: Standardized "Average of Ratios" logic for sleep efficiency. Naps are now strictly used for debt reduction only, ensuring your baseline sleep need remains stable.
-   **Visual Synchronization**: Identical visual indicators (inward triangles) for key circadian events are now present on both the Android wallpaper and Python widget.

## Repository Structure

-   **/shared**: Shared pure-Kotlin JVM module containing circadian math, calendar windowing, planned tasks, visual palette constants, health API clients, and the Cloudflare relay sync client.
-   **/android**: The Android application & Live Wallpaper project (Kotlin/Compose).
-   **/desktop**: Cross-platform Compose Multiplatform Desktop widget (Windows, macOS, Linux) synchronized with Android's calendar events and planned tasks.
-   **/relay**: Cloudflare Worker + D1 free-tier relay handling silent sleep invalidations and single-user event/task snapshot sync.
-   **/python**: Offline circadian model-fitting, energy research, and analysis scripts (with the retired Tkinter desktop widget archived in `python/legacy_widget/`).

---

## Getting Started: Secret Configuration

To protect privacy and API keys, this project uses modular configuration files that are ignored by version control. You **must** create these files locally to enable health and calendar integrations.

### 1. Fitbit Integration (Required for both)
You need to register a "Personal" application on [dev.fitbit.com](https://dev.fitbit.com) to access your heart rate and sleep data.

-   **Android Setup**:
    1.  Open `local.properties` at the project root (see `local.properties.example`).
    2.  Add your credentials:
        ```properties
        FITBIT_CLIENT_ID=your_id
        FITBIT_CLIENT_SECRET=your_secret
        ```
-   **Python Setup**:
    1.  Create `python/fitbit_config.json` (see `python/fitbit_config.json.example`).
    2.  Add your credentials:
        ```json
        {
          "FITBIT_CLIENT_ID": "your_id",
          "FITBIT_CLIENT_SECRET": "your_secret"
        }
        ```

### 2. Google Calendar Integration (Optional for Widget)
-   Create a "Desktop Application" client ID in the [Google Cloud Console](https://console.cloud.google.com/).
-   Download the JSON and save it as `python/credentials.json` (see `python/credentials.json.example`).

### 3. Pixel 9 Pro → Desktop Event & Task Sync (Optional)
-   Deploy the Cloudflare Worker in `relay/` (free tier):
    1.  Apply D1 migrations: `npx wrangler d1 migrations apply clock-sleep-relay --remote`
    2.  Generate a random token and store it as a Worker secret: `npx wrangler secret put EVENTS_SYNC_TOKEN`
    3.  Deploy: `npm run deploy`
-   Add `SLEEP_RELAY_URL` and `EVENTS_SYNC_TOKEN` to `local.properties` and rebuild the Android app.
-   On your Pixel 9 Pro, open **Settings → Display → PC Event Sync** and enable **Sync calendar & tasks to PC**.

---

## Local Setup

### Android App
1.  Open the root folder in Android Studio.
2.  Ensure your `local.properties` is populated (as shown above).
3.  Build and deploy to your device.

### Compose Desktop Widget (Windows / macOS / Linux)
1.  Ensure JDK 17 is configured (`JAVA_HOME`).
2.  Run the desktop widget: `./gradlew :desktop:run` (Windows: `.\gradlew.bat :desktop:run`).
3.  Open **Settings → Sync** (or seed automatically from `local.properties`) and enter your Relay URL + `EVENTS_SYNC_TOKEN`.
4.  To build a native installer: `./gradlew :desktop:packageExe` (or `:desktop:packageDmg` / `:desktop:packageDeb`).

### Offline Research Scripts & Archived Python Widget
-   The legacy Python/Tkinter desktop widget (`clock_widget.py`) is **archived** under [`python/legacy_widget/`](python/legacy_widget/README.md) (check out Git tag `legacy-python-widget-final` to run it against its original layout).
-   To run offline energy-model fitting or analysis scripts, navigate to `python/`, install dependencies with `pip install -r requirements.txt`, and check exported constants with `python export_energy_model.py --check`.

---

## Documentation
For detailed information on the math and features of each component, see:
-   [Android Documentation](android/README.md)
-   [Python Documentation](python/README.md)
-   [Energy Logic & Math](python/ENERGY_LOGIC_README.md)
