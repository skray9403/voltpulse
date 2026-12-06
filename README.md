# VoltPulse

Native Kotlin + Jetpack Compose battery diagnostics, health, charging telemetry, usage analytics, and alarm app built strictly on **Material 3 Expressive (`material3:1.5.0`)** with `MotionScheme.expressive()` spring physics across every interaction and transition.

## Features (Battery Guru 1:1 Parity)
- **Live Telemetry Monitor**: Real-time electric current (`mA`), power (`W`), voltage (`mV`), temperature (`°C`/`°F`), charger type, speed label, time-to-full / remaining estimates, interactive touch-scrubbing 24h charts, floating live pill overlay, and ambient charging clock screen.
- **Battery Health & Capacity**: Design vs. estimated capacity (`mAh`), confidence tiers (`Learning` → `Approximate` → `Estimated` → `Verified`), Android 14+ system cycle count with session-calculated fallback, wear per cycle, unplug charge summary with 0–100 charge score, and Dual-Cell Battery mode.
- **Usage, Sleep & Wakelocks**: Screen-On / Screen-Off / Deep Sleep metrics, overnight drain tracking, per-app foreground consumption (`UsageStatsManager`), and optional ADB/Shizuku wakelock attribution (`dumpsys batterystats`).
- **Session History & Exports**: Unlimited local SQLite history of charging/discharging sessions with expandable detail cards, PDF diagnostic report, CSV export, and JSON backup.
- **Alarms & Controls**: Charge limit alarm (default 80%), full charge, low battery, high/low temperature alerts, quiet hours, persistent live status-bar notification, and floating overlay toggle.

## Optional Wakelocks Permission (ADB / Shizuku)
```bash
adb shell pm grant com.skray9403.voltpulse android.permission.DUMP
```

## Build & CI
Push to `main` on GitHub to automatically run `./gradlew testDebugUnitTest assembleDebug` and publish `VoltPulse-debug.apk` under the `ci-latest` GitHub Release.
