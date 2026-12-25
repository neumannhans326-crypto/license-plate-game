# License Plate Game

Android app for kids to collect license plates during car trips.

## Concept

- **Goal**: Capture as many license plates as possible
- **Points**: Based on German KBA statistics (rarity = more points)
  - Normal: 1–10 points per license plate
  - Special case **BÜS** (Büsingen am Hochrhein): 100 points
- **Duplicates**: Detected but not penalized – notice: *"Name captured XX at HH:MM already"*
- **Multiple kids**: Play together in one session ("one car")

## Features

- Enter player names (1–6 kids/players)
- Standby screen: buttons with names + current score
- Plate entry with the device's native system keyboard
- After capture: stats info + points + Wikipedia button
- Offline-capable (data in Assets + Room database)

## Tech Stack

- Kotlin + Jetpack Compose (Material3)
- Room Database (offline-first)
- CSV data in Assets folder (736 codes: 717 official German district codes and 19 special codes)
- Min SDK 24, Target SDK 34

## Project Structure

```
license-plate-app/
├── app/
│   ├── src/main/
│   │   ├── java/com/kennzeichen/app/
│   │   │   ├── data/database/          # Room Entities & DAOs
│   │   │   ├── data/repository/        # Business Logic & CSV Loader
│   │   │   ├── ui/
│   │   │   ├── screen/                 # Compose Screens
│   │   │   ├── component/              # UI Components
│   │   │   ├── viewmodel/              # ViewModels
│   │   ├── assets/kennzeichen.csv      # KBA Data
```

## Build

Requirements: JDK 17 and an Android SDK (set `ANDROID_HOME` or create
`license-plate-app/local.properties` with `sdk.dir=/path/to/android-sdk`).

```bash
cd license-plate-app
sh gradlew assembleDebug        # or ./gradlew if the file is executable
```

The APK is written to `license-plate-app/app/build/outputs/apk/debug/app-debug.apk`.

On the first start the app copies the 736 license plate codes from
`assets/kennzeichen.csv` into the Room database. The launcher icons are checked
in; to regenerate them run:

```bash
python3 tools/generate_icons.py   # requires Pillow
```

## License

This project is licensed under the [MIT License](LICENSE) – see the [LICENSE](LICENSE) file for details.