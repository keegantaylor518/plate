# Changelog

## 1.1.0 (in development)

- **Fiber, sugar and sodium**, off by default (Settings › Fiber, sugar, sodium). Scanned foods fill them in from Open Food Facts; quick adds can leave them blank. A blank value means "not known", which isn't the same as 0, so the day page says when a total only covers some entries ("from 5 of 7 entries"). The number pad pages four fields at a time when there are more.
- **Supplements:** a daily checklist set up in Settings › Supplements, each with an optional dose. The day page shows "Supplements 2 of 3", tap to check them off, and the week page shows how many days you took each one.
- CSV export adds fiber, sugar and sodium columns.

Version code 8 is kept for the 1.0.0 final.

## 1.0.0-rc.1 (2026-12-05)

Release candidate for 1.0. Nothing new since 0.4.1; this is the version to test on hardware.

## 0.4.1

- The check-label screen always shows carbs and fat, whether or not you track them.
- Scanned names are cleaned up: the English name when there is one, no package sizes, and no ALL-CAPS.

## 0.4.0

- Week page: days on target (calories within 10% of goal, protein met), with each day marked.
- Nutri-Score on scanned foods, shown as information.

## 0.3.0

- Search saved foods from Add and Saved foods.
- Fixed: edits typed with the keyboard (names) were lost when returning to the number pad.
- Fixed: backing out of check label re-ran the barcode lookup.
- Fixed: servings reset after editing a food.

## 0.2.1

- Plate asks for camera permission itself, with its own wording.
- Names on the number pad sit at body size so long product names fit.

## 0.2.0

- Barcode scanning with Open Food Facts lookup. Scanned foods are saved with their barcode, so repeat scans are instant and work offline.

## 0.1.0

- Day page, quick add with a number pad, saved foods, servings, week averages, goals, CSV export and backups.
