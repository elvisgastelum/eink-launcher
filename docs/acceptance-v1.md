# v1 acceptance checklist

Manual checks run on the device (ticket MVP-27).

- Build: ___
- Device: HiBreak S, Android 14
- Tester: ___
- Date: ___

## Settings persistence

Every v1 setting must keep its value after an app restart and after a device reboot.

### Before you start

- Install the build, finish first run, and set E-Ink Launcher as the default home app (otherwise pressing Home opens the stock launcher).
- Have at least four apps for favorites and hidden apps. Call them A, B, C and D.
- Have plenty of apps installed: after step 1 the all-apps list still needs at least 2 pages.
- Note whether the phone's system clock is 12-hour or 24-hour.

To open Settings: swipe up on home to the all-apps list, go to its last page, and tap the very last row, "Settings" (not the Android "Settings" app).

### 1. Set the values

1. Text size: tap the row until it reads "Text size: S".
2. Theme: tap the row until it reads "Theme: Dark". Do this before Flash every N. The default N is 10 in Light and 5 in Dark.
3. Typeface: tap the row until it reads "Typeface: Atkinson Hyperlegible". The whole value must show; at large text sizes it wraps onto a second line, which is fine.
4. Clock: pick the format opposite to the phone's system setting. Use "Clock: 12 h" if the phone uses 24-hour, or "Clock: 24 h" if it uses 12-hour. This makes a reset to Automatic visible.
5. Date: tap the row until it reads "Date: Off".
6. Set "Invert tap zones: On".
7. Set "Refresh flash: On".
8. Flash every N: tap "-" twice. The row reads "Flash every N: 3" with no "(default)".
9. Favorites: remove any other favorites first. Long-press A, B and C in turn and tap "Add to favorites". In Settings > "Favorites order", use "Move up" and "Move down" until the order is C, A, B.
10. Hidden apps: long-press D and tap "Hide". Do not use A, B or C, because hiding removes an app from favorites.
11. Open the all-apps list and check that the page indicator shows at least "1 / 2". If it shows "1 / 1", install more apps before you continue, otherwise the Tap zones, Refresh flash and Flash every N lines cannot be tested.

### 2. Restart the app

Open Android Settings > Apps > See all apps > E-Ink Launcher > Force stop > OK, then press Home.

Alternative: run `adb shell am force-stop com.elvisgastelum.einklauncher`, then press Home.

Then fill in the "After app restart" column in the results table.

### 3. Reboot the device

Hold power > Restart, unlock the phone, and press Home.

Then fill in the "After reboot" column in the results table.

### Results

| Setting | Value set | Where to look | Expected after app restart | After app restart (Pass/Fail) | Expected after reboot | After reboot (Pass/Fail) |
|---|---|---|---|---|---|---|
| Text size | S | Settings row | "Text size: S" | ☐ Pass ☐ Fail | "Text size: S" | ☐ Pass ☐ Fail |
| Theme | Dark | Settings row, all screens | "Theme: Dark"; all screens are dark | ☐ Pass ☐ Fail | "Theme: Dark"; all screens are dark | ☐ Pass ☐ Fail |
| Typeface | Atkinson Hyperlegible | Settings row | The row reads "Typeface: Atkinson Hyperlegible" in full, with no "…" (it may wrap onto a second line) | ☐ Pass ☐ Fail | The row reads "Typeface: Atkinson Hyperlegible" in full, with no "…" (it may wrap onto a second line) | ☐ Pass ☐ Fail |
| Clock | The opposite format chosen in step 1 | Settings row and home clock | The row shows the format chosen in step 1 (12 h or 24 h), and the home clock uses it, not the phone's format | ☐ Pass ☐ Fail | The row shows the format chosen in step 1 (12 h or 24 h), and the home clock uses it, not the phone's format | ☐ Pass ☐ Fail |
| Date | Off | Settings row and home | "Date: Off"; no date line on home | ☐ Pass ☐ Fail | "Date: Off"; no date line on home | ☐ Pass ☐ Fail |
| Tap zones | On | Settings row; all-apps list | "Invert tap zones: On"; in the all-apps list, tapping the upper half of the narrow strip at the right edge goes to the next page | ☐ Pass ☐ Fail | "Invert tap zones: On"; in the all-apps list, tapping the upper half of the narrow strip at the right edge goes to the next page | ☐ Pass ☐ Fail |
| Refresh flash | On | Settings row; all-apps list | "Refresh flash: On"; while flipping pages, the text now and then disappears into an all-black screen for a split second | ☐ Pass ☐ Fail | "Refresh flash: On"; while flipping pages, the text now and then disappears into an all-black screen for a split second | ☐ Pass ☐ Fail |
| Flash every N | 3 | Settings row; all-apps list | "Flash every N: 3"; after the first flash, exactly every 3rd page flip flashes | ☐ Pass ☐ Fail | "Flash every N: 3"; after the first flash, exactly every 3rd page flip flashes | ☐ Pass ☐ Fail |
| Favorites order | C, A, B | Home and Settings > Favorites order | C, A, B in that order | ☐ Pass ☐ Fail | C, A, B in that order | ☐ Pass ☐ Fail |
| Hidden apps | D hidden | All-apps list, search, Settings > Hidden apps | D is not in the list or in search; it is listed under "Hidden apps" with "Unhide" | ☐ Pass ☐ Fail | D is not in the list or in search; it is listed under "Hidden apps" with "Unhide" | ☐ Pass ☐ Fail |

### Notes

- If the first-run screen appears after a restart or reboot, the saved settings were lost. Mark every row Fail.
- Judge text size and typeface by the Settings row text, not by eye. A long row may wrap onto a second line, but it must never be cut off with "…": a cut-off row is a Fail.
- Count flashes in the all-apps list, not on home, because each clock minute change on home also counts toward the next flash. The count restarts at zero after every restart, so start counting from the first flash you see.
