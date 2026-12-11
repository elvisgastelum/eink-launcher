# v1 acceptance checklist

Manual checks run on the device (ticket MVP-27). Every step lists what to do and what you must see. Mark each step Pass or Fail, and write a note for every Fail.

- Build (version under Settings > About & licences): ___
- Device: HiBreak S, Android 14
- Tester: ___
- Date: ___

## Before you start

- Have the APK of this build on a computer with `adb`, and the phone connected with USB debugging on.
- Have at least 30 apps installed, so the all-apps list has at least 2 pages at every text size. Call four of them A, B, C and D. Have at least one app that posts notifications you can trigger (for example a messaging app you can send yourself messages in).
- Note whether the phone's system clock is 12-hour or 24-hour.
- Buttons and text actions are shown in capitals (for example "BACK", "CLOSE"). This checklist writes them as they are spelled in the code ("Back", "Close").
- Start every sideways swipe at least a thumb's width away from the screen's left and right edges: a swipe that starts on the edge is Android's own Back gesture.

Ways to open Settings (the launcher's settings, not the Android Settings app):

- Long-press empty space on home, or the clock.
- Open the all-apps list, go to its last page and tap the very last row, "Settings".
- In search, type "Settings" and tap the "Settings" row.

## 1. Upgrade over the installed build

Run this first, on the build that is installed now, before anything else touches its data.

| # | Step | Expected | Result |
|---|---|---|---|
| 1.1 | On the installed build, write down: the favorites in order, the hidden apps, any renamed app and its name, and the values of every Settings row. | — | — |
| 1.2 | Install the new APK over it without uninstalling: `adb install -r <apk>`. | Install succeeds. If it fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the builds are signed with different keys: stop, do not uninstall, and mark this section Blocked. | ☐ Pass ☐ Fail |
| 1.3 | Press Home. | Home opens in the new look. The first-run screen does not appear. | ☐ Pass ☐ Fail |
| 1.4 | Compare home and Settings with the notes from 1.1. | The same favorites in the same order, the same hidden apps (not in the list or search, listed under Settings > "Hidden apps"), the same renamed app names, and the same text size, theme, typeface, clock, date, refresh flash and flash every N values. The old "tap zones" row is gone. | ☐ Pass ☐ Fail |

## 2. First run

This step erases the launcher's data: favorites, hidden apps, renamed apps and settings go back to their defaults. Skip it if you want to keep them, and write "skipped" in the results.

| # | Step | Expected | Result |
|---|---|---|---|
| 2.1 | Android Settings > Apps > E-Ink Launcher > Storage > Clear storage, then press Home. | The first-run screen shows "Set as default home" with "Make this launcher the screen you see on Home." | ☐ Pass ☐ Fail |
| 2.2 | Double tap empty space. | The screen flashes once (black, then back). | ☐ Pass ☐ Fail |
| 2.3 | Swipe left to right and right to left. | Nothing happens. | ☐ Pass ☐ Fail |
| 2.4 | Tap "Set as default home" and choose E-Ink Launcher. | Back on the screen, the status reads "This launcher is your default home." and "Continue" shows. | ☐ Pass ☐ Fail |
| 2.5 | Tap "Continue". | "Pick up to 24 favorites" with "0 of 24 selected". The list pages by swipe up and down and by the page dots on the right edge. | ☐ Pass ☐ Fail |
| 2.6 | Tap 3 apps (A, B, C). | Each shows "✓" before its name; the count reads "3 of 24 selected". Tapping one again clears it. | ☐ Pass ☐ Fail |
| 2.7 | Tap "Back", then "Continue". | Back returns to "Set as default home"; Continue returns to the picker. | ☐ Pass ☐ Fail |
| 2.8 | Tap "Done". | Home opens with the picked favorites. | ☐ Pass ☐ Fail |

## 3. Look in both themes

Open every screen below once with "Theme: Light" and once with "Theme: Dark" (Settings, tap the Theme row to switch).

Pass for a screen when: text is pure black on white (Light) or pure white on black (Dark); nothing scrolls or animates; nothing overlaps or is cut off; no screen shows "Previous" or "Next" rows or page text like "1 / 3"; a screen with more than one page shows dots on the right edge with the current page filled.

| Screen | How to open | Light | Dark |
|---|---|---|---|
| Home | Home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| All-apps list | Swipe right to left on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Search | Swipe left to right on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Action menu | Long-press an app row | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Rename | Action menu > "Rename" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Settings | Long-press empty space on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Action picker | Settings > "Double tap: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| App picker | Action picker > "Open app" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Footer note | Settings > "Footer note: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Favorites order | Settings > "Favorites order" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Hidden apps | Settings > "Hidden apps" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| About & licences | Settings > "About & licences" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Privacy | About > "Privacy" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| A licence text | About > "Apache-2.0 (this app)" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification access page | Settings > "Notification access: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Accessibility service page | Set a gesture to "Recent apps" while the service is off (section 6) | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| First run | Section 2 | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |

Also, at "Text size: XL":

| # | Step | Expected | Result |
|---|---|---|---|
| 3.1 | With 24 favorites, the top-right button shown and a footer note set, look at every home page. | Clock, status line, favorites, page dots, button and footer never overlap; every favorite is reachable by paging. | ☐ Pass ☐ Fail |
| 3.2 | Open the action menu on an app. | Every row of the menu can be reached and tapped. | ☐ Pass ☐ Fail |
| 3.3 | Open each licence and page to its end. | No line is cut off at the bottom of a page; each page continues where the previous one stopped. | ☐ Pass ☐ Fail |

## 4. Home

| # | Step | Expected | Result |
|---|---|---|---|
| 4.1 | Look at home. | A large clock; under it one status line with the short date, the battery percent (for example "87%") and, when you have notifications, the count with a bell, separated by " · ". | ☐ Pass ☐ Fail |
| 4.2 | Leave home open while the battery level changes (charge or use the phone for a while). | The battery percent follows the level. | ☐ Pass ☐ Fail |
| 4.3 | Settings > "Clock": set the format opposite to the phone's (12 h or 24 h), then "Automatic". | The home clock uses the chosen format, then the phone's format again. | ☐ Pass ☐ Fail |
| 4.4 | Settings > "Date: Off", then "Date: On". | The date leaves the status line, then comes back. | ☐ Pass ☐ Fail |
| 4.5 | Tap a favorite. | The app opens. | ☐ Pass ☐ Fail |
| 4.6 | Long-press a favorite. | The action menu for that app opens. | ☐ Pass ☐ Fail |
| 4.7 | Long-press empty space, then go back; long-press the clock. | Both open Settings. | ☐ Pass ☐ Fail |
| 4.8 | With no favorites, look at home. | "No favorites yet". | ☐ Pass ☐ Fail |

## 5. Paging

| # | Step | Expected | Result |
|---|---|---|---|
| 5.1 | Have more favorites than fit on one home page (up to 24). Swipe up, then down, on home. | Up shows the next page of favorites, down the previous one. Dots on the right edge mark the current page. | ☐ Pass ☐ Fail |
| 5.2 | Tap another dot. | Home jumps to that page. | ☐ Pass ☐ Fail |
| 5.3 | Keep only as many favorites as fit on one page. | No dots are shown. | ☐ Pass ☐ Fail |
| 5.4 | Open the all-apps list. Swipe up, then down. | The list pages the same way. On the right edge there is an A-Z letter index instead of dots. | ☐ Pass ☐ Fail |
| 5.5 | Look at the letter index. | Only letters that start an app name are listed; names that start with a digit, a symbol or a non-Latin letter are under "#". The current letter is larger and bold. | ☐ Pass ☐ Fail |
| 5.6 | Tap a letter, then slide a finger along the letters. | The list jumps to the page holding the first app of that letter, following the finger letter by letter. | ☐ Pass ☐ Fail |
| 5.7 | Go to the last page of the list. | Its last row is "Settings"; tapping it opens Settings. | ☐ Pass ☐ Fail |
| 5.8 | Page through Settings, Favorites order, Hidden apps, About and a licence by swipe and by tapping dots. | Each one pages both ways. | ☐ Pass ☐ Fail |

Known limit: app names in non-Latin scripts are all grouped under "#".

## 6. Gestures and actions

Defaults: double tap is "Refresh screen", swipe left to right is "Search", swipe right to left is "App list". Gestures work on empty space on home, the all-apps list, Settings and its pages, About and the permission pages.

| # | Step | Expected | Result |
|---|---|---|---|
| 6.1 | On home, swipe right to left. | The all-apps list opens. | ☐ Pass ☐ Fail |
| 6.2 | On page 1 of the list, swipe down. | Home opens. | ☐ Pass ☐ Fail |
| 6.3 | On page 2 of the list, swipe down twice. | First page 1, then home. | ☐ Pass ☐ Fail |
| 6.4 | On home, swipe left to right. | The list opens with the "Search apps" field focused and the keyboard up. | ☐ Pass ☐ Fail |
| 6.5 | Type a few letters. | The letter index is hidden; matching apps show, with dots if they need more than one page; with no match, "No apps match". | ☐ Pass ☐ Fail |
| 6.6 | With letters typed, swipe down on page 1 of the results. | Home opens. Opening the list again shows an empty search field. | ☐ Pass ☐ Fail |
| 6.7 | Type a name that matches one app only and press the keyboard's Go key. | That app opens. | ☐ Pass ☐ Fail |
| 6.8 | On home, double tap empty space. | The screen flashes once. | ☐ Pass ☐ Fail |
| 6.9 | Double tap on a favorite row and on the top-right button. | No flash: the row or button acts on its own tap instead. | ☐ Pass ☐ Fail |
| 6.10 | Settings has rows "Double tap: …", "Swipe left to right: …" and "Swipe right to left: …". Open one. | The action picker lists: Refresh screen, Open app, App list, Search, Settings, Recent apps, Open notifications panel, Lock screen, Nothing. The current one is marked "(current)". | ☐ Pass ☐ Fail |
| 6.11 | Set "Swipe left to right" to "Open app" and pick app A. | The row reads "Swipe left to right: Open app: A" (A's name). On home, swiping left to right opens A. | ☐ Pass ☐ Fail |
| 6.12 | Set "Double tap" to "Settings", then to "Nothing". | Double tap on home opens Settings, then does nothing. | ☐ Pass ☐ Fail |
| 6.13 | Set "Swipe right to left" to "Search". | Swiping right to left on home opens search. | ☐ Pass ☐ Fail |
| 6.14 | Swipe sideways and double tap on Settings, on About and on the all-apps list. | The bound actions run there too. | ☐ Pass ☐ Fail |
| 6.15 | Settings has no row for long-press. | Long-press on home always opens Settings, whatever the other bindings are. | ☐ Pass ☐ Fail |
| 6.16 | Press Back on a screen opened by a gesture. | It returns to the screen you opened it from. Back on home does nothing. | ☐ Pass ☐ Fail |

Put the bindings back to their defaults when done.

### Recent apps, Lock screen and notifications panel

These three need the launcher's accessibility service, which is off after install.

| # | Step | Expected | Result |
|---|---|---|---|
| 6.17 | With the service off, set "Double tap" to "Recent apps". | The "Accessibility service" page opens with the sections "Why it is needed", "What it reads", "What it never reads", "Restricted settings" and "Allow it and turn it on", paged with dots, and an "Open accessibility settings" row. | ☐ Pass ☐ Fail |
| 6.18 | Tap "Open accessibility settings" and turn on "E-ink Launcher system actions". | If Android blocks it as a restricted setting, follow section 7, then turn it on. | ☐ Pass ☐ Fail |
| 6.19 | Back on home, double tap empty space. | Android's recent apps screen opens. | ☐ Pass ☐ Fail |
| 6.20 | Set "Double tap" to "Lock screen" and double tap on home. | The screen locks. | ☐ Pass ☐ Fail |
| 6.21 | Set "Double tap" to "Open notifications panel" and double tap on home. | Android's notifications panel opens. | ☐ Pass ☐ Fail |
| 6.22 | Turn the service off in Android settings, then double tap on home. | The "Accessibility service" page opens instead of the action. | ☐ Pass ☐ Fail |

## 7. Android "Allow restricted settings"

Android 13 and later can block notification access and accessibility services for an app installed outside the Play Store (it usually does for an APK opened from a file manager or browser, and may not for `adb install`). Note whether the block appeared: ☐ Yes ☐ No

| # | Step | Expected | Result |
|---|---|---|---|
| 7.1 | When Android shows "Restricted setting", open Settings > Apps > E-Ink Launcher, tap the menu (three dots), "Allow restricted settings", and confirm. | The steps on the launcher's permission pages match what Android shows. | ☐ Pass ☐ Fail |
| 7.2 | Go back and turn the service or access on. | It turns on. | ☐ Pass ☐ Fail |

## 8. Notification count and badges

| # | Step | Expected | Result |
|---|---|---|---|
| 8.1 | With notification access off, look at home and Settings. | No bell and no "*" on favorites, even with notifications present. Settings reads "Notification access: Off". | ☐ Pass ☐ Fail |
| 8.2 | Tap "Notification access: Off". | The "Notification access" page opens with the same sections as the accessibility page and an "Open notification access settings" row. | ☐ Pass ☐ Fail |
| 8.3 | Tap "Open notification access settings", allow "E-Ink Launcher" (section 7 if blocked), and go back to Settings. | The row reads "Notification access: On". | ☐ Pass ☐ Fail |
| 8.4 | Make sure favorite A has no notifications, then send yourself a notification in A. | The status line shows the total with a bell. A shows "*" after its name. | ☐ Pass ☐ Fail |
| 8.5 | Send another notification, then dismiss one, then dismiss all. | The total goes up and down with them; with none left, the bell is gone and A has no "*". | ☐ Pass ☐ Fail |
| 8.6 | Start something with an ongoing notification (music playback, a download). | It is not counted. | ☐ Pass ☐ Fail |
| 8.7 | Get notifications from an app, then hide that app (action menu > "Hide"). | Its notifications are no longer counted. Unhide it afterwards. | ☐ Pass ☐ Fail |
| 8.8 | "Notification count: Off", then back On. | The bell goes away while the "*" badges stay, then the bell comes back. | ☐ Pass ☐ Fail |
| 8.9 | "Notification badges: Off", then back On. | The "*" badges go away while the bell stays, then the badges come back. | ☐ Pass ☐ Fail |
| 8.10 | Look at the bell on the e-ink screen. | It is solid, readable and lined up with the date and battery. | ☐ Pass ☐ Fail |
| 8.11 | If the phone has a work profile, get a notification from a work app. | It is counted, and the work app's name shows correctly in the list and on its favorite row. | ☐ Pass ☐ Fail ☐ No work profile |

## 9. Home button and footer note

| # | Step | Expected | Result |
|---|---|---|---|
| 9.1 | Look at the top-right corner of home. | A round outlined button with a tap mark. | ☐ Pass ☐ Fail |
| 9.2 | Tap it. | The all-apps list opens ("Home button: App list" is the default). | ☐ Pass ☐ Fail |
| 9.3 | Settings > "Home button: App list" > "Search", then tap the button. | Search opens. | ☐ Pass ☐ Fail |
| 9.4 | Set "Home button" to "Nothing". | The button is gone and nothing else moves into its place. Set it back to "App list". | ☐ Pass ☐ Fail |
| 9.5 | With TalkBack on (optional), touch the button. | It is read as "Home button: App list". | ☐ Pass ☐ Fail ☐ Skipped |
| 9.6 | Settings > "Footer note: Off". Type a short note and press the keyboard's Done key. | Settings returns, the row shows the note, and home shows it as one line at the bottom. | ☐ Pass ☐ Fail |
| 9.7 | Set a note far longer than the screen width, with "Save". | Home shows it on one line ending with "…". | ☐ Pass ☐ Fail |
| 9.8 | Open the note, tap "Clear", then "Save". | The row reads "Footer note: Off" and home shows no footer. | ☐ Pass ☐ Fail |
| 9.9 | Open the note, type text, then press Back. | Nothing is saved. | ☐ Pass ☐ Fail |
| 9.10 | Look at the button and the footer on the e-ink screen. | Both are crisp and readable, with no grey or ghosting. | ☐ Pass ☐ Fail |

## 10. Apps and favorites

| # | Step | Expected | Result |
|---|---|---|---|
| 10.1 | Long-press an app in the list. | The menu shows the app's name and "Add to favorites", "Rename", "Hide", "App info", "Uninstall" (only for apps you installed) and "Cancel". | ☐ Pass ☐ Fail |
| 10.2 | With 24 favorites, try "Add to favorites" on another app. | "Favorites are full (24). Remove one first." | ☐ Pass ☐ Fail |
| 10.3 | "Rename" an app, type a new name, "Save". | The new name shows in the list, search and home. | ☐ Pass ☐ Fail |
| 10.4 | "Hide" app D. | D is gone from the list and search, and listed under Settings > "Hidden apps" with "Unhide". | ☐ Pass ☐ Fail |
| 10.5 | Settings > "Favorites order": use "Move up", "Move down" and "Remove". | Home follows the new order; a removed favorite leaves home. | ☐ Pass ☐ Fail |
| 10.6 | Settings > "Layout": switch between "Left with circles" and "Centered". | Rows on home and in the list show a circle with the app's initials before the name, or just the name centred. | ☐ Pass ☐ Fail |

## 11. Screen refresh

| # | Step | Expected | Result |
|---|---|---|---|
| 11.1 | Set "Refresh flash: Off". Page through the list and Settings for a while. | No automatic flash. | ☐ Pass ☐ Fail |
| 11.2 | With "Refresh flash: Off" and "Double tap: Refresh screen", double tap on home. | The screen flashes once. | ☐ Pass ☐ Fail |
| 11.3 | Set "Refresh flash: On" and "Flash every N" to 3 with "-" (the row loses "(default)"). Flip pages in the all-apps list. | After the first flash, exactly every 3rd page flip flashes. | ☐ Pass ☐ Fail |
| 11.4 | With refresh flash still on, stay on home. Right after the clock's minute changes, make the status line change at least 3 times before the next minute (send and dismiss notifications). | No flash while the clock shows the same minute: status line changes do not count toward the flash. | ☐ Pass ☐ Fail |

Count flashes in the all-apps list, not on home: each clock minute change, page flip and switch between home and the list counts toward the next flash. The count starts again at zero after every restart.

## 12. Privacy

| # | Step | Expected | Result |
|---|---|---|---|
| 12.1 | Settings > "About & licences". | "Version …" matches the build, and "No network access. No analytics or crash reporting." | ☐ Pass ☐ Fail |
| 12.2 | Tap "Privacy" and page to its end. | It states no network and no analytics; notification access is used only to know which apps have notifications and how many; the accessibility service is used only for Recent apps, Lock screen and the notifications panel and reads no screen content. | ☐ Pass ☐ Fail |
| 12.3 | Android Settings > Apps > E-Ink Launcher > Permissions. | No network or other runtime permission is listed. | ☐ Pass ☐ Fail |

## 13. Settings persistence

Every setting must keep its value after an app restart and after a device reboot.

### Set the values

1. Text size: tap the row until it reads "Text size: S".
2. Theme: "Theme: Dark". Do this before Flash every N: the default N is 10 in Light and 5 in Dark.
3. Typeface: "Typeface: Atkinson Hyperlegible". The whole value must show; at large text sizes it wraps onto a second line, which is fine.
4. Clock: the format opposite to the phone's ("Clock: 12 h" if the phone uses 24-hour, else "Clock: 24 h"), so a reset to Automatic is visible.
5. Date: "Date: Off".
6. "Refresh flash: On".
7. Flash every N: tap "-" twice, so it reads "Flash every N: 3" with no "(default)".
8. Layout: "Layout: Centered".
9. Home button: "Home button: Search".
10. Footer note: "Acceptance".
11. Double tap: "Settings". Swipe left to right: "Open app" with app A. Swipe right to left: "Search".
12. "Notification count: Off" and "Notification badges: Off" (notification access stays on).
13. Favorites: exactly A, B and C, ordered C, A, B in "Favorites order".
14. Hidden apps: D hidden. Do not use A, B or C: hiding removes an app from favorites.
15. Rename B to "Bee".

### Restart the app

Android Settings > Apps > See all apps > E-Ink Launcher > Force stop > OK, then press Home. Alternative: `adb shell am force-stop com.elvisgastelum.einklauncher`, then press Home. Fill in the "After app restart" column.

### Reboot the device

Hold power > Restart, unlock the phone, and press Home. Fill in the "After reboot" column.

### Results

| Setting | Expected | After app restart | After reboot |
|---|---|---|---|
| Text size | "Text size: S" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Theme | "Theme: Dark"; all screens are dark | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Typeface | "Typeface: Atkinson Hyperlegible" in full, with no "…" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Clock | The row and the home clock use the format set in step 4 | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Date | "Date: Off"; no date in the status line | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Refresh flash | "Refresh flash: On"; flips in the list flash now and then | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Flash every N | "Flash every N: 3"; after the first flash, every 3rd flip flashes | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Layout | "Layout: Centered"; rows have no circles | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Home button | "Home button: Search"; the button opens search | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Footer note | "Footer note: Acceptance"; shown at the bottom of home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Double tap | "Double tap: Settings"; double tap on home opens Settings | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Swipe left to right | "Swipe left to right: Open app: A"; the swipe opens A | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Swipe right to left | "Swipe right to left: Search"; the swipe opens search | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification access | "Notification access: On" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification count | "Notification count: Off"; no bell on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification badges | "Notification badges: Off"; no "*" on favorites | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Favorites order | C, A, "Bee" in that order on home and in "Favorites order" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Hidden apps | D is not in the list or search; it is under "Hidden apps" with "Unhide" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Renamed app | B shows as "Bee" on home, in the list and in search | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |

When done, put the settings back the way you want them.

### Notes

- If the first-run screen appears after a restart or reboot, the saved settings were lost. Mark every row Fail.
- Judge text size and typeface by the Settings row text, not by eye. A long row may wrap onto a second line, but it must never be cut off with "…": a cut-off row is a Fail.
