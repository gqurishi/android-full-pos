# OrderWeb Lite

Offline-first Android POS for small cafés and takeaways (Kotlin, Jetpack Compose).

## What's built
- **PIN login**: 4-digit PIN; the fourth digit signs in. **Clock In / Out** then a PIN records a clock in or out.
- **Roles**: basic users get the cashier home (Eat-in / Takeaway); admins get the 12-tile admin home. Lock logs out fully.
- **Menu editor** (admin): categories (colour, order, hide) and items (price, VAT, allergens, sold out, options such as milk and size).
- **Staff** (admin): add staff, role and PIN; see who is clocked in. At least one active admin is always kept.
- **Order history** (everyone): find orders by number, filter by day and type, see the receipt and reprint it (Android print service for now). Test builds add sample orders.
- **Printers** (admin): ESC/POS thermal printers such as Xprinter over Ethernet (raw TCP, port 9100, network search) or USB (Android USB host). 80 or 58 mm paper, test print, cash drawer kick, default printer. Reprints print here; with no printer they fall back to Android printing.
- **Settings > Business profile** (admin): logo, name, contact details, address. Name and logo show on the PIN screen and top bar.
- Everything is stored on the device (Room). First launch adds a sample café menu.
  A new install has one admin, PIN `1111`, who adds the other staff in Staff (change that PIN there). PINs are stored hashed.

## Build
```
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest       # unit tests
./gradlew recordRoborazziDebug    # screenshots -> app/build/outputs/roborazzi
```
Requires JDK 17+ and the Android SDK (compileSdk 37.2).
