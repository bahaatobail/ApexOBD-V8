# ApexOBD Update Implementation Plan (Parts 1–6)

Comprehensive update for car head unit (Android 7.1.1, API 25, landscape 1024x600, 160 dpi).

## User Review Required

> [!IMPORTANT]
> - **Part 1**: Adding speed adjustment ("Match car speedometer (+5 km/h)") in Settings affecting live display speed (Home & HUD) converted before MPH, while raw OBD speed is preserved for trips/distance/fuel/logs.
> - **Part 3**: Auto-connecting on startup to the last successfully connected Bluetooth Classic adapter (or saved "OBDII" paired device), with background retry logic (3 attempts, 5s apart), single connection guard, and demo mode exclusion.
> - **Part 4**: Unified logging combining AppLogger, DiagHistoryStore, and OBD terminal logs into a single chronologically sorted log with APP, DIAG, OBD tags and trip summaries, supporting VIEW, SAVE (to `/sdcard/Download/ApexOBD/` and USB drives `/storage/udisk`, `/storage/udiskh`, `/storage/udisk3`), SHARE, and CLEAR with `WRITE_EXTERNAL_STORAGE` permission request.
> - **Part 5**: CockpitScreen landscape layout revamp using `BoxWithConstraints` to fit everything on one screen without scrolling (left 45% tachometer, right gauges/bars/tiles, fault warnings at top, demo-only driving modes).
> - **Part 6**: Landscape optimization across all other 12 screens (Garage, Diagnostics, Charts, Trips, Menu, Settings, Terminal, All Sensors, Battery Test, Custom PIDs, Fuel Economy, Maintenance) with 2-3 columns, tabs, pagination, and landscape @Preview annotations at 1024x600.

## Proposed Changes

### Part 1: Speed tick box
- **AppSettings & SettingsStore**: Add `matchCarSpeedometer: Boolean` (default `false`).
- **MainViewModel / Telemetry**: Expose adjusted speed (+5 km/h when enabled, except when 0), passing it to live displays and HUD while preserving raw speed for calculations.
- **SettingsScreen**: Add the toggle checkbox.

### Part 2: HUD
- **HudOverlay.kt**: Initialize `mirrored` state as `false` instead of `true`.

### Part 3: Auto-connect on startup
- **SettingsStore / ObdSessionManager**: Persist last connected Bluetooth Classic MAC address.
- **MainActivity / MainViewModel**: Trigger background auto-connection on app start (unless Demo Mode is active), respecting retry limits (3 times, 5s apart) and disconnection guards.

### Part 4: Unified log
- **UnifiedLogManager / Repository**: Merge AppLogger, DiagHistoryStore, and terminal logs.
- **SettingsScreen**: Add unified log viewer UI with VIEW, SAVE, SHARE, and CLEAR (prompting first, keeping trips).
- **AndroidManifest.xml**: Add `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion="28"`.

### Part 5: Home screen on one screen (CockpitScreen)
- **CockpitScreen.kt**: Use `BoxWithConstraints` for 1024x600 landscape layout (left 45% tachometer + speed, right temp/battery + boost + 6 gauges in 2x3 grid, top warning row for Dtc/faults, single-row edit/sensors buttons, demo-only driving modes).

### Part 6: All other screens without scrolling
- **All 12 Screen files**: Apply landscape 1024x600 layout rules (multi-column grids, tabs, paginated lists, min 48dp button height, text field visibility when keyboard open, landscape `@Preview` at width 1024 / height 600 dp).

## Verification Plan

### Automated Tests
- Run `app:testDebugUnitTest` to verify parser, calculators, and log/speed logic.
### Manual Verification
- Build debug APK (`app:assembleDebug`) and test on emulator / head unit.
