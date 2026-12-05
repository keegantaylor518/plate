# Plate

Calories and macros for the Light Phone III, typed in or scanned.

Plate is a Light SDK tool. There's no food search and no account. You scan a package's barcode or type numbers on a dial-pad, and anything you eat often gets saved by name, so after the first week logging a meal is two taps.

It's the companion to [Beam](https://github.com/keegantaylor518/beam), which shows what your wearable recorded. Plate covers the half your watch can't measure: what you ate.

## What it does

- **Day page.** Calories eaten as the big number, then how many are left against your goal, then protein. Carbs and fat show up too if you turn them on. The day's entries are listed underneath. The arrows or a swipe move between days.
- **Add.** Your saved foods, most-used first. Tap one, adjust servings in halves, then LOG. **Quick add** opens the number pad for one-off meals. Tap the star there to keep the numbers as a saved food.
- **Scan.** The camera button on Add reads UPC/EAN barcodes. A new product is looked up on [Open Food Facts](https://openfoodfacts.org) and opens the number pad filled in with its per-serving numbers (or per 100 g when no serving is listed), so you can check them against the label before logging. It's then saved with its barcode, so scanning it again is instant and needs no connection. Not found or offline: type the label in once and it's kept with the barcode.
- **Number pad.** Calories, then → to protein (then carbs and fat). The first digit typed replaces the old value, so a correction is one or two taps.
- **Week.** Monday to Sunday, with the daily average counted only over the days you logged, so a day you forgot doesn't drag the average down. Tap a day to open it.
- **Settings.** Calorie and protein goals, and carbs and fat on or off with their goals. Also your saved foods and an About page.
- **Entries keep their own numbers.** Editing a saved food changes the next log, not your history.

Defaults are calories and protein because those are the two numbers that matter for most goals (a bulk, a cut, maintenance). Carbs and fat are one switch away and stay off the pad until you want them.

## Your data

Everything is plain JSON in the tool's shared folder:

```
log/2026-12-05.json    one file per day you logged
data/foods.json        saved foods
data/settings.json     goals and options
```

- **Tool Manager:** browse or replace those files, or run **Export CSV** to download every entry as a spreadsheet (date, time, name, servings, kcal, protein, carbs, fat).
- **Backups:** both folders are marked backup-able. Turn Plate on in Settings > Backups > Sources on the phone.
- **Permissions:** camera (scanning) and internet (barcode lookups). The only thing that leaves the phone is the barcode number of a product you haven't saved yet, sent to Open Food Facts. Logs, foods and goals never do.

If a file can't be read (say, a bad hand edit), Plate sets it aside as `*.unreadable-<time>` instead of overwriting it.

## Build

This repo is a trimmed fork of [light-sdk](https://github.com/lightphone/light-sdk). The tool lives in `tool/`; the rest is the SDK it builds against.

1. Open the repo in Android Studio (JDK 17).
2. Run `./gradlew :tool:assembleDebug`. The APK lands in `tool/build/outputs/apk/debug/`.
3. Install with `adb install`, or the Tool Manager (Developer → Upload Tools), or `./gradlew :tool:uploadTool -Pdevice.ip=<phone ip> -Pdevice.token=<key>`.

For the LightOS emulator, swap `serverPackage` in `tool/lighttool.toml` and build with `-DlightSdk.allowAltServerPackage=true` (see `docs/system_app`).

Tests for the data layer: `./gradlew :tool:testDebugUnitTest`.

## Submitting to Light

Plate only uses SDK APIs, so it can go through Light's build server and into the Tool Library. Light's [submission steps](README_SDK.md#submitting-your-tool) cover it. The build server reads `gradle.properties`, `tool/lighttool.toml`, `tool/build.gradle.kts` and `tool/src/main/`.

## License

MIT (see `LICENSE`). The Light SDK it builds on is MIT too (`LICENSE-light-sdk`).
