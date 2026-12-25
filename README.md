# License Plate Game

Android app for kids to collect license plates during car trips.

## Concept

- **Goal**: Capture as many license plates as possible
- **Points**: Based on how many vehicles carry the code (rarity = more points)
  - Normal: 1–10 points per license plate
  - Very rare codes: 15 points (under 2,500 vehicles) or 25 points (under 1,000 vehicles)
  - Codes with a special meaning: NATO (X) 50, federal government (BD) and BYL, HEL, LSN, NL 30,
    federal waterways (BW) 25, Bundeswehr (Y), THW and federal police (BP) 20, other state codes 15
  - Special case **BÜS** (Büsingen am Hochrhein): 100 points
- **Duplicates**: Detected but not penalized – notice: *"Name captured XX at HH:MM already"*
- **Multiple kids**: Play together in one session ("one car")

## Features

- Enter player names (1–6 kids/players)
- Every screen is made of German road signs; day and night mode, switched by tapping the sun or the moon
- Standings: a motorway sign with all players ranked by points
- Plate entry with the device's native system keyboard
- After capture: city on a town sign, points and Wikipedia button; confetti for plates worth 15 points or more
- Sticker album: all 736 codes, one page per federal state, with who found which plate and when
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
│   │   │   ├── component/              # Signs, plates, backgrounds, confetti
│   │   │   ├── theme/                  # Colors, type, shapes
│   │   │   ├── viewmodel/              # ViewModels
│   │   ├── assets/kennzeichen.csv      # KBA Data
│   │   ├── assets/punkte.csv           # Points per code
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

## Data sources

The points in `assets/punkte.csv` are calculated by `tools/punkte_build/build_punkte.py` from:

- Datenquelle: Kraftfahrt-Bundesamt, [Bestand nach Zulassungsbezirken (FZ 1)](https://www.kba.de/DE/Statistik/Produktkatalog/produkte/Fahrzeuge/fz1_b_uebersicht.html),
  1 January 2026, retrieved 25 December 2026; [Datenlizenz by-2-0](https://www.govdata.de/dl-de/by-2-0); eigene Berechnung (data changed)
- Vehicles per re-introduced code: [Heimatkennzeichen study](https://cdn.hs-heilbronn.de/03c1c8ceb0cbc5fb/4eec83ae2606/Heimatkennzeichen_Studie_Aug2026.pdf),
  Hochschule Heilbronn, August 2026, based on KBA data

Counts of current codes are estimates (district total minus re-introduced codes). Points for special
codes and for MU, MUC and WBG are set by hand.

## Font

[D-DIN](https://github.com/amcchord/datto-d-din) by Datto Inc., licensed under the SIL Open Font License 1.1
(text in `app/src/main/assets/licenses/`).

## License

This project is licensed under the [MIT License](LICENSE) – see the [LICENSE](LICENSE) file for details.