# Android app icon

The editable source for the Meridian Observatory launcher icon is `app_icon.svg`.

To regenerate the Android color assets:

```sh
python -m pip install Pillow resvg-py
python scripts/generate_app_icons.py
```

The generator renders separate adaptive background and foreground layers to preserve the SVG gradients. It also renders square and round PNGs for each Android density. Android supplies the adaptive mask, and the app provides a separate vector for themed launchers.

The Python widget uses the generated `app_icon.ico` (and `app_icon.png` fallback) for its application/taskbar icon, while keeping its dynamically drawn clock icon in the system tray.
