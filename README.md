# License Plate Game

Android app for kids to collect license plates during car trips.

## Screenshots

<table>
  <tr>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/start.png" alt="Start screen: Who is in the car?"><br><b>Start screen</b><br>Who is in the car?</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/players.png" alt="Leaderboard: Players ranked by points"><br><b>Leaderboard</b><br>Players ranked by points</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/input.png" alt="Entry: Type the code"><br><b>Entry</b><br>Type the code</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/scan.png" alt="Scanning: Or read it with the camera"><br><b>Scanning</b><br>Or read it with the camera</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/result.png" alt="Result: Origin, map and points"><br><b>Result</b><br>Origin, map and points</td>
  </tr>
  <tr>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/album.png" alt="Sticker album: All finds, newest first"><br><b>Sticker album</b><br>All finds, newest first</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/album-state.png" alt="Federal state: One page and map per state"><br><b>Federal state</b><br>One page and map per state</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/map.png" alt="Map of Germany: Progress per district"><br><b>Map of Germany</b><br>Progress per district</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/settings.png" alt="Settings: Vibration, confetti, look"><br><b>Settings</b><br>Vibration, confetti, look</td>
    <td align="center" valign="top" width="20%"><img src="docs/screenshots/night.png" alt="Night mode: Tap the sun or the moon"><br><b>Night mode</b><br>Tap the sun or the moon</td>
  </tr>
</table>

The players are made up, and the car on the scanning picture is a drawing held in front of the emulator's camera.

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
- Settings behind the inspection sticker on the player list: vibration, confetti, day, night or automatic look, and deleting all progress
- Standings: a motorway sign with all players ranked by points
- Plate entry with the device's native system keyboard
- Or scan the plate with the camera: the code is read on the device (offline, no image is saved or sent) and only
  filled in, the player checks it and submits it. If it is not certain, nothing is filled in; typing always works.
- After capture: city on a town sign, a map with the place of origin, points and Wikipedia button; confetti for plates worth 15 points or more
- "Rückgängig" on the result of a new find takes it back with its points, so that a wrong code can be corrected
- Sticker album: all 736 codes, one page per federal state, with who found which plate and when
- "Entfernen" on a found plate in the album strikes the find and takes its points back from whoever found it
- Map of Germany in the album: progress per district or who found what in the colors of the players; pinch to
  zoom, tap a district to see its plates; every federal state page has its own map
- Facts per found plate: vehicles carrying the code, inhabitants and area
- Offline-capable (data in Assets + Room database)

## Tech Stack

- Kotlin + Jetpack Compose (Material3)
- Room Database (offline-first)
- CameraX and ML Kit text recognition with the bundled Latin model for scanning; camera permission is asked
  only when scanning. The usage statistics of ML Kit are switched off in the manifest and the app has no
  internet permission; check both again after updating ML Kit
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
│   │   ├── assets/kennzeichen.csv      # KBA Data and points per code
│   │   ├── assets/karte.txt            # Map of the districts as triangles
│   │   ├── assets/statistik.csv        # Facts per code
```

## Build

Requirements: JDK 17 and an Android SDK (set `ANDROID_HOME` or create
`license-plate-app/local.properties` with `sdk.dir=/path/to/android-sdk`).

```bash
cd license-plate-app
sh gradlew assembleDebug        # or ./gradlew if the file is executable
```

The APK is written to `license-plate-app/app/build/outputs/apk/debug/app-debug.apk`.
It runs on phones with ARM processors; for an x86_64 emulator add `-PemulatorAbi` to the command.

On the first start the app copies the 736 license plate codes from
`assets/kennzeichen.csv` into the Room database. The launcher icons are checked
in; to regenerate them run:

```bash
python3 tools/generate_icons.py   # requires Pillow
```

## Data sources

The points in `assets/kennzeichen.csv` (column `Punkte`) are calculated by `tools/punkte_build/build_punkte.py` from:

- Datenquelle: Kraftfahrt-Bundesamt, [Bestand nach Zulassungsbezirken (FZ 1)](https://www.kba.de/DE/Statistik/Produktkatalog/produkte/Fahrzeuge/fz1_b_uebersicht.html),
  1 January 2026, retrieved 25 December 2026; [Datenlizenz by-2-0](https://www.govdata.de/dl-de/by-2-0); eigene Berechnung (data changed)
- Vehicles per re-introduced code: [Heimatkennzeichen study](https://cdn.hs-heilbronn.de/03c1c8ceb0cbc5fb/4eec83ae2606/Heimatkennzeichen_Studie_Aug2026.pdf),
  Hochschule Heilbronn, August 2026, based on KBA data

Counts of current codes are estimates (district total minus re-introduced codes). Points for special
codes and for MU, MUC and WBG are set by hand.

The map in `assets/karte.txt` is made by `tools/karte_build/`, the facts in `assets/statistik.csv` by
`tools/statistik_build/build_statistik.py`. Besides the two sources above they use:

- Regions of the codes: © Bundesamt für Kartographie und Geodäsie 2026, KFZ250, Datenquellen: Kraftfahrt-Bundesamt,
  Flensburg; [Datenlizenz by-2-0](https://www.govdata.de/dl-de/by-2-0); borders simplified, mountains invented
- Inhabitants and area of the districts: © BKG 2026, VG250-EW,
  [data sources](https://sg.geodatenzentrum.de/web_public/gdz/datenquellen/datenquellen_vg_nuts.pdf); same licence

Vehicle numbers of current codes are rounded estimates and marked with "rund" in the app.

## Font

[D-DIN](https://github.com/amcchord/datto-d-din) by Datto Inc., licensed under the SIL Open Font License 1.1
(text in `app/src/main/assets/licenses/`).

## License

This project is licensed under the [MIT License](LICENSE) – see the [LICENSE](LICENSE) file for details.