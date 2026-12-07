# Touch Lock

[![Download Touch Lock](https://img.shields.io/badge/Download-Touch%20Lock-2ea44f?style=for-the-badge&logo=android)](https://github.com/okkysatria/TouchLock/releases/latest/download/TouchLock.apk)

Touch Lock is a lightweight native Android application that temporarily locks touchscreen input using a full-screen transparent overlay while keeping apps, maps, and video playback fully visible. It provides a draggable floating button, multiple unlock mechanisms (tap, hold, triple tap, hardware volume keys, and device shake), persistent notification controls, multilingual support, and integrated theme settings. User configurations are saved locally via `SharedPreferences`.

## Screenshots

| Main — Ready                                                                           | Floating Control — Start                                                                | Floating Control — Stop                                                                 | Settings                                                                                |
|:---------------------------------------------------------------------------------------|:----------------------------------------------------------------------------------------|:----------------------------------------------------------------------------------------|:----------------------------------------------------------------------------------------|
| <img src="docs/screenshots/main-ready.jpg" width="200" alt="Main screen ready state">   | <img src="docs/screenshots/overlay-start.jpg" width="200" alt="Floating start button">   | <img src="docs/screenshots/overlay-stop.jpg" width="200" alt="Floating stop button">    | <img src="docs/screenshots/settings.jpg" width="200" alt="Settings screen">            |

## Features

### Touch blocking and floating overlay

- Display a persistent, smooth, draggable pill button (`TYPE_APPLICATION_OVERLAY`) that stays at a fixed size and consistent coordinates across states.
- Block all touch interactions across the entire display using an edge-to-edge transparent touch blocker with display cutout and system bar coverage.
- Keep underlying applications like navigation maps, video players, and delivery dashboards visible without accidental touches.
- Cleanly terminate and dismiss all overlay views and notifications whenever the app is cleared from Recent Apps or Task Manager.

### Unlock methods

- **Tap Floating Button**: Instant one-tap unlocking.
- **Hold Floating Button**: Requires holding the button for 1 second to prevent accidental dismissal.
- **Triple Tap Screen**: Tap anywhere on the screen three times within 1 second to unlock.
- **Physical Volume Keys**: Use Volume Up or Volume Down keys as hardware triggers to unlock.
- **Shake Device**: Shake the phone three times (accelerometer-based) to unlock.

### Settings and appearance

- Dedicated settings screen accessible via the header gear icon.
- **Multilingual Support**: Switch seamlessly between **Bahasa Indonesia** (default) and **English**.
- **Theme Selection**: Choose between **System**, **Light**, and **Dark** modes with modern Royal Blue and Slate styling.
- **Clean UI**: Streamlined interface without cluttered subtitle text underneath menus.
- Real-time status indicators for system permissions (`SYSTEM_ALERT_WINDOW` and `POST_NOTIFICATIONS`).

### Privacy and accessibility

- The Accessibility Service (`VolumeKeyService`) requests key filtering solely for volume key detection and back button interception while locked.
- Window content inspection is strictly disabled (`canRetrieveWindowContent="false"`).
- No internet access permission required; zero user data collection or telemetry.

## Architecture and system behavior

- **MainActivity**: Clean, focused interface for toggling the service and configuring primary and secondary unlock methods.
- **SettingsActivity**: Standalone settings screen for theme, language, and permission management.
- **LockService**: A foreground service declared as `specialUse` (compliant with Android 14 and Android 15 foreground service policies). Manages the floating control pill and full-screen transparent touch blocker.
- **VolumeKeyService**: An `AccessibilityService` that filters hardware key events (`FLAG_REQUEST_FILTER_KEY_EVENTS`). Key filtering is active only while the screen is locked and shuts down immediately when unlocked.
- **LangPrefs & ThemePrefs**: Persistent preferences for app language and theme configuration.
- **Palette & UiKit**: Centralized color palette tokens and programmatic UI builders.

## Project structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/example/touchlock/
│   ├── LangPrefs.kt               Dynamic locale switcher (Bahasa Indonesia & English)
│   ├── LockService.kt             Foreground service, touch blocker overlay, and floating pill control
│   ├── MainActivity.kt            Main entry point, service controls, and unlock preferences
│   ├── Palette.kt                 Color palette tokens (Royal Blue, Slate Light & Dark)
│   ├── Prefs.kt                   Shared preferences manager for unlock modes and floating button positions
│   ├── SettingsActivity.kt        Dedicated settings screen for theme, language, and permissions
│   ├── ThemePrefs.kt              Persistent theme preferences (System, Light, Dark)
│   ├── Ui.kt                      Programmatic UI Kit, system bars, insets, and custom ToggleView
│   └── VolumeKeyService.kt        Accessibility service for volume and back key filtering
└── res/
    ├── drawable/
    │   ├── ic_arrow_back.xml      Vector back navigation arrow
    │   ├── ic_settings.xml        Vector settings gear icon
    │   └── ic_touch_lock.xml      Vector app shield and lock icon
    ├── mipmap/
    │   └── ic_launcher.xml        Adaptive launcher icon
    ├── values/
    │   ├── colors.xml             Core brand color palette
    │   └── strings.xml            English UI strings and localization
    ├── values-in/
    │   └── strings.xml            Indonesian UI strings and localization
    └── xml/
        └── accessibility_service.xml Accessibility service configuration metadata
```

## Technology and requirements

- Kotlin 2.3.21, Android Gradle Plugin 8.7.3, and Gradle Wrapper 9.6.0
- Native Android Views with programmatic layout construction (zero external UI dependencies for minimal APK footprint and instant startup)
- Android SDK Platform 35; minimum Android version API 26 (Android 8.0 Oreo)
- JDK 17 / JDK 21+ compatibility
- Foreground Service Type `specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` declaration for Android 14+ compatibility

## Build and installation

Build a debug APK:

```bash
./gradlew assembleDebug
```

On Windows, run:

```powershell
.\gradlew.bat assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/TouchLock.apk`.

Install directly onto a connected device via adb:

```bash
adb install -r app/build/outputs/apk/debug/TouchLock-debug.apk
```
