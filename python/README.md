# Python Research & Model-Fitting Scripts (Legacy Widget Archived)

> **Deprecation notice:** The Python/Tkinter desktop widget (`clock_widget.py`) has been retired and replaced by the Compose Multiplatform desktop app in [`:desktop`](../desktop/) (`24-Hour Clock.exe`). The legacy GUI files (`clock_widget.py`, `google_calendar_client.py`, `google_calendar_integration.txt`, `test_celestial_rendering.py`, `test_drag_coalescing.py`) are archived read-only under [`legacy_widget/`](legacy_widget/README.md) (Git tag `legacy-python-widget-final`).
>
> The remaining modules in `python/` are offline circadian research, energy model-fitting, and health-integration utilities (including `export_energy_model.py`, which exports fitted constants to `:shared`).

## Legacy Desktop Widget Overview (Historical)

A collection of desktop widgets built with Python and Tkinter, featuring a unique 24-hour analog clock with deep Fitbit integration and circadian rhythm tracking.

## Features

### 24-Hour Analog Clock
- **Single-Hand Design**: A unique 24-hour hand that maps to the natural rotation of the day.
- **Dynamic Shading**: Automatically calculates and shades the night region (sunset to sunrise) using local coordinates.
- **Transparency Engine**: The widget becomes transparent when idle and solid on hover without rebuilding its native Windows frame.
- **Fast Settings**: Hover the clock and click the gear, or choose **Settings** from the tray, to toggle one prewarmed settings panel. It remains open while the pointer is over the clock or settings panel, then hides with the clock background; the adjacent X exits the widget. Sleep Log and Advanced Model are retained tabs rather than separate windows.
- **System Tray**: Runs in the background with a custom tray icon for window and settings management.

### Fitbit Integration & Sleep Tracking
- **Sleep Arc**: Visualizes your last night's sleep directly on the clock face. 
- **Bedtime Mode**: Toggle between "Time in Bed" (total window) vs "Actual Sleep Time" (minus wake-ups) to see how efficient your rest was.
- **Circadian Energy Curve**: A color-coded gradient (Cyan to Red) that visualizes your alertness throughout the day. Updated to 2024 research standards.
- **Weighted Sleep Debt**: Models the impact of your last 14 days of sleep with a 90% daily decay factor, making recent rest (and naps) more influential.
- **Bathyphase & Acrophase Indicators**: Displays inward-pointing triangles at your lowest heart rate (trough) and highest predicted energy (peak).
- **Normalization**: Switch between an absolute "Alertness" view and a normalized view that fills the clock face for better visibility.
- **Energy Percentage**: Displays the absolute energy value of the current curve (0-100%) at the tip of the clock hand.
    - **100%** represents the highest theoretical energy color/value; sleep debt and sleep duration reduce the displayed percentage directly.
    - **0%** represents the floor of the Two-Process model, typically reached during your circadian trough (3-5 AM) or under extreme sleep deprivation.
    - **Toggle Sensitivity**: The percentage respects the "Factor in Sleep Debt" and "Include Naps" toggles but remains absolute regardless of the "Normalize Energy" setting.
23: 
24: ### Google Calendar Integration
25: - **Schedule Overlay**: Fetches events from your "primary" Google Calendar and renders them as visual arcs.
26: - **Timed vs. All-Day**: Timed events (meetings, gym) and all-day events are shown in shades of **Dark Purple**.
27: - **Auto-Refresh**: Background syncing every hour and on startup ensures your schedule is always up-to-date.
28: - **Manual Control**: Dedicated "Calendar API Refresh" button for instant updates.

### Sleep Log Persistence & Inclusion Logic
The widget features a sophisticated system for managing and persisting your sleep data across runs:
- **15-Day History**: The sleep table maintains a rolling 15-day history (T-0 to T-14).
- **Persistent Exclusions**: If you uncheck a date in the sleep table, that choice is saved persistently to `sleep_settings.json` (Python) or **Jetpack DataStore** (Android). It will remain excluded across restarts.
- **Auto-Sync Logic (T-0)**: To ensure accuracy without manual effort:
    - **Initial Auto-Exclude**: On your first run of the day, if no sleep data is yet available on Fitbit, "Today" is automatically excluded to prevent a "0.0h sleep" penalty.
    - **Auto-Include**: Once you sync your Fitbit and the app detects today's sleep log, it automatically re-includes the date so your energy curve reflects your rest.
- **Manual Overrides ("Explicit Dates")**: If you manually check or uncheck a date, the app marks it as an "Explicit Date." From then on, the auto-sync logic is disabled for that specific day, giving you absolute control.
- **Weighted Debt Calculation**: Recalculates in real-time as you toggle dates. Included dates contribute to your weighted debt (0.9 daily decay), while excluded dates are skipped entirely.

## File Overview

### [legacy_widget/clock_widget.py](legacy_widget/clock_widget.py)
*(Archived)* The former main application script. Manages the Tkinter GUI, handles user interactions, and orchestrates background data updates from the Fitbit API.

### [energy_logic.py](energy_logic.py)
The core mathematical engine for the energy curve. It implements a **Two-Process Model of Alertness** (Borbély):
- **Process C (Circadian)**: Driven by your Fitbit-detected **Bathyphase** (lowest heart rate point) to accurately map your natural peaks and dips.
- **Process S (Homeostatic)**: Models sleep pressure build-up based on your actual sleep duration and accumulated debt.
- **Rendering**: Generates a smooth gradient path representing your predicted alertness.
- **Weighted Sleep Debt & Nap Logic**:
    - **Recency Bias**: Recent nights are significantly more impactful. A nap taken yesterday is ~4.3x more effective at reducing your debt penalty than a nap taken 14 days ago (90% daily decay).
    - **Nap Summing**: Multiple sleep sessions (naps) on the same date are grouped together to calculate the total daily rest against your personal goal.
    - **Dynamic Sensitivity**: Uses a high-sensitivity divisor (25.0) to ensure consistent deficits are visible while allowing for rapid recovery after a "catch-up" nap.

### [fitbit_client.py](fitbit_client.py)
A specialized client for the Fitbit Web API (OAuth 2.0).
- **Automated OAuth**: Handles browser-based authorization and token refresh.
- **Pragmatic Caching**: Uses a modular 3-file caching system to ensure instant startup performance:
  - `fitbit_summary.json`: Lightweight calculated values for UI rendering.
  - `fitbit_sleep_logs.json`: Raw logs for sleep debt calculation.
  - `fitbit_hr_intraday.json`: High-resolution heart rate data for bathyphase detection.
- **Smart Fallback**: Detects if today's sync is missing and provides a fallback to the most recent data without corrupting the permanent cache.
47: 
### [legacy_widget/google_calendar_client.py](legacy_widget/google_calendar_client.py)
*(Archived)* A client for the Google Calendar API (replaced by Android Calendar → Cloudflare Relay → `:desktop` sync).
50: - **OAuth 2.0 Flow**: Handles local server authentication and token management.
51: - **Time Normalization**: Converts ISO 8601 timestamps into 0-24 float hours for clock face rendering.
52: - **Event Filtering**: Supports both timed and all-day events.

## Advanced Sleep Model

The energy curve is powered by a research-backed **Two-Process Model of Alertness**. You can tune the parameters in the **Model** tab, enabled from **Advanced model tab** under Sleep settings.

### Model Parameters & Effects
- **Bedtime Goal**: Your target time spent in bed each night. 
    - *Effect*: Higher values increase your daily 'Sleep Need'. If your goal is 10h and your efficiency is 90%, your need is 9h. Increasing this makes your energy curve sink more when you sleep less than your goal.
- **Circadian Offset**: Number of hours after wake when your primary circadian alerting signal reaches its peak.
    - *Effect*: Default is **12.0h**. Increasing this shifts your "Evening Peak" later in the day.
- **Use Bathyphase HR**: Anchors the model to your actual physiological trough using a high-precision parabolic fit.
    - *Effect*: When enabled, the widget uses your sub-hour precise HR minimum to anchor your circadian peaks and dips.
- **Homeostatic Tau (Awake)**: The time constant for sleep pressure accumulation while awake.
    - *Effect*: Updated to **23.0h** (2024 Research Standard). Higher values mean sleep pressure builds up more slowly.
- **Homeostatic Tau (Sleep)**: The time constant for sleep pressure dissipation while asleep.
    - *Effect*: Updated to **4.0h** (2024 Research Standard). Represents the rate of recovery during sleep.
- **Sleep Inertia**: The duration of the "fog" or suppressed alertness immediately after waking.
    - *Effect*: Default is **1.5h**. Adjusts how long the energy curve remains near zero before beginning its morning ascent.
- **Debt Sensitivity**: A multiplier for the penalty applied by accumulated sleep debt over the last 14 days.
    - *Effect*: Default is **1.0**. Increasing this makes the visual impact of chronic sleep restriction much more severe.

*Note: You can use the **Reset** button in the Sleep Model window to restore its defaults.*

## Smart Sync & Caching
The application is designed to be highly responsive while minimizing API usage:

- **Instant Startup**: If the app has already found today's sleep record, it loads the UI instantly from `fitbit_summary.json` without any network calls.
- **Fast Toggles**: Changing "Include Naps" or "Factor in Sleep Debt" is instant. The app recalculates the math locally using cached 14-day sleep logs.
- **Polling (1-Hour Rule)**: If you haven't synced your Fitbit yet today, the app uses "Fallback" data (yesterday's wake-up) to show you a curve. It will then intelligently check Fitbit **every 1 hour** in the background until your real today's sleep appears.
- **Bathyphase Locking**: Once today's heart rate minimum (bathyphase) is found, it is cached for the rest of the day to save heart rate API quota.

### Intraday HR Cache (`fitbit_hr_intraday.json`)
The high-resolution heart rate cache is created only when specific conditions are met to avoid unnecessary data bloat and API rate-limiting:
- **Condition 1 (Today's Sleep):** The file is only generated when a "real" sleep record for the current calendar date is found. If the app is in "Fallback" mode (using yesterday's data), it will not create or update this file.
- **Condition 2 (Successful Fetch):** It requires a successful fetch from Fitbit's intraday heart rate API.
- **Condition 3 (App Type):** Your Fitbit Developer app **must** be set to `Personal` type on [dev.fitbit.com](https://dev.fitbit.com). `Server` or `Client` types are restricted from accessing intraday data for privacy reasons.

### API Call Conditions
| Condition | Action |
| :--- | :--- |
| First launch of the day | **API Call** (Sleep Range) |
| "Include Naps" toggled | **NO API CALL** (Uses Cache) |
| Today's sleep not yet found | **API Call every 1 hour** until found |
| Today's sleep already found | **NO API CALLS** for the rest of the day |
| Midnight passes | **API Call** (Reset for new day) |

### Real-World Example: Morning Sync
1. **1:00 AM (Before Sleep)**: You open the app. No record for "today" exists yet. The app uses yesterday's wake-up as **Fallback** data and caches it with `is_real_today: False`.
2. **2:00 AM - 9:00 AM**: You are asleep. The app remains closed or idle.
3. **10:00 AM (After Wake-up)**: You sync your Fitbit and open the app.
   - The app sees the cache is "Fallback" and > 1 hour old.
   - It performs a **fresh API fetch**, discovers your new 9:30 AM wake-up time, and calculates your bathyphase.
   - It saves the new data with `is_real_today: True` and creates the `fitbit_hr_intraday.json` cache.
4. **Rest of the Day**: Any further opens or toggle changes are **instant** and use **Zero API calls**.

## Setup & Requirements

### Dependencies
- Python 3.10+
- `Pillow` (PIL), `pystray`, `requests`
- `google-api-python-client`, `google-auth-oauthlib`, `google-auth-httplib2`
- Tkinter (standard with Python)

### Settings Interaction Diagnostics

The Python widget writes sparse settings/hover events to
`python/clock_widget_interaction.log`. Reproduce the problem with one cog click,
then inspect the final entries for `canvas_control_press`, `toggle_controls_*`,
`drag_end_*`, and `controls_hide_*`. Pointer polling is logged only when its
state changes, so the file should remain compact.

### Fitbit API Configuration
To use the heart rate features (Bathyphase), you must register your application on [dev.fitbit.com](https://dev.fitbit.com):
1.  **Application Type**: Set to `Personal`.
2.  **OAuth Scopes**: Ensure `sleep` and `heartrate` are enabled.
3.  **Redirect URI**: Set to `http://localhost:8080`.

**Credentials Setup**:
Create `python/fitbit_config.json` and add your `FITBIT_CLIENT_ID` and `FITBIT_CLIENT_SECRET`. See `fitbit_config.json.example` for the required format.

### Google Calendar API Configuration
To enable schedule visualization:
1.  Create a project in the [Google Cloud Console](https://console.cloud.google.com/).
2.  Enable the **Google Calendar API**.
3.  Configure the **OAuth Consent Screen** (add your email as a test user).
4.  Create **OAuth 2.0 Client ID** credentials (Desktop Application).
5.  Download the JSON and save it as `credentials.json` in the `python/` directory. See `credentials.json.example` for the required format.
6.  Run the app; the first launch will open a browser for one-time authorization.
