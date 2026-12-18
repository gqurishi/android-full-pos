# OrderWeb Lite

Offline-first Android POS for small cafés and takeaways (Kotlin, Jetpack Compose).

## Stage 1: staff PIN login and home screens
- 4-digit PIN pad; the fourth digit signs in automatically.
- **Clock In / Out** switches the pad to clock mode; the next PIN clocks that person in or out.
- After the PIN, admins see the 12-tile admin home; basic users see the cashier home (Eat-in / Takeaway). Every other button opens a placeholder page; Lock returns to the PIN screen.
- Placeholder staff (no backend yet): Sarah `1234` (admin), Tom `1111` (basic), Aisha `2580` (basic).

## Build
```
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest       # unit tests
./gradlew recordRoborazziDebug    # screenshots -> app/build/outputs/roborazzi
```
Requires JDK 17+ and the Android SDK (compileSdk 37.2).
