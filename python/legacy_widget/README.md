# Archived Legacy Python/Tkinter Desktop Widget

This directory holds the retired Python/Tkinter desktop widget (`clock_widget.py`) and its GUI-only calendar integration and unit tests.

- **Replacement:** The cross-platform Kotlin / Compose Multiplatform desktop widget in [`:desktop`](../../desktop/) (`24-Hour Clock.exe`), which shares math, rendering constants, and Pixel 9 Pro event/sleep sync with Android via [`:shared`](../../shared/).
- **Status:** Read-only archive. Do not add features or fixes here.
- **Historical snapshot:** To run these scripts with their original relative module layout, check out Git tag `legacy-python-widget-final` (the last commit to touch `clock_widget.py` was `6cf5371`).
- **Still active in `python/`:** Offline circadian model-fitting, energy research, and health-integration utilities (`energy_logic.py`, `energy_models.py`, `fit_*.py`, `analyze_energy_fit.py`, `export_energy_model.py`, etc.) and their tests remain in `python/`.
