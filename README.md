# Plate

A calorie and macro tracker for the Light Phone III. Scan a barcode or type the numbers, and you're done.

**Status: release candidate (1.0.0-rc.1).** The features are done, the data layer is covered by unit tests, and it builds clean against the Light SDK's rules. It hasn't been run on the LightOS emulator or on Light Phone III hardware yet. See [Known limits](#known-limits).

Plate is built with the Light SDK and follows LightOS's own design: black and white, one big number per page, no feeds, no streaks, no ads. There's no account, and nothing about what you eat leaves the phone. Food you eat often gets saved by name, so after the first week, logging a meal takes two taps.

It's the companion to [Beam](https://github.com/keegantaylor518/beam), which shows what your wearable recorded. Plate covers the half your watch can't measure: what you ate.

## Features

**Day page**
- Calories eaten as the big number, how many are left against your goal, then protein. Carbs and fat show too if you track them.
- The day's entries are listed underneath. Tap one to change its servings, edit it or remove it.
- Arrows or a swipe move between days, so you can log a meal you forgot yesterday.

**Adding food**
- **Saved foods**, most-used first. Tap one, set servings in halves, then LOG.
- **Search** (top right) for a long list. Every word you type has to appear in the name, in any order: "whey oat" finds "Oats + whey".
- **Quick add** opens the number pad for one-off meals. Tap the star to also save it as a food.
- **Scan** reads UPC and EAN barcodes. A new product is looked up on [Open Food Facts](https://openfoodfacts.org) and opens a check-label screen filled in with calories, protein, carbs and fat per serving, so you can fix anything before logging. After that it's saved with its barcode: scanning it again skips the lookup and works offline. If the product isn't found or you're offline, type the label in once and it's kept with the barcode.
- **Scanned names are tidied up.** Plate uses the English name when Open Food Facts has one, drops package sizes like "32 oz" and "12 x 355 ml", and fixes ALL-CAPS names. You can still edit the name before logging.

**Number pad**
- Calories, then → to protein, then carbs and fat. The first digit you type replaces the old value, so a correction is one or two taps.

**Week page**
- Monday to Sunday. The daily average counts only days you logged, so a day you forgot doesn't drag it down.
- **Days on target:** a finished day counts when calories land within 10% of your goal and protein meets or beats its goal. The page says "3 of 4 days on target" and marks each day. Today doesn't count until it's over.

**Nutri-Score**
- Scanned products keep Open Food Facts' A–E Nutri-Score, shown as information on the food. It isn't a grade on your meals. Nutri-Score rates food per 100 g and ignores how much you ate, so peanut butter or olive oil can score D or E and still fit a bulk fine.

**Fiber, added sugar and sodium** (optional)
- Turn on in Settings. Scanned foods fill them in; anything typed in can leave them blank, which means "not known".
- The day page only mentions them when one needs attention: sodium or added sugar at 90% of its daily limit (2,300 mg, 50 g) or over, or fiber under the 28 g daily minimum once the day is mostly done. They're always shown on foods, entries and week averages.
- Plate tracks added sugar, the number the daily limit is about, so the sugar in milk and fruit doesn't set off a warning.

**Supplements** (optional)
- Set up your daily list in Settings, with a dose for each if you like. The day page shows "Supplements 2 of 3", tap to check them off, and the week page shows how many days you took each one. Anything with calories, like protein powder, belongs in saved foods.

**Settings**
- Calorie and protein goals, carbs and fat on or off (with their goals), fiber/added sugar/sodium on or off, supplements, saved foods, and About.

Calories and protein are the defaults because those are the two numbers that matter for most goals, whether that's a bulk, a cut or maintenance.

## Install

1. Download `Plate-1.0.0-rc.1.apk` from [Releases](https://github.com/keegantaylor518/plate/releases).
2. Install it with the LightOS Tool Manager (Developer → Upload Tools) or `adb install`.
3. Open Plate and set your goals in Settings.

The first scan asks for camera permission. If you say no, Plate explains why it needs it and offers to ask again.

## Your data

Everything is plain JSON in Plate's shared folder:

```
log/2026-12-05.json    one file per day you logged
data/foods.json        saved foods
data/settings.json     goals and options
```

- **Tool Manager:** browse or replace those files, or run **Export CSV** to download every entry as a spreadsheet (date, time, name, servings, calories, protein, carbs, fat).
- **Backups:** both folders can be backed up. Turn Plate on in Settings › Backups › Sources on the phone.
- **Entries keep their own numbers.** Editing a saved food changes what you log next, not what you already logged.
- **Unreadable files are kept.** If a file can't be read, say after a bad hand edit, Plate sets it aside as `*.unreadable-<time>` instead of overwriting it.

## Privacy

Plate asks for two permissions:
- **Camera**, used only while the scan screen is open. Nothing is recorded or saved.
- **Internet**, used only for barcode lookups.

The only thing that ever leaves the phone is the barcode number of a product you haven't saved yet, sent to Open Food Facts. Your logs, foods and goals never leave the phone. There's no analytics, no account and no tracking.

## Build

This repo is a fork of [light-sdk](https://github.com/lightphone/light-sdk). Plate lives in `tool/`; the rest is the SDK it builds against ([SDK readme](README_SDK.md)).

1. Open the repo in Android Studio with JDK 17.
2. Run `./gradlew :tool:assembleRelease`. The APK lands in `tool/build/outputs/apk/release/`.
3. Install it with `adb install`, the Tool Manager, or `./gradlew :tool:uploadTool -Pdevice.ip=<phone ip> -Pdevice.token=<key>`.

For the LightOS emulator, swap `serverPackage` in `tool/lighttool.toml` and build with `-DlightSdk.allowAltServerPackage=true` (see `docs/system_app`).

**Tests:** `./gradlew :tool:testDebugUnitTest` covers storage, totals, week averages, days on target, search, CSV export, barcode parsing and name cleanup.

### Debug build

The [`debug-seed`](https://github.com/keegantaylor518/plate/tree/debug-seed) branch builds **Plate Debug**. It has its own app ID, so it installs next to Plate and never touches your real data.

On first launch it fills itself with test data:
- Goals of 3,000 kcal and 180 g protein.
- 23 saved foods: 19 real US products from Open Food Facts, plus 4 home-made meals.
- Three weeks of logs.

**Settings › Debug** runs live barcode lookups without a camera, including two products whose Open Food Facts data is wrong, to test the check-label step. It can also reseed the test data.

## Submitting to Light

Plate only uses SDK APIs, so it can go through Light's build server and into the Tool Library. Light's [submission steps](README_SDK.md#submitting-your-tool) cover the process. The build server reads `gradle.properties`, `tool/lighttool.toml`, `tool/build.gradle.kts` and `tool/src/main/`.

## Known limits

- **Not yet run on the emulator or on Light Phone III hardware.** The camera prompt and scanner are the parts most likely to behave differently on a real phone.
- **Open Food Facts data is crowd-sourced and can be wrong.** That's why every scan goes through the check-label screen. US coverage is good for big brands and thinner for store brands. Restaurant food mostly isn't in it, so save those meals with quick add and the star.
- **Release builds use the Light SDK's shared development key.** That's fine for testing. A build from Light's Tool Library will be signed by Light.
- **English only.**

## Credits and license

Plate is MIT licensed (see `LICENSE`). The Light SDK it builds on is MIT (see `LICENSE-light-sdk`).

Product data comes from [Open Food Facts](https://openfoodfacts.org), available under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/). The debug build's sample products are an extract of that data.
