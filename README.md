# OrderWeb Lite

Offline-first Android POS for small cafés and takeaways (Kotlin, Jetpack Compose).

## Stage 1: staff PIN login
- 4-digit PIN pad; the fourth digit signs in automatically.
- **Clock In / Out** switches the pad to clock mode; the next PIN clocks that person in or out.
- Placeholder staff (no backend yet): Sarah `1234` (manager), Tom `1111`, Aisha `2580`.

## Build
```
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest       # unit tests
./gradlew recordRoborazziDebug    # screenshots -> app/build/outputs/roborazzi
```
Requires JDK 17+ and the Android SDK (compileSdk 37.2).
