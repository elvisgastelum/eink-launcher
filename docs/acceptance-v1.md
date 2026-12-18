# v1 acceptance checklist

Manual checks run on the device (ticket MVP-27, updated for the redesign, LAN sharing and Tasks in ticket MVP-73, the computer's Tasks in ticket MVP-111, the computer's habits in ticket MVP-139, and the computer's Development board in ticket MVP-137). Every step lists what to do and what you must see. Mark each step Pass or Fail, and write a note for every Fail.

- Build (version under Settings > About & licences): ___
- Device: HiBreak S, Android 14
- Tester: ___
- Date: ___

## Before you start

- Have the APK of this build on a computer with `adb`, and the phone connected with USB debugging on.
- Have at least 30 apps installed, so the all-apps list has at least 2 pages at every text size. Call four of them A, B, C and D. Have at least one app that posts notifications you can trigger (for example a messaging app you can send yourself messages in).
- Note whether the phone's system clock is 12-hour or 24-hour.
- For the LAN sharing sections (15 and 16), have a computer with a browser on the same Wi-Fi as the phone. Have a few files and a folder in the phone's shared storage, for example a "Books" folder with 2 files.
- Buttons are bold text in sentence case (for example "Back", "Close"), as wide as their text, with no outline. The main action on a screen is white text on a black box. A disabled button is grey. This checklist writes every on-screen label as it is spelled in the code.
- Settings rows show the name with the value below it. This checklist writes a setting as "Name: value" (for example "Text size: M").
- Settings opens a list of six sections. Each one opens its own page with its rows, titled with the section's name and with "Back" at its right. Settings > "Row" in this checklist means: open Settings, tap the section that holds the row, then tap the row.
  - "Display": Text size, Theme, Typeface, Clock, Date, Refresh flash, Flash every.
  - "Home": Layout, the grey read-only line "Home button · App list", Footer note, Tasks on home.
  - "Gestures": Haptic feedback, then the fixed gesture map as grey read-only lines.
  - "Notifications": Notification access, Count on home, Badges on favorites.
  - "LAN sharing": LAN sharing, Name, All files access.
  - "More": Favorites order, Hidden apps, About & licences.
- Start every sideways swipe at least a thumb's width away from the screen's left and right edges: a swipe that starts on the edge is Android's own Back gesture.

Ways to open Settings (the launcher's settings, not the Android Settings app):

- Long-press empty space on home, or the clock.
- Open the all-apps list, go to its last page and tap the very last row, "E-Ink Launcher Settings".
- In the all-apps list, type "Settings" in the "Search apps" field and tap the "E-Ink Launcher Settings" row, the last result, below Android's "Settings" app.

## 1. Upgrade over the installed build

Run this first, on the build that is installed now, before anything else touches its data.

| # | Step | Expected | Result |
|---|---|---|---|
| 1.1 | On the installed build, write down: the favorites in order, the hidden apps, any renamed app and its name, and the values of every Settings row (including "Layout" and "Swipe left to right"). Open Tasks and write down the tasks on each tab and on the Completed page, in order, with their dates and priority marks, and the Tasks count on home. | — | — |
| 1.2 | Install the new APK over it without uninstalling: `adb install -r <apk>`. | Install succeeds. If it fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the builds are signed with different keys: stop, do not uninstall, and mark this section Blocked. | ☐ Pass ☐ Fail |
| 1.3 | Press Home. | Home opens in the new look. The first-run screen does not appear. | ☐ Pass ☐ Fail |
| 1.4 | Compare home and Settings with the notes from 1.1. | The same favorites in the same order, the same hidden apps (not in the list or search, listed under Settings > "Hidden apps"), the same renamed app names, and the same text size, theme, typeface, clock, date, refresh flash and flash every values. A saved "Left with circles" layout now reads "Layout: Left". "Swipe left to right" reads "Tasks" unless you had changed it; a gesture you had changed keeps your choice. "Count on home" and "Badges on favorites" keep the values the old notification count and badge rows had. | ☐ Pass ☐ Fail |
| 1.5 | Open Tasks and compare each tab, the Completed page and the Tasks count on home with the notes from 1.1. | The same tasks in the same order on every tab, with the same dates and priority marks, the same Completed list and the same count on home. Close the launcher (swipe it away in Recents) and open Tasks again: nothing has changed. | ☐ Pass ☐ Fail |

## 2. First run

This step erases the launcher's data: favorites, hidden apps, renamed apps, settings and tasks go back to their defaults. Skip it if you want to keep them, and write "skipped" in the results.

| # | Step | Expected | Result |
|---|---|---|---|
| 2.1 | Android Settings > Apps > E-Ink Launcher > Storage > Clear storage, then press Home. | The first-run screen shows "Set as default home" with "Make this launcher the screen you see on Home." | ☐ Pass ☐ Fail |
| 2.2 | Double tap empty space. | The screen flashes once (black, then back). | ☐ Pass ☐ Fail |
| 2.3 | Swipe left to right and right to left. | Nothing happens. | ☐ Pass ☐ Fail |
| 2.4 | Tap "Set as default home" and choose E-Ink Launcher. | Back on the screen, the status reads "This launcher is your default home." and "Continue" shows. | ☐ Pass ☐ Fail |
| 2.5 | After 2.1, tap "Set as default home" and decline the choice (press Back in Android's chooser). Skip this step if you already chose E-Ink Launcher in 2.4. | The screen reads "Not set as default home." with "Skip" and "Open home settings". "Skip" goes to the next step. | ☐ Pass ☐ Fail ☐ Skipped |
| 2.6 | Tap "Continue" (or "Skip"). | "Pick favorites" with "0 of 24 selected". The heading is only "Pick favorites". The list pages by swipe up and down and by the page dots on the right edge. | ☐ Pass ☐ Fail |
| 2.7 | Tap 3 apps (A, B, C). | Each shows "✓" before its name, in a space that is always reserved, so no name moves when ticked. The count reads "3 of 24 selected". Tapping one again clears it. | ☐ Pass ☐ Fail |
| 2.8 | Tick apps until you reach 24, then try one more. | The count line reads "You can pick up to 24 favorites." and the app is not added. | ☐ Pass ☐ Fail |
| 2.9 | Tap "Back", then "Continue". | Back returns to "Set as default home"; Continue returns to the picker. | ☐ Pass ☐ Fail |
| 2.10 | Tap "Done". | Home opens with the picked favorites. | ☐ Pass ☐ Fail |

## 3. Look in both themes

Open every screen below once with "Theme: Light" and once with "Theme: Dark" (Settings > "Display", tap the Theme row, then pick "Light" or "Dark").

Pass for a screen when:

- Text is pure black on white (Light) or pure white on black (Dark).
- Nothing scrolls or animates, and nothing overlaps or is cut off.
- No screen shows "Previous" or "Next" rows or page text like "1 / 3". A screen with more than one page shows dots on the right edge with the current page filled.
- There are no outlined buttons. Buttons are as wide as their text. The main action is white text on a black box (Light) or the reverse (Dark).
- Content stays clear of the status bar and of the bottom gesture strip, with equal left and right margins.
- Text is in Inter by default.

| Screen | How to open | Light | Dark |
|---|---|---|---|
| Home | Home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| All-apps list | Swipe right to left on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Search | All-apps list > tap the "Search apps" field | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| App menu | Long-press an app row in the list | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| App menu from a favorite | Long-press a favorite on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Home while moving a favorite | App menu from a favorite > "Move" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Rename | App menu > "Rename" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Settings | Long-press empty space on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Choice pop-up | Settings > "Text size: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Footer note | Settings > "Footer note: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Favorites order | Settings > "Favorites order" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Hidden apps | Settings > "Hidden apps" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| About & licences | Settings > "About & licences" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Privacy | About > "Privacy" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| A licence text | About > "E-Ink Launcher · Apache-2.0" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification access page | Settings > "Notification access: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Tasks (All, Today, This week) | Swipe left to right on home; look at each tab | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Project pop-up | Tasks > tap the title "Inbox ▾" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| New project page | Project pop-up > "+ New project" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Project menu | Tasks > "⋯" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Rename project page | Project menu > "Rename" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Type pop-up | Project menu > "Change type" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Delete project confirmation | Project menu > "Delete" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Simple list | Project pop-up > a Simple list project | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Habit tracker | Project pop-up > a Habit tracker project with habits | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| New habit page | Habit tracker > type a name > "Add" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Habit page | Habit tracker > tap a habit's name | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Habit month page | Habit page > tap the heat map | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Habit year page | Habit tracker > "⋯" > "Year" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Shopping list | Project pop-up > a Shopping project with aisles, amounts and ticked items | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Aisles page | Shopping > "⋯" > "Aisles" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Aisle and Amount pages | Shopping > long-press an item > "Aisle", then "Amount" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Clear checked confirmation | Shopping > "⋯" > "Clear checked" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| All projects | Project pop-up > "All projects" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Task menu | Tasks > long-press a task | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Due date pop-up | Task menu > "Set date" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Pick a date page | Due date pop-up > "Pick a date…" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Priority pop-up | Task menu > "Priority" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Completed page | Tasks > "Completed · N ›" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Clear list confirmation | Completed page > "Clear list" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Auto clear pop-up | Completed page > "Auto clear after … ›" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Tasks on home pop-up | Settings > "Tasks on home: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| LAN sharing (Needs access, Ready, Sharing, No Wi-Fi) | Top-right icon on home; look at each state | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Home while LAN sharing is on | Start sharing, then go home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| LAN Name page | Settings > "Name: …" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| First run | Section 2 | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |

Also, at "Text size: XL":

| # | Step | Expected | Result |
|---|---|---|---|
| 3.1 | With 24 favorites, the LAN icon and the home button shown, a footer note set and a task count on the status line (set "Tasks on home: All" with at least one open task), look at every home page. Then start LAN sharing and look at every home page again. | Clock, status line, favorites, page dots, LAN icon, home button, footer and, while sharing, the LAN sharing bar never overlap; every favorite is reachable by paging. | ☐ Pass ☐ Fail |
| 3.2 | Open the app menu on an app. | Every row of the menu can be reached and tapped. | ☐ Pass ☐ Fail |
| 3.3 | Open the Privacy text and each licence, and page to the end of each. | No line is cut off at the bottom of a page; each page continues where the previous one stopped. | ☐ Pass ☐ Fail |

## 4. Home

| # | Step | Expected | Result |
|---|---|---|---|
| 4.1 | Look at home. | A large clock; under it the status line with the short date, the battery percent (for example "87%"), when you have notifications the count with a bell, then the task count (for example "3 this week") and last, when habits are left today, the habits left (for example "2 habits left"), separated by " · ". At text size XL, a part that does not fit moves to a second line without its " · ", and nothing is cut with "…". | ☐ Pass ☐ Fail |
| 4.2 | Leave home open while the battery level changes (charge or use the phone for a while). | The battery percent follows the level. | ☐ Pass ☐ Fail |
| 4.3 | Settings > "Clock": set the format opposite to the phone's (12 h or 24 h), then "Automatic". | The home clock uses the chosen format, then the phone's format again. | ☐ Pass ☐ Fail |
| 4.4 | Settings > "Date: Off", then "Date: On". | The date leaves the status line, then comes back. | ☐ Pass ☐ Fail |
| 4.5 | Tap a favorite's name, then tap beside it, with "Layout: Left" and with "Layout: Centered". | The name opens the app. A tap beside the name opens nothing: each favorite is only as wide as its name. | ☐ Pass ☐ Fail |
| 4.6 | Long-press a favorite's name, then go back and long-press beside it. | On the name, the app menu opens at the bottom over a dimmed home, with "Move" as its first item. Beside the name, Settings opens, as on any empty space. | ☐ Pass ☐ Fail |
| 4.7 | Long-press empty space, then go back; long-press the clock. | Both open Settings. | ☐ Pass ☐ Fail |
| 4.8 | With no favorites, look at home. | "No favorites yet" and "Long-press an app in the list to add one.". | ☐ Pass ☐ Fail |
| 4.9 | With "Layout: Left" and "Text size: M", look at the favorites. | Each favorite is its name only, with no monogram or circle. On the HiBreak S, 9 fit on one page, one row every 1.3 × the text size (about 42 dp). | ☐ Pass ☐ Fail |
| 4.10 | Tap the icon in the top-right corner of home (icon A: a phone in front of a computer; TalkBack says "LAN sharing"). | The "LAN sharing" screen opens. | ☐ Pass ☐ Fail |
| 4.11 | Tap the icon in the bottom-right corner (a 3 × 3 grid of dots). | The all-apps list opens. | ☐ Pass ☐ Fail |
| 4.12 | Start a swipe in the status bar, and another in the bottom gesture strip. | The launcher gets no home gesture from them: no page turn and no sideways action. Home gestures start only inside the content area. | ☐ Pass ☐ Fail |
| 4.13 | With "Text size: M" and more favorites than fit on one page, start LAN sharing, go home and page through it, with "Layout: Left" and with "Layout: Centered". Then repeat at "Text size: XL". | A black bar sits above the footer on every page: "LAN sharing is on" and "Stop" on its first line, and under them the address the LAN sharing screen shows, for example "http://e-ink.local:8080", on one line. Nothing overlaps the bar: on the HiBreak S, 9 favorites still fit on a page at M; at XL the bar takes rows (6 fit instead of 8) and the rest move to the next page. The top-right icon is unchanged. | ☐ Pass ☐ Fail |
| 4.14 | While sharing, tap the bar on home outside "Stop". | "LAN sharing" opens with the same address and PIN. Sharing is still on. | ☐ Pass ☐ Fail |
| 4.15 | Still at "Text size: XL", go home and tap "Stop" on the bar. | Sharing stops at once: the bar goes, any rows it took come back (at XL, 8 favorites on a page again), and the computer can no longer reach the phone. "LAN sharing" shows the ready state with "Start sharing". Set "Text size" back to "M". | ☐ Pass ☐ Fail |
| 4.16 | Start sharing, then on home long-press a favorite and tap "Move". Tap the bar outside "Stop", then tap "Stop". | The bar stays during the move. A tap on it outside "Stop" does nothing; "Stop" stops sharing and the bar goes. | ☐ Pass ☐ Fail |
| 4.17 | Start sharing and stop it from the notification's "Stop sharing". Start it again and leave it 30 minutes with no computer connected. Then look at home each time. | The bar is gone from home after each stop. | ☐ Pass ☐ Fail |
| 4.18 | Settings > "LAN sharing" > "Name": set a long name, for example "kitchen-tablet-on-the-shelf", start sharing and look at home. | The address shrinks so it stays on one line in the bar and never runs under "Stop". Stop sharing and set the name back to what it was before this step when done. | ☐ Pass ☐ Fail |

## 5. Paging

| # | Step | Expected | Result |
|---|---|---|---|
| 5.1 | Have more favorites than fit on one home page (up to 24). Swipe up, then down, on home. | Up shows the next page of favorites, down the previous one. Dots on the right edge mark the current page. | ☐ Pass ☐ Fail |
| 5.2 | On home, tap each page's dot on the right edge, then tap the current page's dot. | Each tap opens the tapped dot's page. A tap on the current page's dot changes nothing and gives no tick. | ☐ Pass ☐ Fail |
| 5.3 | Keep only as many favorites as fit on one page. | No dots are shown. | ☐ Pass ☐ Fail |
| 5.4 | Open the all-apps list. Swipe up, then down. | The list pages the same way. On the right edge there is an A-Z letter index instead of dots, as design 03 draws it: a tight column of small bold letters inside the right margin, centred on the line where the page dots end (16 dp in from the edge). The first letter is level with the first row, and the column is not spread over the whole height. | ☐ Pass ☐ Fail |
| 5.5 | Look at the letter index. | Only letters that start an app name are listed; names that start with a digit, a symbol or a non-Latin letter are under "#". Every letter is bold; the current letter is larger and heavier, and the spacing stays the same around it. | ☐ Pass ☐ Fail |
| 5.6 | Tap a letter, then tap just left of another letter. Slide a finger along the letters. Then swipe up on the empty space below the letters. | Each tap jumps to the page holding the first app of that letter: the letters take taps up to a finger's width (48 dp) in from the edge. The slide follows the finger letter by letter, and Back does not open. The swipe below the letters turns to the next page. | ☐ Pass ☐ Fail |
| 5.7 | Go to the last page of the list. | Its last row is "E-Ink Launcher Settings"; tapping it opens Settings. | ☐ Pass ☐ Fail |
| 5.8 | Page through every Settings page that shows dots (try "Text size: XL" if none does), Favorites order, Hidden apps, About, a licence, Tasks (with enough tasks for 2 pages) and the Completed page by swipe and by tapping dots. | Each one pages both ways by swipe, and each tap on a dot opens that dot's page. | ☐ Pass ☐ Fail |
| 5.9 | After 5.7, press Back. Then go to page 2 of home, open the all-apps list and press Back. Open the list again and swipe left to right on it. | The list shows its last page again. Home shows page 2 both times. | ☐ Pass ☐ Fail |
| 5.10 | At text sizes S, M, L and XL, look at the page dots on home, app list search, Settings, About, the permission page, first run, Favorites order and Tasks. Then tap another page's dot on each, and with TalkBack on, move through the dots and double-tap one. On Privacy page 3 at size M, read the text. | Each dot is a rounded square: the current page filled, the others outlined. The dots sit one margin in from the right edge and are centred vertically. A tap on a dot opens that dot's page. TalkBack reads each dot as "Page n of N", and a double tap opens that page. Every text ends clearly before the dots. | ☐ Pass ☐ Fail |
| 5.11 | With "Haptic feedback: Light" (the default) and Android's "Touch feedback" on (Android Settings > Sound & vibration), turn pages both ways by swipe and by tapping another page's dot on home, the app list, app list search, Tasks, the Completed page, a Settings page, About, a licence, Favorites order, Hidden apps, the notification access permission page and first run (on a fresh install). On the app list, also tap a letter whose apps are on another page. | Each page change gives exactly one short, light tick. A tap on the current page's dot gives none. | ☐ Pass ☐ Fail |
| 5.12 | On home and on a Settings page, swipe down on the first page and up on the last page. Then open each screen of 5.11. | No tick: the page does not change, and opening a screen never ticks. | ☐ Pass ☐ Fail |
| 5.13 | On a screen with several pages, change the text size from M to XL and back; on Tasks, swipe down on page 1 so the keyboard opens; add apps or favorites so a page count changes. | The pages re-flow, and none of these gives a tick. | ☐ Pass ☐ Fail |
| 5.14 | On home, long-press a favorite, tap "Move", then swipe up and tap another page's dot. Tap the favorite to end the move. | The page does not change and there is no tick. | ☐ Pass ☐ Fail |
| 5.15 | Set "Haptic feedback: Strong" and turn a few pages; then set "Haptic feedback: Off" and turn a few pages. | Strong gives a clearly stronger click than Light. Off gives no tick at all, and the pages still turn. Set it back to "Light". | ☐ Pass ☐ Fail |
| 5.16 | At "Text size: S", "M", "L" and "XL" in turn, with 24 favorites, look at home, the all-apps list, the app menu (long-press an app), the "Text size" pop-up, the task menu (long-press a task) and Settings. | The space between rows grows and shrinks with the text: favorites, app list rows and Settings rows with only a name are 1.3 × their text size apart, never shorter than their text. On the HiBreak S, home shows at most 9 favorites per page: 9 at S, M and L, and 8 at XL. Menu and pop-up rows never touch, even at XL, and menus, pop-ups and buttons stay at least a finger's width tall. The margins to the screen's edges, the page dots and the A–Z letters stay in the same place at every size. | ☐ Pass ☐ Fail |

Known limit: app names in non-Latin scripts are all grouped under "#".

## 6. Gestures and actions

Every screen has one fixed set of gestures. They work on empty space. Settings > "Gestures" lists this map under its one setting, "Haptic feedback", and nothing in the map can be changed. Choices saved by older versions are kept but ignored. Long-press on a favorite, an app or a task keeps its own menu. "—" means nothing happens.

| Screen | Swipe up / down | Right to left | Left to right | Double tap | Long-press |
|---|---|---|---|---|---|
| Home | Next / previous page | All-apps list | Tasks | Refresh the screen | Settings |
| All-apps list | Pages (A-Z index on the side); down on page 1: search, keyboard up | — | Home | Refresh the screen | Settings |
| Tasks (and Completed) | Pages; down on page 1 of Tasks: "Add a task" field, keyboard up | Home | Back | Refresh the screen | Settings |
| Settings, LAN sharing, About and other pages | Pages | — | Back | Refresh the screen | Settings (on a Settings page: the list of sections) |

The home button always opens the all-apps list. Left to right is Android's Back on that screen, and Android's Back works as before.

| # | Step | Expected | Result |
|---|---|---|---|
| 6.1 | On home, swipe right to left. | The all-apps list opens with the "Search apps" field not focused. | ☐ Pass ☐ Fail |
| 6.2 | On page 1 of the list, swipe down. Press Back to hide the keyboard, then slide a finger down the A–Z letters. | The swipe focuses the "Search apps" field and the keyboard comes up; the list stays on page 1 and home does not open. The slide only jumps between letters: the keyboard stays down and home does not open. | ☐ Pass ☐ Fail |
| 6.3 | On page 2 of the list, swipe down twice. | First page 1, then the "Search apps" field is focused with the keyboard up. | ☐ Pass ☐ Fail |
| 6.4 | On home, swipe left to right. | Tasks opens. | ☐ Pass ☐ Fail |
| 6.5 | Open the all-apps list and tap the "Search apps" field. | The keyboard comes up. | ☐ Pass ☐ Fail |
| 6.6 | Type a few letters, such as "ca". Then type letters that match no app, such as "zzq", then "settings", then "launcher". | The letter index is hidden; matching apps show, with dots in the right margin if they need more than one page. With "ca" and "zzq" there is no "E-Ink Launcher Settings" row; with "zzq", only "No apps match" shows. With "settings", Android's "Settings" app is listed and "E-Ink Launcher Settings" is the last row. With "launcher", "E-Ink Launcher Settings" is the last row, under "No apps match" when no app matches. The message and the row line up with each other: left aligned, or centred with "Layout: Centered". | ☐ Pass ☐ Fail |
| 6.7 | With letters typed, press Back to hide the keyboard and swipe down on page 1 of the results. Then swipe left to right on the results. | The swipe down brings the keyboard back up in the field with the letters kept. The left-to-right swipe opens home, and opening the list again shows an empty search field. | ☐ Pass ☐ Fail |
| 6.8 | In the "Search apps" field, type a name that matches one app only and press the keyboard's Go key. Then search "launcher" (when no app matches it) and press Go. | That app opens. With "launcher", "E-Ink Launcher Settings" is the only match, and Go opens the launcher's Settings. | ☐ Pass ☐ Fail |
| 6.9 | Double tap empty space on home, on the all-apps list, on Tasks, on the Completed page, on a Settings section, on the list of sections, on About, on LAN sharing and on a permission page. | One flash each, and the screen stays the same. | ☐ Pass ☐ Fail |
| 6.10 | Double tap on a favorite row, on the LAN icon and on the home button. | No flash: the row or icon acts on its own tap instead. | ☐ Pass ☐ Fail |
| 6.11 | Long-press empty space on home, on the all-apps list, on Tasks, on the Completed page and on LAN sharing. Press Back after each. | Settings opens each time. Pressing Back returns to the screen it was opened from. | ☐ Pass ☐ Fail |
| 6.12 | In Settings, open a section such as "More" and long-press empty space. Repeat on About and on the list of sections itself. | The list of sections shows each time. | ☐ Pass ☐ Fail |
| 6.13 | Long-press a favorite on home, an app in the list and a task on Tasks. | Each opens its own menu, not Settings. | ☐ Pass ☐ Fail |
| 6.14 | Swipe right to left on the all-apps list, on a Settings page, on LAN sharing and on a permission page. | Nothing happens on any of them. | ☐ Pass ☐ Fail |
| 6.15 | On page 1 of Tasks, swipe down. Then open the Completed page and swipe down on its page 1. | On Tasks the cursor is in the "Add a task" field and the keyboard comes up; the list stays on page 1. On the Completed page nothing happens: no field and no keyboard. | ☐ Pass ☐ Fail |
| 6.16 | Open Tasks from home and swipe right to left on the task list. Repeat on the Completed page and on the "Due date" month page (14.15). Then, with enough tasks for 2 pages, swipe up and down on the list. | Each right-to-left swipe opens home. Up and down still turn the Tasks pages. | ☐ Pass ☐ Fail |
| 6.17 | Open a Settings section, such as "Display", and swipe left to right. Then swipe left to right on the list of sections. | The first swipe returns to the list of sections, the second closes Settings and the screen it was opened from shows (home). | ☐ Pass ☐ Fail |
| 6.18 | Open Tasks, tap "Completed · …", and swipe left to right. Then swipe left to right on the task list. | The first swipe returns to the task list, the second opens home. | ☐ Pass ☐ Fail |
| 6.19 | Open the "Due date" page from a task (14.15) and swipe left to right. | The task list shows. | ☐ Pass ☐ Fail |
| 6.20 | Open "LAN sharing" from home (the icon at the top right) and swipe left to right. | Home shows. | ☐ Pass ☐ Fail |
| 6.21 | Open "More" > "About & licences", open a licence and swipe left to right. | "About & licences" shows again. | ☐ Pass ☐ Fail |
| 6.22 | Press Back on a screen opened by a gesture. | It returns to the screen you opened it from, as you left it: the same Settings section or page, and the same page of home or the list. Back on home does nothing. | ☐ Pass ☐ Fail |
| 6.23 | Open Settings > "Gestures" and page through it. Tap each line, long-press one, and swipe left to right. | The section lists the fixed map as grey lines written "<Screen> · <Gesture> · <Action>", for example "Home · Swipe left to right · Tasks" and "Home · Bottom-right button · App list", and ends with two notes on long-press. It pages like any Settings list. No line can be tapped: no ripple, no chevron, no pop-up and no picker. The swipe goes Back to the list of sections. | ☐ Pass ☐ Fail |
| 6.24 | Open Android Settings > Accessibility > Installed apps (or Downloaded apps). | No "E-Ink Launcher system actions" service is listed. On a phone upgraded from a build where it was on, it is gone after installing this one. | ☐ Pass ☐ Fail |

## 7. Android "Allow restricted settings"

Android 13 and later can block notification access for an app installed outside the Play Store (it usually does for an APK opened from a file manager or browser, and may not for `adb install`). Note whether the block appeared: ☐ Yes ☐ No

| # | Step | Expected | Result |
|---|---|---|---|
| 7.1 | When Android shows "Restricted setting", open Settings > Apps > E-Ink Launcher, tap the menu (three dots), "Allow restricted settings", and confirm. | The steps on the launcher's permission pages match what Android shows. | ☐ Pass ☐ Fail |
| 7.2 | Go back and turn notification access on. | It turns on. | ☐ Pass ☐ Fail |

## 8. Notifications on home

| # | Step | Expected | Result |
|---|---|---|---|
| 8.1 | With notification access off, look at home and Settings. | No bell and no "*" on favorites, even with notifications present. Settings reads "Notification access: Off". | ☐ Pass ☐ Fail |
| 8.2 | Tap "Notification access: Off". | The "Notification access" page opens with the sections "Why it is needed", "What it reads", "What it never reads", "Restricted settings" and "Allow it and turn it on", and a main button "Open settings". | ☐ Pass ☐ Fail |
| 8.3 | Tap "Open settings", allow "E-Ink Launcher notification counts" (section 7 if blocked), and go back to Settings. | The row reads "Notification access: On". | ☐ Pass ☐ Fail |
| 8.4 | Make sure favorite A has no notifications, then send yourself a notification in A. | The status line shows the total with a bell. A shows "*" after its name. | ☐ Pass ☐ Fail |
| 8.5 | Send another notification, then dismiss one, then dismiss all. | The total goes up and down with them; with none left, the bell is gone and A has no "*". | ☐ Pass ☐ Fail |
| 8.6 | Start something with an ongoing notification (music playback, a download). | It is not counted. | ☐ Pass ☐ Fail |
| 8.7 | Get notifications from an app, then hide that app (app menu > "Hide"). | Its notifications are no longer counted. Unhide it afterwards. | ☐ Pass ☐ Fail |
| 8.8 | "Count on home: Off", then back On. | The bell goes away while the "*" badges stay, then the bell comes back. | ☐ Pass ☐ Fail |
| 8.9 | "Badges on favorites: Off", then back On. | The "*" badges go away while the bell stays, then the badges come back. | ☐ Pass ☐ Fail |
| 8.10 | Look at the bell on the e-ink screen. | It is solid, readable and lined up with the date and battery. | ☐ Pass ☐ Fail |
| 8.11 | If the phone has a work profile, get a notification from a work app. | It is counted, and the work app's name shows correctly in the list and on its favorite row. | ☐ Pass ☐ Fail ☐ No work profile |

## 9. Home button and footer note

| # | Step | Expected | Result |
|---|---|---|---|
| 9.1 | Look at the bottom-right corner of home. | A 3 × 3 grid of dots, with no circle and no outline. | ☐ Pass ☐ Fail |
| 9.2 | Tap it. | The all-apps list opens with the "Search apps" field not focused. | ☐ Pass ☐ Fail |
| 9.3 | Settings > "Home". Look at the "Home button" line, then tap it. | A grey line reads "Home button · App list". Tapping it does nothing: no ripple, no pop-up and no picker. | ☐ Pass ☐ Fail |
| 9.4 | Install this build over an older build that had a home button choice other than App list saved (for example "Home button: Nothing"), then look at home and tap the button. | The button shows and opens the all-apps list. The old choice changes nothing. | ☐ Pass ☐ Fail |
| 9.5 | With TalkBack on (optional), touch the button. | It is read as "Home button: App list". | ☐ Pass ☐ Fail ☐ Skipped |
| 9.6 | Settings > "Footer note: Off". Type a short note and press the keyboard's Done key. | Settings returns, the row shows the note, and home shows it as one line at the bottom. | ☐ Pass ☐ Fail |
| 9.7 | Set a note far longer than the screen width, with "Save". | Home shows it on one line ending with "…". | ☐ Pass ☐ Fail |
| 9.8 | Open the note, tap "Clear", then "Save". | The row reads "Footer note: Off" and home shows no footer. | ☐ Pass ☐ Fail |
| 9.9 | Open the note, type text, then press Back. | Nothing is saved. | ☐ Pass ☐ Fail |
| 9.10 | Look at the button and the footer on the e-ink screen. | Both are crisp and readable, with no grey or ghosting. | ☐ Pass ☐ Fail |

## 10. Apps and favorites

| # | Step | Expected | Result |
|---|---|---|---|
| 10.1 | Long-press an app in the list. | A menu opens at the bottom over a dimmed screen. It shows the app's name and "Add to favorites" (or "Remove from favorites" for a favorite), "Rename", "Hide", "App info", "Uninstall" (only for apps you installed) and "Cancel". There is no "Move" in the list. | ☐ Pass ☐ Fail |
| 10.2 | With 24 favorites, try "Add to favorites" on another app. | "Favorites are full (24). Remove one first." | ☐ Pass ☐ Fail |
| 10.3 | "Rename" an app. | The title reads "Rename <app>", with a field, the hint "Leave empty to use the app's own name.", and "Cancel" and "Save". | ☐ Pass ☐ Fail |
| 10.4 | Type a new name, "Save". Then rename it again, clear the field and "Save". | The new name shows in the list, search and home. With an empty field, the app's own name comes back. | ☐ Pass ☐ Fail |
| 10.5 | "Hide" app D. | D is gone from the list and search, and listed under Settings > "Hidden apps" with "Unhide". | ☐ Pass ☐ Fail |
| 10.6 | Settings > "Favorites order". | The page reads "Tap a favorite, then move it." "Up", "Down" and "Remove" are grey. | ☐ Pass ☐ Fail |
| 10.7 | Tap a favorite, then use "Up", "Down" and "Remove". | A tapped favorite is underlined and "Remove" turns black ("Up" and "Down" are grey at the ends of the list). It stays selected, so you can keep moving it. Home follows the new order; a removed favorite leaves home. | ☐ Pass ☐ Fail |
| 10.8 | Long-press a favorite on home. | The menu opens over a dimmed home with "Move" first, then "Remove from favorites", "Rename", "Hide", "App info", "Uninstall" (only for apps you installed) and "Cancel". | ☐ Pass ☐ Fail |
| 10.9 | Tap "Move". | The favorite is underlined, the status line reads "Moving <app>", the LAN icon and the footer note are hidden, and "Up", "Down" and "Done" sit at the bottom centre. Long-presses do nothing. | ☐ Pass ☐ Fail |
| 10.10 | Tap "Up" and "Down", with enough favorites for 2 pages. Carry the favorite across a page boundary. | The favorite moves one place per tap and the page follows it. "Up" is grey on the first favorite and "Down" on the last. | ☐ Pass ☐ Fail |
| 10.11 | Move a favorite one place, then at once force stop the launcher (`adb shell am force-stop com.elvisgastelum.einklauncher`) and press Home. | The favorite is in its new place: each step is saved when you tap it. | ☐ Pass ☐ Fail |
| 10.12 | Start a move and tap "Done". Then start another and press Back. Then start another and tap a different app. | Each one ends the move. Home returns to normal, and the tap on the other app launches nothing. | ☐ Pass ☐ Fail |
| 10.13 | Settings > "Layout", pick "Left", then "Centered". | The pop-up lists "Left" and "Centered". Rows on home and in the list show just the name: left aligned, or centred. There are no circles. | ☐ Pass ☐ Fail |
| 10.14 | With enough favorites for 2 pages, go to page 2 of home. Long-press a favorite, tap "Rename" so the keyboard comes up, then tap "Cancel" twice (back to the menu, then closed). | Behind the menu, home keeps the same page dots, stays on page 2 and shows the same favorites, both while the keyboard is up and after the menu closes. | ☐ Pass ☐ Fail |

## 11. Screen refresh

| # | Step | Expected | Result |
|---|---|---|---|
| 11.1 | Set "Refresh flash: Off". Page through the list and Settings for a while. | No automatic flash. | ☐ Pass ☐ Fail |
| 11.2 | With "Refresh flash: Off", double tap on home. | The screen flashes once. | ☐ Pass ☐ Fail |
| 11.3 | Set "Refresh flash: On". On the "Flash every" row, tap "−" until it reads "3 page turns" (the row loses " (default)"). Flip pages in the all-apps list. | After the first flash, exactly every 3rd page flip flashes. | ☐ Pass ☐ Fail |
| 11.4 | With refresh flash still on, stay on home. Right after the clock's minute changes, make the status line change at least 3 times before the next minute (send and dismiss notifications). | No flash while the clock shows the same minute: status line changes do not count toward the flash. | ☐ Pass ☐ Fail |

Count flashes in the all-apps list, not on home: each clock minute change, page flip and switch between home and the list counts toward the next flash. The count starts again at zero after every restart.

## 12. Privacy

| # | Step | Expected | Result |
|---|---|---|---|
| 12.1 | Settings > "About & licences". | "E-Ink Launcher · Version …" matches the build, and the text reads "No internet access. LAN sharing uses your Wi-Fi only until you stop it or 30 minutes pass with no computer connected. No analytics or crash reporting." | ☐ Pass ☐ Fail |
| 12.2 | Tap "Privacy" and page to its end. | The text says: your settings, favorites, hidden apps, custom app names, footer note and tasks stay on this phone only; the launcher never connects to the internet and has no analytics or crash reporting; LAN sharing works only while sharing is on, behind a PIN that changes every time, never over mobile data, and reaches only shared storage and the number of open and today's tasks; it keeps running when the phone locks or you leave its screen, with a notification that never shows the PIN, and stops on Stop sharing, after 30 minutes with no computer connected, or when the phone loses Wi-Fi; the connection is not encrypted (plain HTTP), so share only on a Wi-Fi you trust; All files access is off until you turn it on; LAN sharing may ask for location access only to show the Wi-Fi network's name on its screen, and the launcher reads no location and never stores or sends the name; on Android 17 and later, Start sharing also asks for the Nearby devices permission, used only so computers on the Wi-Fi can reach the phone while sharing; notification access is used only to know which apps have notifications and how many. | ☐ Pass ☐ Fail |
| 12.3 | Android Settings > Apps > E-Ink Launcher > Permissions. | Nothing is allowed, except All files access if you turned it on for LAN sharing (Android may list it under Files or under Special app access), Location if you allowed it for the Wi-Fi name on the LAN sharing screen (only while using the app, never all the time), and on Android 17 and later Nearby devices if you allowed it for LAN sharing. No camera, microphone, contacts, phone or SMS permission is listed. Android's recent location access may list the launcher after the LAN sharing screen showed the Wi-Fi name; that is Android counting the name, not a location read. | ☐ Pass ☐ Fail |

## 13. Settings and pop-ups (redesign)

| # | Step | Expected | Result |
|---|---|---|---|
| 13.1 | Open Settings, then tap "Display". | Settings lists six rows, in this order: "Display", "Home", "Gestures", "Notifications", "LAN sharing" and "More", with no upper-case group headers. "Close" sits at the right of the title "Settings". "Display" opens a page titled "Display" with "Back" at its right and only the Display rows listed under Before you start. | ☐ Pass ☐ Fail |
| 13.2 | Tap "Text size". | A pop-up titled "TEXT SIZE" lists "S", "M", "L" and "XL", with the current one underlined. | ☐ Pass ☐ Fail |
| 13.3 | Tap "L". | The pop-up closes and the row reads "Text size: L". Text on every screen is larger. Set it back to "M". | ☐ Pass ☐ Fail |
| 13.4 | Tap "Theme". | A pop-up lists "Light" and "Dark", with the current one underlined. Tapping one saves it and closes the pop-up. | ☐ Pass ☐ Fail |
| 13.5 | Tap "Typeface" and pick each choice in turn. | The pop-up lists "Inter", "Public Sans", "Atkinson Hyperlegible" and "System", with "Inter" the default. Text on every screen changes to the chosen typeface. Set it back to "Inter". | ☐ Pass ☐ Fail |
| 13.6 | Tap "Clock". | A pop-up lists "Automatic", "12 h" and "24 h". | ☐ Pass ☐ Fail |
| 13.7 | Press Back, tap "Home", then "Layout". | A pop-up lists "Left" and "Centered". | ☐ Pass ☐ Fail |
| 13.8 | Tap "Tasks on home". | A pop-up lists "Off", "All", "Today", "This week", "This sprint (2 weeks)" and "This month". The default is "This week". | ☐ Pass ☐ Fail |
| 13.9 | Open any pop-up, then tap "Cancel". Do it again with Back, and again by tapping the dimmed screen. | Each one closes the pop-up and changes nothing. | ☐ Pass ☐ Fail |
| 13.10 | Press Back, tap "Display", then "Date" and "Refresh flash". | Each switches On or Off with one tap and opens no pop-up. Set both back. | ☐ Pass ☐ Fail |
| 13.11 | Press Back. Open each of the other sections in turn, pressing Back after each. | Each page is titled with its section's name and holds only that section's rows, as listed under Before you start. Every setting appears in exactly one section. Back returns to the list of sections. | ☐ Pass ☐ Fail |
| 13.12 | In "More", open "Hidden apps" and press Back. | Back returns to the section the page was opened from, not to the list of sections. | ☐ Pass ☐ Fail |
| 13.13 | On the list of sections, press Back. | Settings closes and the screen it was opened from shows. | ☐ Pass ☐ Fail |
| 13.14 | Open "More" > "About & licences". Open a licence and swipe left to right. Then swipe left to right on "About & licences" and long-press empty space. | The first swipe returns to "About & licences". The second returns to "More", and the long-press shows the list of sections. | ☐ Pass ☐ Fail |
| 13.15 | Press Back until Settings closes and open Settings again. Then open "More", long-press empty space (the list of sections shows), swipe left to right (home shows) and open Settings again with a long-press on home. | Settings opens on the list of sections both times. | ☐ Pass ☐ Fail |
| 13.16 | Press Back until the list of sections shows, tap "Gestures", then "Haptic feedback". | The first row of the Gestures page is "Haptic feedback: Light", above the grey map lines. Its pop-up lists "Off", "Light" and "Strong", with "Light" underlined. Tapping "Strong" saves it, closes the pop-up and the row reads "Haptic feedback: Strong". The grey map lines below do nothing when tapped. Set it back to "Light". | ☐ Pass ☐ Fail |

## 14. Tasks

| # | Step | Expected | Result |
|---|---|---|---|
| 14.1 | On home, swipe left to right. | Tasks opens on Inbox, with the title "Inbox ▾", "⋯" and "Close", a field with the hint "Add a task" and a button "Add", and the tabs "All", "Today" and "This week". | ☐ Pass ☐ Fail |
| 14.2 | Look at "Add" with an empty field, then type only spaces, then type some text. | "Add" is grey while the field is empty or has only spaces, and black once there is text. | ☐ Pass ☐ Fail |
| 14.3 | On "All", tap the field and add "Call dentist" with "Add". Add "Water plants" with the keyboard's Done key. Then tap the field, type a few letters and press Back (on the phone the first Back closes the keyboard, the next one ends adding). | While the field is in use, the tabs, "Close" and the "Completed · N ›" bar are hidden and the list sits right under the field. "Add" or Done adds the task, clears the field, closes the keyboard and brings the tabs, "Close" and the bar back. The list shows the page that holds the new task. The tasks have no due date line. Back also brings them back and keeps the typed text in the field. | ☐ Pass ☐ Fail |
| 14.4 | On "Today", add "Pay rent". Then on "This week", add "Book trip". | "Pay rent" has the due line "Today". "Book trip" is due on the last day of the week, by the phone's first day of the week (for example "Sat, Dec 12" when weeks start on Sunday, "Sun, Dec 13" when they start on Monday). It stays on "This week" and shows on "Today" only on that day. | ☐ Pass ☐ Fail |
| 14.5 | Look at each tab. | "Today" shows tasks due today plus overdue ones. "This week" shows overdue tasks and tasks due by the end of the week. "All" shows every open task. | ☐ Pass ☐ Fail |
| 14.6 | Go to "This week", tap "Close", then open Tasks again. | Tasks opens on "This week": the last tab used is remembered. | ☐ Pass ☐ Fail |
| 14.7 | Give tasks different priorities (step 14.17) and look at the list. | "! High" tasks come first with a "! " before the text, then Medium, then Low in grey. | ☐ Pass ☐ Fail |
| 14.8 | Give tasks dates (steps 14.14 to 14.16), including one in the past, one later this week and one in a later week. | The due line reads "Overdue · Dec 8" for a past date, "Today", "Sat, Dec 12" for a later day this week, and "Dec 20" after that. | ☐ Pass ☐ Fail |
| 14.9 | Tap a task row. | The task completes and leaves the list. "Completed · N ›" at the bottom goes up by one. | ☐ Pass ☐ Fail |
| 14.10 | Complete every task on a tab. | The tab reads "Nothing to do." and "Type above to add a task." The "Completed · N ›" bar stays. | ☐ Pass ☐ Fail |
| 14.11 | Long-press a task. | A menu opens titled with the task's text, with "Edit", "Move", "Set date", "Priority" and "Delete" in semibold, as large as the items of the app menu, and "Cancel". | ☐ Pass ☐ Fail |
| 14.12 | Tap "Edit". | The task's text is back in the field, and the button reads "Save". Change the text and tap "Save": the task shows the new text. Back instead leaves the task as it was. | ☐ Pass ☐ Fail |
| 14.13 | Tap "Move" on a task. | The screen reads `Moving "<task>"`, the task's text is underlined (not its due line), and "Up", "Down" and "Done" sit at the bottom. The field, the tabs, "Close" and the Completed bar are hidden. "Up" and "Down" move the task only within its priority group and are grey at its ends. "Done", or a tap on a row, ends the move. | ☐ Pass ☐ Fail |
| 14.14 | Tap "Set date" on a task. | A pop-up titled "Due date" lists "Today", "Tomorrow", "Next Monday", "Pick a date…" and "No date", with the current one underlined. Picking one sets the date, or removes it for "No date". | ☐ Pass ☐ Fail |
| 14.15 | Tap "Pick a date…". | A month page titled "Due date" opens with "Back". "‹" and "›" change the month, and so does a swipe up (next) or down (previous). Today is underlined and the chosen day is filled. | ☐ Pass ☐ Fail |
| 14.16 | Tap a day, then the main button. Then open the page again and tap "Clear". | The main button reads "Set <date>" (for example "Set Sat, Dec 12") and sets that date. "Clear" removes the date. "Back" changes nothing. | ☐ Pass ☐ Fail |
| 14.17 | Tap "Priority" on a task. | A pop-up titled "Priority" lists "! High", "Medium" and "Low" (grey), with the current one underlined. New tasks are Medium. A changed priority moves the task to the end of its new group. | ☐ Pass ☐ Fail |
| 14.18 | Tap "Delete" on a task. | A confirmation asks "Delete this task?" with `"<task>" is deleted from the phone.`, "Cancel" and "Delete". "Cancel" keeps the task; "Delete" removes it. | ☐ Pass ☐ Fail |
| 14.19 | Tap "Completed · N ›". | The "Completed" page opens with "Back". Done tasks are struck through and grey, each with a line "Done today", "Done yesterday" or "Done Dec 1". | ☐ Pass ☐ Fail |
| 14.20 | Tap a done task. | It is restored to the list, with the date and priority it had. | ☐ Pass ☐ Fail |
| 14.21 | Long-press a done task. | A menu with "Restore", "Edit" and "Delete" in semibold, as large as the items of the app menu, and "Cancel". | ☐ Pass ☐ Fail |
| 14.22 | Tap "Clear list" with 2 done tasks, then with 1. With none, look at it. | With none, "Clear list" is grey. Otherwise it asks "Clear 2 completed tasks?" with "They are deleted from the phone.", or "Clear 1 completed task?" with "It is deleted from the phone.", and "Cancel" and "Clear". "Clear" deletes the done tasks. | ☐ Pass ☐ Fail |
| 14.23 | Look at the auto clear row on the Completed page. Tick its box, then untick it. | A box with "Auto clear after 7 days ›". Auto clear is off by default. Ticking the box turns it on and deletes at once the done tasks older than the delay; newer done tasks and open tasks stay. Unticking turns it off and deletes nothing. | ☐ Pass ☐ Fail |
| 14.24 | Tap the text "Auto clear after 7 days ›". | A pop-up titled "Clear completed tasks after" lists "1 day", "2 days", "5 days" and "7 days". Picking a delay turns auto clear on, the text shows it, and done tasks older than that delay are deleted at once. | ☐ Pass ☐ Fail |
| 14.25 | With auto clear on, complete a task and wait until it has been done for the delay (do this over 2 days with "1 day"). Force stop the launcher, press Home, and open Tasks. | The task is gone from the Completed page: auto clear runs when the app starts and when Tasks opens. | ☐ Pass ☐ Fail |
| 14.26 | Settings > "Tasks on home": pick each period in turn, with open tasks that match. | The status line ends with "4 tasks" (or "1 task") for "All", "2 today", "3 this week", "4 this sprint" or "9 this month". Overdue tasks always count. At 0 tasks, or with "Off", no count shows. | ☐ Pass ☐ Fail |
| 14.27 | Tap the task count on home with "Tasks on home: Today", then "This week", then "This month". | Tasks opens on "Today", on "This week", and on "All". Any other period also opens "All". | ☐ Pass ☐ Fail |
| 14.29 | Force stop the launcher, press Home and open Tasks. | Every open task and every done task is still there, in the same order, with the same priority and date. | ☐ Pass ☐ Fail |
| 14.30 | With a hardware keyboard (or `adb shell input keyevent 66`), tap the field, type "Buy milk" and press Enter. Tap the field again and press Enter with it empty. Then long-press a task, tap "Edit", change the text and press Enter. | Enter does what the keyboard's Done key does: "Buy milk" is added, the field empties and loses the cursor, the keyboard closes and the tabs, "Close" and the "Completed · N ›" bar come back. No line break is typed. With the field empty, Enter does nothing and the keyboard stays up. Enter saves the edit and ends it the same way. | ☐ Pass ☐ Fail |
| 14.31 | Tap the title "Inbox ▾". | A pop-up headed "PROJECT" lists "All projects", then every project, then "+ New project", and "Cancel". Each row ends with how many of its items are still open, 0 included; "All projects" counts every open item. The current project is underlined. With more projects than fit, "More" shows the next rows and then the first again. "Cancel" or Back closes it without a change. | ☐ Pass ☐ Fail |
| 14.32 | Tap "+ New project". Look at "Create", type a name, then tap each type in turn. Tap "Back" once; then make one project of each type. | The page "New project" has "Back", a "NAME" field and the "TYPE" rows "Simple list", "Shopping", "Checklist", "Habit tracker", "To-do" and "Development project", with "Simple list" underlined first. The line under them explains the picked type (for example "Shopping: items by aisle, an amount, and Clear checked."). "Create" is grey while the name is empty or only spaces. "Back" makes nothing. "Create" makes the project and opens it: the title reads "<name> ▾". | ☐ Pass ☐ Fail |
| 14.33 | Open a Simple list project. Add three items, tap one, then tap it again. Long-press an item. | The field reads "Add to <name>". There are no tabs, no due lines and no "Completed · N ›" bar. A tapped item is ticked, struck through and grey, below the open ones; tapping it again unticks it. The menu holds only "Edit" and "Delete". No other type shows this list now: each has its own screen (Development: 14.41–14.47, Habit tracker: 14.48–14.55, Checklist: 14.56–14.60, Shopping: 14.61–14.66). | ☐ Pass ☐ Fail |
| 14.34 | Tap "⋯", then "Rename". Change the name and tap "Save". Open it again and tap "Back". | The menu is titled with the project's name and holds "Rename", "Change type" and "Delete" (a Checklist's also holds "Set date", "Groups" and "Reset" before "Delete", and a Shopping list's "Clear checked", while something is ticked, and "Aisles"). The page "Rename project" shows the current name; "Save" (grey while empty) renames it and the title follows; "Back" changes nothing. | ☐ Pass ☐ Fail |
| 14.35 | In Inbox, with dated, "! High" and done tasks, tap "⋯" > "Change type" > "Simple list". Then "⋯" > "Change type" > "To-do". | The "Type" pop-up lists the six types with the current one underlined. As a Simple list, Inbox shows its items with boxes only (the done ones ticked below). Back as To-do, every date, priority mark, tab and the Completed page are back exactly as before. | ☐ Pass ☐ Fail |
| 14.36 | Tap "⋯" > "Delete" on a project with 3 items; tap "Cancel". Then delete it. Then delete an empty project. | It asks "Delete this project?" with `"<name>" and its 3 items are deleted from the phone.` (`"<name>" is deleted from the phone. It holds no items.` for an empty one), "Cancel" and "Delete". "Cancel" keeps everything. "Delete" removes the project and its items only, and Tasks shows the first To-do project. After deleting every project, Tasks shows "All projects ▾" with "No projects yet." | ☐ Pass ☐ Fail |
| 14.37 | Tap the title > "All projects". Tap one item. | Every open item of every project, each with its project's name under it; done items are not listed. Tapping an item completes it. There is no field and no "⋯". | ☐ Pass ☐ Fail |
| 14.38 | Open a Simple list, then "Close", then open Tasks again. | Tasks opens on the first To-do project (Inbox), not on the list used last. | ☐ Pass ☐ Fail |
| 14.39 | Set "Tasks on home: All" and start with no open tasks. Add a task due today to Inbox and an item to a Simple list project. Look at the count on home and at the LAN hub's Tasks line. Then change the Simple list's type to To-do and look again. | First home shows "1 task" and the hub "1 open · 1 today": the Simple list item does not count. After the change home shows "2 tasks" and the hub "2 open · 1 today". | ☐ Pass ☐ Fail |
| 14.40 | With auto clear on, tick an item in a Simple list and leave it done for longer than the delay, then open Tasks. | The ticked item is still there: auto clear only clears To-do projects. | ☐ Pass ☐ Fail |
| 14.41 | Make a Development project named Work and add "Plan", "Build" and "Ship". | The field reads "Add to Work", with the tabs "All", "Epics", "Today" and "This week" under the title, "All" underlined, and no "Completed · N ›" bar. Each new task is under "TO DO" with an empty box, and "Backlog · 0 ›" is the last row. | ☐ Pass ☐ Fail |
| 14.42 | In Work, tap the box of "Build" once, the box of "Ship" three times, then the box of "Ship" again. | The list shows "IN PROGRESS" ("Build", a half box), "TO DO" ("Plan") and "DONE" ("Ship", a filled box, struck through and grey), in that order, with no Backlog section. Each tap moves a task one state forward: To do → In progress → In review → Done. The last tap changes nothing. | ☐ Pass ☐ Fail |
| 14.43 | Set "Plan" to High priority (long-press its name, "Priority") and give "Build" a second In progress task of Low priority. | Inside each section High comes first ("! Plan"), then Medium, then Low (grey). | ☐ Pass ☐ Fail |
| 14.44 | Tap the box of "Plan". | An Undo bar at the bottom reads "Plan → In progress" with "Undo". It stays until the next action: a tap on another box replaces it, and Add, a menu, the title, ⋯ or the Backlog row closes it. "Undo" puts "Plan" back under "TO DO" and closes the bar. Undo after moving a Done task back also puts back its done time. | ☐ Pass ☐ Fail |
| 14.45 | Long-press the box of "Plan", and separately long-press its name. | The box opens "MOVE TO" with Backlog, To do, In progress, In review and Done, the current one underlined; picking one moves the task there with the Undo bar. A long-press on the name opens the task menu: "Start task" ("Pause" for the running task, see 14.80), "Move to…" (the same pop-up), "Effort…", "Epic…" (see 14.97), "Edit", "Set date", "Priority", "Delete". | ☐ Pass ☐ Fail |
| 14.46 | Pick "Backlog" for "Plan", then tap "Backlog · 1 ›". Add "Try a serif font" there. Tap the dashed box of "Plan". Press "Back", then open the Backlog again and use the system Back. | The Backlog page reads "Backlog" with "Back" and "Add to Backlog". Its tasks are under "NO EPIC" (with epics, see 14.98) with dashed boxes, in priority order. An added task stays on the Backlog page. The tapped task leaves the page, with the Undo bar there, and shows under "TO DO" on the list. Both Backs return to the list, where the row counts the Backlog tasks. | ☐ Pass ☐ Fail |
| 14.47 | Change Work's type to Simple list, tick and untick an item, then change it back to Development project. | As a Simple list every item shows with a plain box, done ones ticked. Back as a Development project every task is in the state and has the planned effort it had. Home's count and the LAN hub's counts never include Work's tasks. | ☐ Pass ☐ Fail |
| 14.48 | Make a Habit tracker project and open it. | The field reads "Add a habit". With no habits it shows "No habits yet." and "Type above to add a habit.". The title and "⋯" work as in any project. | ☐ Pass ☐ Fail |
| 14.49 | Type "Read 20 pages" and tap "Add". Tap "Back". Do it again and tap "Create". | The page "New habit" has "Back", a "NAME" field holding "Read 20 pages", and the rows "Kind" ("Yes or no"), "How often" ("Every day") and "Group" ("None"); each opens a choice pop-up. "Back" (or the system Back) makes nothing. "Create" goes back to the list, which starts with today's line (for example "Saturday · 0 of 1 done today") and shows "Read 20 pages" with an empty box, today's square outlined (the days before the habit stay blank) and "0-day streak". | ☐ Pass ☐ Fail |
| 14.50 | Make "Water": "Kind" > "Count", look at "Create", type 8 under "TARGET A DAY", "Group" > "Morning", then "Create". Tap Water's box three times. | "Create" stays grey until a target from 1 to 9999 is typed. A "MORNING" header sits above Water, after the habits with no group. Each tap adds one: "1/8", "2/8", "3/8"; the box is half filled until the count reaches 8, then full. On Water's first day the line reads "Average 0 a day" until today reaches 8. The average covers this month's scheduled days from the habit's start: each past day counts with whatever its count was, today counts only once it reaches 8, and it starts again on the 1st. | ☐ Pass ☐ Fail |
| 14.51 | Make "Run": "How often" > "Days", look at "Create", then pick Monday, Wednesday and Saturday. Make "Meditate": "How often" > "Times a week" > "3 times". | "Create" stays grey until a day is picked; picked days are underlined, in the phone's week order. Run's line reads "Mon, Wed, Sat · 0 weeks in a row" and Meditate's "0 of 3 times this week". | ☐ Pass ☐ Fail |
| 14.52 | Tap the box of "Read 20 pages", then tap it again. Over three days, tick it every day. | One tap ticks today (full box, today's square black); a second unticks it. After three days in a row the line reads "3-day streak". Today's line counts the habits due today and the done ones: a "Days" habit only on its days, a times-a-week habit until its times are met. | ☐ Pass ☐ Fail |
| 14.53 | Tick "Run" on each of its days (Monday, Wednesday, Saturday) for a full week and on no other day. | The days between are light grey squares (days off) and never break it: after the week the line reads "1 week in a row". A missed Monday, Wednesday or Saturday leaves an empty square and the row starts again. | ☐ Pass ☐ Fail |
| 14.54 | "⋯" > "Change type" > "To-do" and add "Buy milk", then back to "Habit tracker". Then "⋯" > "Delete" on the project with 2 habits and that item. | As To-do the habits are hidden; back as Habit tracker every habit, tick and line is back as before, and "1 list item hidden · Change type to see them" sits above the habits as plain text, not a button (with 2 items "2 list items hidden · Change type to see them"; with none, no line). Delete asks `"<name>" and its 3 items are deleted from the phone.`; "Delete" removes the project, its item, its habits and every day of their history. | ☐ Pass ☐ Fail |
| 14.55 | Force stop the launcher and open the Habit tracker project again. Look at home's count and the LAN hub's Tasks line. | Every habit and every ticked day is still there. Habits do not change the task count; home's status line and the hub's Tasks line end with the habits left today (for example "2 habits left"). | ☐ Pass ☐ Fail |
| 14.56 | Make a Checklist project "Lisbon trip". Tap "⋯" > "Groups", type "Before you go" and tap "Create"; add "Book the hotel". Then "⋯" > "Groups" > "New group…", make "Pack" and add "Passport" and "Charger". | Without a group the field reads "Add to Lisbon trip", and "Groups" opens the page "New group" ("Back", a "NAME" field and "Create", grey while the name is empty or only spaces; "Back" makes nothing). After each "Create" the field reads "Add to <group>" and Add puts the step in that group. Steps show under their group's name in capitals ("BEFORE YOU GO", then "PACK"), in the order the groups were made; steps with no group come first, under no name. | ☐ Pass ☐ Fail |
| 14.57 | Tap "⋯" > "Groups", then "Before you go", and add "Check in online". Close Tasks, open it again and go back to the checklist. | The menu holds "Rename", "Change type", "Set date", "Groups", "Reset" and "Delete". The pop-up "ADD STEPS TO" lists the groups in order, the group used last underlined, then "New group…" (with more than five groups, "More" shows the next ones). After "Before you go" the field reads "Add to Before you go" and the new step lands under "BEFORE YOU GO"; it still reads so after reopening. | ☐ Pass ☐ Fail |
| 14.58 | Tick "Passport" and look at the line under the title. Then "⋯" > "Set date" > "Pick a date…", choose the day a week from today and set it. Then "⋯" > "Set date" > "No date". | The ticked step is struck through and grey and stays in its place in its group. The line reads "1 of 4 done"; with the date, for example "Sat, Dec 19 · in 7 days · 1 of 4 done" ("today" and "tomorrow" on those days, "3 days ago" once it has passed). "No date" leaves "1 of 4 done". | ☐ Pass ☐ Fail |
| 14.59 | With two steps ticked, tap "⋯" > "Reset" and "Cancel"; then "⋯" > "Reset" > "Reset". | It asks "Reset this checklist?" with `Every step of "Lisbon trip" is unticked. Nothing is deleted.`, "Cancel" and "Reset". "Cancel" changes nothing. "Reset" unticks every step of this checklist: each stays, in its group and place, and the line reads "0 of 4 done". Ticked items of other projects stay ticked. | ☐ Pass ☐ Fail |
| 14.60 | Change the checklist's type to "Simple list", then back to "Checklist". Then delete it. | As a Simple list the group names and the line under the title are gone. Back as a Checklist the groups, each step's group, the date and the group used last are all back. Delete removes the checklist with its groups, date and steps. Checklist steps never count on home or in the LAN hub, and auto clear never clears them. | ☐ Pass ☐ Fail |
| 14.61 | Make a Shopping project "Groceries". Add "Bananas", "Milk" and "Rye bread". Long-press "Bananas" > "Aisle" > "Produce". Long-press "Milk" > "Aisle" > "Dairy", then "Amount", type 2 and tap "Save". | The field reads "Add to Groceries". The item menu holds "Edit", "Amount", "Aisle" and "Delete". The "Aisle" page lists "No aisle", then "Produce", "Dairy", "Bakery", "Meat & fish", "Frozen", "Pantry", "Drinks" and "Household", with the item's own aisle underlined. The list shows "PRODUCE" over "Bananas", "DAIRY" over "Milk" with "×2" at the right end of its row, then "OTHER" over "Rye bread". Saving a blank amount removes the "×2". | ☐ Pass ☐ Fail |
| 14.62 | Tap "Milk". Then tap it again. | Tapped once, "Milk" is ticked, struck through and grey under "IN THE CART" at the bottom. Tapped again, it goes back under "DAIRY". | ☐ Pass ☐ Fail |
| 14.63 | Tick "Milk" and "Bananas". Tap "⋯" > "Clear checked", then "Cancel". Then tap "⋯" > "Clear checked" > "Clear". Tap "⋯" again. | The menu holds "Rename", "Change type", "Clear checked", "Aisles" and "Delete". It asks "Clear 2 checked items?" with "They leave the list and come back as suggestions.", "Cancel" and "Clear". "Cancel" keeps the items. "Clear" removes only the ticked items of this list; ticked items of another Shopping list stay. With nothing ticked, the menu has no "Clear checked". | ☐ Pass ☐ Fail |
| 14.64 | After 14.63, type "mi" in the field and tap the suggestion. Then type "ba", and then "mi" again. Then tap "Milk" to tick it, type "mi" and tap the suggestion. | Under the field, "mi" offers "Milk ×2 · Dairy". Tapping it adds "Milk" with "×2" under "DAIRY" and empties the field. "ba" offers "Bananas · Produce". "mi" now offers nothing, because "Milk" is already on the list. With "Milk" ticked, "mi" offers "Milk ×2 · Dairy" again; tapping it unticks that "Milk", back under "DAIRY" with "×2", and adds no second one. | ☐ Pass ☐ Fail |
| 14.65 | Tap "⋯" > "Aisles". Tap "Add aisle", type "dairy", then change it to "Pet food" and tap "Add". Tap "Pet food" > "Move up". Then tap "Pet food" > "Rename", type "Produce", then change it to "Pets" and tap "Save". Tap "Dairy" > "Delete" > "Delete". Tap "Back". | The "Aisles" page lists the aisles in order, with "Add aisle" at the bottom. "Add" is greyed while the name is "dairy", and "Save" while it is "Produce": both are already listed. "Pet food" is added last, moves above "Household" and is renamed "Pets". Deleting "Dairy" asks first. After it, "Milk ×2" shows under "OTHER" and its "Aisle" page has "No aisle" underlined; once ticked, typing "mi" offers "Milk ×2" without the aisle. The list follows the new aisle order. | ☐ Pass ☐ Fail |
| 14.66 | In "Groceries", with amounts and aisles set, tap "⋯" > "Change type" > "Simple list". Then change it back to "Shopping". Then delete the project. | As a Simple list, there are no headings and no "×2". Back as Shopping, every aisle, amount and suggestion is as it was. Deleting the project removes its items, its aisles and its suggestions. | ☐ Pass ☐ Fail |
| 14.67 | Set "Tasks on home: Today" with no other open tasks. Have one Inbox task due today, one Development task due today, one Development task due today moved to Done, and one item due today in each of a Simple list, a Shopping list and a Checklist. Look at the count on home and at the LAN hub's Tasks line. | Home shows "2 today" and the hub "2 open · 2 today": To-do and Development tasks count; the done task and the Simple list, Shopping and Checklist items do not. | ☐ Pass ☐ Fail |
| 14.68 | In a Habit tracker, have an every-day habit not ticked today, a habit whose days do not include today, a "3 times a week" habit already done 3 times this week but not today, and a count habit with a target of 8 at 3 today. Look at home and at the hub. Then tick the every-day habit, bring the count habit to 8, and set "Tasks on home: Off". | First home's status line ends with "2 habits left" and the hub's Tasks line with " · 2 habits left" (only "2 habits left" when no task is open). After the tick both read "1 habit left"; at 8 the habits part goes away. With Off, home shows neither the count nor the habits. | ☐ Pass ☐ Fail |
| 14.69 | In Work, tap the name of "Plan". Press "Back", tap the name again and use the system Back. Then tap a task's name in Inbox and in a Simple list project. | The task page opens: "Work" at the top with "Back" at its right, then "Plan" in large type. (A task in an epic reads "Work › Hub launch" there.) Under "STATE" five boxes, "Backlog" (dashed), "To do", "In prog." (half filled), "Review" (a dot) and "Done" (filled), with the task's state underlined. Under "PLANNED EFFORT" the chips 1, 2, 3, 5, 8 and 13, none filled. Under "DUE · PRIORITY" "No date · Medium". Both Backs return to the list. In every other project type a tap on a task's name does what it did before. | ☐ Pass ☐ Fail |
| 14.70 | On the task page of "Plan", tap "Review", then "Done", then "Undo". Then tap "Review" and press "Back". | Each tap moves the task to that state and underlines it, with the Undo bar at the bottom of the page ("Plan → Done"). Done gives the task its done time, as on the list, and "Undo" puts back the state and done time it had. Leaving the page closes the Undo bar. | ☐ Pass ☐ Fail |
| 14.71 | On the task page, tap the chip "5", then "8", then "8" again, then "3". Press "Back". | The tapped chip is filled black with white text and is the task's planned effort; tapping the filled chip again clears it (no chip filled). On the list the row ends with the effort as a boxed number ("3"); a task with no effort shows none. The Backlog page shows it the same way. | ☐ Pass ☐ Fail |
| 14.72 | On the task page, tap the due date ("No date") and pick "Tomorrow". Tap it again, then "Pick a date…", then "Back". Tap the priority ("Medium") and pick "! High". | The "Due date" and "Priority" pop-ups are the ones the task menu opens. The page shows the new date and "High". "Back" on the month page returns to the task page. | ☐ Pass ☐ Fail |
| 14.73 | Long-press the name of "Plan" and tap "Effort…". Pick "5 pts". Open it again and pick "5 pts" again. Force stop the launcher and open Work. | The pop-up "EFFORT" lists "1 pt", "2 pts", "3 pts", "5 pts", "8 pts" and "13 pts", the current one underlined. Picking one sets it and the row shows "5"; picking the underlined one clears it. A planned effort is still there after the restart. | ☐ Pass ☐ Fail |
| 14.74 | At "Text size: XL", give "Plan" a long name (three lines on the page) and open its page. Tap "Review" so the Undo bar shows. When the page shows dots at the right, page through by swipe and by the dots. Then go back to "Text size: M" and open the page again. | At XL the states are in a row of three and a row of two, every label in full; the chips are in one row, or in two rows of three when one row would cut them. When the page does not fit, it pages like the list: "Work" and "Back" are on every page, and the name, the states, the chips, "TIME SPENT" and "DUE · PRIORITY" are each whole on one page. Every box, chip, the date and the priority can be tapped on its page, none cut off or under the Undo bar, and a tap that hides or brings back the Undo bar keeps what was tapped in view. Sideways swipes and a long-press on an empty spot do what they do on the task list. At M with a one-line name the five states share one row. | ☐ Pass ☐ Fail |
| 14.75 | In the Habit tracker of 14.49 to 14.53, tap the name "Read 20 pages" (not its box). Tap "Done today", then "✓ Done today". Tap "Back", open it again and use the system Back. Then open "Run". | The page reads "Read 20 pages" with "Back", "Every day · since <its first day>", and three numbers: "STREAK", "BEST", and this month's name ("DECEMBER") with the done days out of the habit's days so far ("10/11"; today counts once done). Under them is the heat map: a column per week for 26 weeks, the phone's first weekday at the top, month names over the weeks, today's square outlined; done days black, missed days empty, nothing before the habit started or after today. Then "Done in 6 months" and "Most often". "Done today" ticks today (its square turns black and the button reads "✓ Done today"); a second tap unticks it. Both Backs return to the list. "Run" counts "WEEK STREAK" and "BEST" in weeks, its days off are light grey, and its key reads "missed", "done", "day off". Nothing scrolls or animates. | ☐ Pass ☐ Fail |
| 14.76 | Open "Water". Tap "+" three times, then "−" once. | The page reads "8 a day · Every day · since <its first day>", today's count as "2 / 8" with "−" and "+", the heat map with the key "Less" to "More", then "This month" (the average a day), "Target met" ("x of y days") and "Streak · best". Each "+" adds one to today and "−" takes one off; "−" is grey at 0. A day's square is light grey from a quarter of the target (2), dark grey from half (4) and black at 8. | ☐ Pass ☐ Fail |
| 14.77 | On a habit started more than 26 weeks ago (or with a day that long ago ticked on its month page), swipe down on its page, then up. | Page dots show at the edge. Swiping down shows the 26 weeks before, with their month names; the numbers above the map stay the same, and today's outline is not on that page. Swiping up comes back to the weeks ending today. A habit started within the last 26 weeks has one page and no dots. | ☐ Pass ☐ Fail |
| 14.78 | On "Read 20 pages", tap the heat map. Tap yesterday, then tap it again. Tap tomorrow. Tap a day before the habit was made. Swipe down, then up. Tap "Back" twice. | The month page reads the month ("December 2026") with "Back", the habit's name, the weekday letters and the month's days: done days black, today outlined, later days grey with no outline. Under it: "Done" ("10 of 11 days"), "Missed" ("Mon 7", or "None"; a times-a-week habit has no "Missed") and "Tap a past day to tick or untick it. Future days do nothing." Yesterday turns black, and the list's squares and streak follow; the second tap clears it. Tomorrow does nothing. A day before the habit was made can be ticked too, and the habit then starts on that day. On a count habit a tap sets the day to its target, and a tap on a done day clears it. Swiping moves between the months from the habit's first month to this month. "Back" returns to the habit's page, then to the list. | ☐ Pass ☐ Fail |
| 14.79 | On the Habit tracker list tap "⋯" > "Year". With more habits than fit, swipe up. Tap "Back". Then open the "⋯" menu of a Simple list project. | The menu holds "Rename", "Change type", "Year" and "Delete". The page "2026" (this year) with "Back" shows each habit's name with its days done this year ("301 days") or, for a count habit, its average a day ("6.1 a day"), over its whole year as small squares: a column per week from the week of 1 January to the week of 31 December, today outlined, nothing after today. Habits that do not fit go on more pages, with page dots. "Back" returns to the list. A Simple list's menu has no "Year". | ☐ Pass ☐ Fail |
| 14.80 | In Work, long-press the name of "Build" (To do) and tap "Start task". Watch the list for two minutes, then lock the phone for five minutes and unlock it. | The menu starts with "Start task". "Build" goes to the top of "IN PROGRESS" with a black tag "0m" after its name. The tag shows the whole minutes spent, changing once a minute with the clock and never showing seconds ("2m", then "7m" after the lock). A tap on a box that moves a task to In progress changes its state only and starts no minutes. | ☐ Pass ☐ Fail |
| 14.81 | Long-press the name of "Plan" and tap "Start task". Then long-press "Build" and "Plan" again. | "Plan" is now the running task: it leads "IN PROGRESS" with the tag "0m". "Build" has no tag and keeps its whole minutes. Build's menu starts with "Start task" and Plan's with "Pause". Only one task shows a tag at a time. | ☐ Pass ☐ Fail |
| 14.82 | Open the page of "Plan". Under "TIME SPENT" tap "−5", "+5", "+5", "Pause", then "Start task". | The part shows the total ("7 min", or "1 h 12 min" past an hour) and, while it runs, "Running since 10:42", which "−5" and "+5" leave as it is unless the total drops below the minutes since 10:42. "Pause" is filled black, and "−5", "+5" and "Set…" are outlined; each is a 48 dp target. "−5" never takes the total below "0 min", and "+5" adds five minutes; the minutes keep counting through both. "Pause" stops the count, and "Start task" shows in its place; "Start task" counts on from the total. | ☐ Pass ☐ Fail |
| 14.83 | Tap "Set…", type 90 and tap "Save". Tap "Set…" again, type 5 and press "Back". | The "Time spent" page, with "Back", shows the task's name, "MINUTES" and a number field holding the current whole minutes. "Save" (or Done on the keyboard) sets the total to 90 minutes and returns to the task page, which reads "1 h 30 min". "Back" returns with nothing changed. | ☐ Pass ☐ Fail |
| 14.84 | With "Plan" running, tap its box to move it to In review, then tap "Undo". Then move it to Done. | In review stops its minutes: the tag goes and the total stays. "Undo" puts it back In progress with the same total and counts on from the moment you tap it: the time between the move and "Undo" is not counted, and its page reads "Running since" that moment. If another task was started meanwhile, "Undo" starts no minutes. Done stops the minutes too. | ☐ Pass ☐ Fail |
| 14.85 | Start "Build", force stop the launcher (or restart the phone), wait three minutes and open Work. | The minutes counted while the launcher was stopped: the tag includes them. Nothing runs in the background, because the start time is stored. | ☐ Pass ☐ Fail |
| 14.86 | Go home while "Build" runs and tap the line under the status line. Press "Back" twice. Pause "Build" and go home again. Then start it and set "Tasks on home: Off". | While a task runs, home shows a thin line between two rules: "▶ Build" at the left and its minutes ("3 min") at the right, changing once a minute. A tap opens Work on Build's page; "Back" returns to Work's list, then home. With no running task home is as before, and home's count and status line never change. With Off, the line is not shown. | ☐ Pass ☐ Fail |
| 14.87 | Make a new Development project "Lab" with the task "Copy". Open its page (it has "0 min"), then tap "Set…", type 72 and "Save". | With no minutes there is no "Spent effort" line. After it, the last line of "TIME SPENT" reads "Spent effort" at the left and "≈ 1 pt" at the right: until 5 finished tasks have effort and time, 1 point is 60 minutes. It changes with the minutes, and is always one of 1, 2, 3, 5, 8 and 13. | ☐ Pass ☐ Fail |
| 14.88 | Finish five more tasks in Lab with planned efforts 8, 3, 2, 5 and 2 and set their times to 400, 200, 80, 80 and 40 minutes: "Idle stop", "Page dots", "Weekly report", "PIN page" and "Clean up". Then open the page of the 72-minute task from 14.87. | The 72-minute task's page now reads "≈ 2 pts". The rate is 800 minutes for 20 points, so 40 minutes a point (each task's time ÷ 40 rounds to its points: 400 to 8, 200 to 5, 80 to 2, 80 to 2, 40 to 1); 72 ÷ 40 is 1.8, nearest to 2. | ☐ Pass ☐ Fail |
| 14.89 | In Lab, tap "⋯" > "Stats". Press "Back", open it again and use the system Back. Then open the "⋯" menu of a Simple list. | The page reads "Lab ›" over "Stats" with "Back", tabs "This month" (underlined) and "By epic"; "Planned 20 pts", "Spent 18 pts" (8+5+2+2+1), "Difference −10%", "Your rate 1 pt ≈ 40 min"; then "FINISHED" and "PLANNED → SPENT" with a line per task finished this month, newest first ("Idle stop" "8 → 8"); last "The rate comes from your last 5 finished tasks that have time." Tasks with no planned effort or no minutes are not listed. Both Backs return to the list. A Simple list's menu has no "Stats". | ☐ Pass ☐ Fail |
| 14.90 | On the Stats page of 14.89, tap "By epic". | The rate, then "NO EPIC" with Planned, Spent and Difference and every finished task of the project, whatever the month. With epics (14.93), every epic has its own group first, in the order they were made ("No finished tasks with effort and time." under one that has none), and "NO EPIC" is last. "Back" returns to the list. | ☐ Pass ☐ Fail |
| 14.91 | In a new Development project open Stats. | "Planned 0 pts", "Spent 0 pts", "Difference –", "Your rate 1 pt ≈ 1 h", "No finished tasks with effort and time this month." and "1 pt is 1 h until 5 finished tasks have effort and time: 0 so far." | ☐ Pass ☐ Fail |
| 14.92 | At "Text size: XL", with a long project name and many finished tasks with long names, open Stats and swipe up. | The page pages like the list, with dots; nothing scrolls. A long name is cut with "…" and its "8 → 13" is always whole. "Back" and the tabs stay on every page. | ☐ Pass ☐ Fail |
| 14.93 | In Work, tap "Epics". Tap "+ New epic", type "Hub launch" and the goal "Edit tasks from a computer", and tap "Create". Add a second epic, "Docs", with no goal. Open "+ New epic" again and press "Back". | Before the first epic the tab reads "No epics yet." with "+ New epic" under it, and it has no add field. "New epic" has a name and "Goal (optional)"; "Create" is grey while the name is blank. Each epic is listed in the order made, with a progress bar and "No points planned · 0 m spent". "Back" makes nothing. | ☐ Pass ☐ Fail |
| 14.94 | Put five tasks in "Hub launch" with "Epic…" in their menus, and give them effort and time: some done, some not, two in the Backlog. Open "Epics" again. | The row reads like "21 of 34 pts · 9 h 40 m spent · ≈ 9 h left", and the bar is filled by the points done. Once every task of an epic is done it reads like "13 of 13 pts · done · 8 h 15 m spent". | ☐ Pass ☐ Fail |
| 14.95 | Tap "Hub launch". Then tap "Backlog · 2 ›", add a task there, and press "Back" twice. | The page reads "Work ›" over "Hub launch" with "⋯" and "Back", then the goal, the bar, Planned, Done, Spent, Left and Total, then only the epic's tasks by state, and "Backlog · 2 ›" last. Left is the points not done × the project's rate, to the nearest hour from one hour up; Total is Spent + Left. With no points planned, Left and Total read "–"; with no points left, Left reads "0 m". The epic's Backlog lists only its tasks, and a task added there joins the epic. "Back" returns to the epic page, then to "Epics". | ☐ Pass ☐ Fail |
| 14.96 | On the epic page open "⋯", pick "Edit", change the name and clear the goal, and tap "Save". Open "⋯" again, pick "Delete", press "Cancel", then "Delete" and confirm. | The new name shows on the page and in "Epics", and the goal line is gone. "Delete" asks "Delete this epic?" and says how many tasks stay, with no epic; "Cancel" changes nothing. After "Delete" the epic is gone, and every task it had is still there with its state, effort, time and date, with no epic. | ☐ Pass ☐ Fail |
| 14.97 | Long-press the name of a task in Work and tap "Epic…". Pick an epic; open it again and pick "No epic"; open it again and pick "New epic…" and create one. Make more than four epics and open it once more. | The menu row shows the task's epic at its right. The pop-up "EPIC" lists "No epic", the epics and "New epic…", the current one underlined; picking one sets it, "No epic" clears it, and a new epic takes the task. With more than four epics "More" turns the pop-up's pages. At large text, a task menu that does not fit also has "More". | ☐ Pass ☐ Fail |
| 14.98 | Put Backlog tasks of two epics and of none in the Backlog, and open it from "All". | A group per epic, in the order made, with its name and its points at the right (no points shown when none are planned), then "NO EPIC" last. | ☐ Pass ☐ Fail |
| 14.99 | Give open tasks today's date, a date this week and none. Tap "Today" and "This week", and add a task on each. Press home and open Work again. | Each tab lists only open tasks due by then (overdue ones too) by state. A task added on "Today" is due today, one added on "This week" at the end of the week. Work opens on "All" again, and Inbox still opens on the tab it was on. | ☐ Pass ☐ Fail |
| 14.100 | At "Text size: XL", with a long epic name, a long goal and many tasks, open "Epics", the epic page and "New epic". | The tabs take a second line when they do not fit, every tab easy to tap. The pages turn with dots; nothing scrolls. Long names wrap or are cut with "…", a goal is cut after five lines (whole under "Edit"), and the numbers are always whole. | ☐ Pass ☐ Fail |
| 14.101 | On a computer, open a Development project with tasks in every state (some with effort, an epic, a running timer, and one done with effort and time). Click "List", then "Board". | The board has the columns "To do", "In progress", "In review" and "Done", each with its count and points. A card shows its effort and epic, the running one its minutes on black, and a done one "planned → spent", such as "3 → 5 pts". "List" shows the same tasks by state as the phone does. There is no tick box and no timer button. | ☐ Pass ☐ Fail |
| 14.102 | Drag a card to "In progress", then to "In review", then to "Done", looking at the phone after each drop. | A dashed "Drop here" box shows where the card lands. The phone shows each new state. "In progress" starts no timer; dropping the running task in "In review" or "Done" stops its minutes and keeps them. | ☐ Pass ☐ Fail |
| 14.103 | Drag a card up and down inside its column, then drag a Low card above a High one. | The card keeps its new place, on the phone too. The Low card lands at the nearest place among the Low cards, and its priority does not change. The running card stays first. | ☐ Pass ☐ Fail |
| 14.104 | Turn JavaScript off in the browser (or use only the keyboard) and open a card's "⋯". Use "Move to", "Up" and "Down", "Edit", "Set date", "Priority" and "Delete". | Everything works as with dragging and as on a To-do project. "Up" and "Down" are there only when a card of the same priority is above or below. | ☐ Pass ☐ Fail |
| 14.105 | Click "Backlog · n ›". Click "To do ›" on a task, then "Close". | The Backlog lists each task with its epic and points, "–" when it has none. The task leaves the Backlog, its number goes down by one, and the task is in "To do" on the board and the phone. | ☐ Pass ☐ Fail |
| 14.106 | Click "Epic: All ▾" and pick an epic. Reorder two cards, then add a task. Pick "All" again. | Only the epic's tasks show, under its goal, its progress bar and Planned, Done, Spent, Left and Total, the same numbers as its page on the phone. The added task is in "To do" and in that epic. With "All", the other tasks are in the same order as before. A project with no epics has no "Epic" menu. | ☐ Pass ☐ Fail |
| 14.107 | Leave the board open on the computer. On the phone move a task to another state, and delete another one. On the computer, without reloading, move each of them. | The computer says the board changed on the phone, or that the task is gone, and nothing is moved. Opening the board again shows the phone's tasks. | ☐ Pass ☐ Fail |
| 14.108 | Leave the board open on the computer. On the phone change the project's type to Simple list. On the computer, without reloading, move a card. Then leave the Simple list open, change the type back to Development project, and add a task without reloading. | Each says "This project's type changed on the phone, so nothing was changed.", and the phone's tasks are as they were. | ☐ Pass ☐ Fail |
| 14.109 | Make the browser window as narrow as a phone, with long task and epic names, and open the board, the list and the Backlog. | The columns stack one under the other, long names wrap inside their cards, and nothing is cut or scrolls sideways. | ☐ Pass ☐ Fail |
| 14.110 | On a computer, open a Development project and look at the tabs. Open a project of every other type. | A Development project has "Board", "List", "Epics" and "Stats", the current one underlined. No other type has "Epics" or "Stats". | ☐ Pass ☐ Fail |
| 14.111 | With epics that have a goal, done and open tasks with effort and time, and a running timer, click "Epics". Open the same epics on the phone. | Each epic, in the order made, has its goal, a progress bar and Planned, Done, Spent, Left and Total with exactly the phone's numbers ("≈ 9 h" left, "0 m" once nothing is left). Its name opens the board with only its tasks. With no epics the page reads "No epics yet." | ☐ Pass ☐ Fail |
| 14.112 | Click "New epic", leave the name blank and click "Create"; then type a name and a goal of two lines and create it. Make a second epic with the same name. Open an epic's "⋯", click "Edit", change its name and clear its goal, and click "Save". | A blank name is refused with "Type the name first." and the typed goal kept. Each epic shows on the phone at once, with the goal's two lines; the repeated name is allowed, as on the phone. Edit changes only that epic, and its tasks keep it. | ☐ Pass ☐ Fail |
| 14.113 | Open an epic's "⋯" and click "Delete", then "Delete". | The dialog reads "Delete this epic?" and, as on the phone, "\"Hub launch\" is deleted from the phone. Its 2 tasks stay, with no epic.". The epic is gone on the phone too, and its tasks stay with no epic. A new epic never takes the deleted one's tasks. | ☐ Pass ☐ Fail |
| 14.114 | Leave "Edit epic" open on the computer. On the phone delete that epic, or change the project's type to To-do. Click "Save" on the computer. | The computer says the epic is no longer on the phone, or that the project's type changed, and nothing is changed. | ☐ Pass ☐ Fail |
| 14.115 | Click "Stats", then "By epic". Open Stats on the phone. | "This month" shows Planned, Spent, Difference, the rate and the month's finished tasks as "planned → spent"; "By epic" a group for each epic, then "No epic". Every number, word and order is the phone's, and nothing on the page changes anything. | ☐ Pass ☐ Fail |

## 15. LAN sharing on the phone

| # | Step | Expected | Result |
|---|---|---|---|
| 15.1 | With sharing off, open Settings > "LAN sharing". | Three rows: "LAN sharing" reads "Off" and opens its screen; "Name" reads "<name>.local" (<name> is the phone's name from Android settings made into a .local name: lowercase, spaces become hyphens, other characters dropped, at most 63 characters, no hyphen at either end; or "eink-launcher" when nothing is left); "All files access" reads "On" or "Off" and opens Android's own page. | ☐ Pass ☐ Fail |
| 15.2 | With All files access off, tap the top-right icon on home. | The screen "LAN sharing" opens with "Back". It reads "To show your files to a computer, the launcher needs All files access." and "Android opens a page with one switch. Turn it on, then come back.", and the main button reads "Allow access". | ☐ Pass ☐ Fail |
| 15.3 | Tap "Allow access", turn the switch on for E-Ink Launcher, and come back. | The screen shows the ready state. If Android's own location dialog also shows, choose "Precise" and "While using the app": the Wi-Fi network's name shows under "WI-FI" without leaving the screen (15.26 to 15.29 check the other answers). In Settings, the row reads "All files access: On". | ☐ Pass ☐ Fail |
| 15.4 | Look at the ready state. | "Share this phone's storage with a computer on the same Wi-Fi." Under the header "WI-FI" the network name when location access is allowed and location is on, otherwise "Connected" (Android gives the name only with precise location access). Under the header "NAME", "<name>.local". "Nothing listens on the network until you tap Start sharing." The main button reads "Start sharing". | ☐ Pass ☐ Fail |
| 15.5 | Before you tap "Start sharing", open in the computer's browser "http://<name>.local", the phone's IP address (Android Settings > Wi-Fi, the connected network's details), and that IP address with ":8080" added. | None of them opens: nothing answers before Start. | ☐ Pass ☐ Fail |
| 15.6 | Tap "Start sharing". | Under the header "ON YOUR COMPUTER, OPEN" the address "http://<name>.local" (with ":8080" added when port 80 could not be opened), and under it the IP address ("or http://192.168…"). Under the header "PIN", 6 digits in 2 groups of 3, for example "482 913". "Sharing keeps running when the phone locks or you leave this screen." "It stops when you tap Stop sharing, or after 30 minutes with no computer connected." The main button reads "Stop sharing". | ☐ Pass ☐ Fail |
| 15.7 | Leave the screen on while sharing, for longer than the screen timeout. | The screen turns off after the timeout as usual; it is not kept awake. Unlock it: sharing is still on and the computer still reaches the phone. | ☐ Pass ☐ Fail |
| 15.8 | Tap "Stop sharing", then "Start sharing". | Sharing stops and the ready state shows. The PIN after the new start is different from the last one. | ☐ Pass ☐ Fail |
| 15.9 | After "Stop sharing", reload the page open on the computer. | The browser can no longer reach the phone. | ☐ Pass ☐ Fail |
| 15.10 | Start sharing, then press Back. Open "LAN sharing" again, then press Home. | Each one leaves the screen without stopping sharing: the computer still reaches the phone. Opening "LAN sharing" again shows the same address and PIN. | ☐ Pass ☐ Fail |
| 15.11 | Start sharing, then swipe right to left on LAN sharing. | Sharing keeps running, the computer still reaches the phone, and the swipe on LAN sharing does nothing. | ☐ Pass ☐ Fail |
| 15.12 | Start sharing, then switch to another app, or open Recents. Then come back to the launcher. | Sharing keeps running and the computer still reaches the phone. Opening "LAN sharing" shows the same address and PIN, and the screen does not say it stopped. | ☐ Pass ☐ Fail |
| 15.13 | Start sharing, then press the power key to turn the screen off, and unlock. | Sharing keeps running. The computer still reaches the phone after unlock. | ☐ Pass ☐ Fail |
| 15.14 | Start sharing, then turn Wi-Fi off. | Sharing stops. The screen reads "Sharing stopped because the phone left Wi-Fi." | ☐ Pass ☐ Fail |
| 15.15 | Start sharing, then move the phone to another Wi-Fi network. | Sharing stops. The screen reads "Sharing stopped because the phone moved to another Wi-Fi network." | ☐ Pass ☐ Fail |
| 15.16 | Turn All files access off in Android's settings and come back to the launcher. | Sharing is off and the screen shows "Allow access". The computer can no longer reach the phone. Turn the access back on. | ☐ Pass ☐ Fail |
| 15.17 | Turn Wi-Fi off and open "LAN sharing". | The screen reads "Connect to Wi-Fi to share. Mobile data is never used." and the main button reads "Open Wi-Fi settings". Tapping it opens Android's Wi-Fi settings. | ☐ Pass ☐ Fail |
| 15.18 | Turn Wi-Fi off and mobile data on, and open "LAN sharing". | Sharing cannot start: there is no "Start sharing" button. | ☐ Pass ☐ Fail |
| 15.19 | Settings > "Name: <name>.local". | The "Name" page opens with "Back" and the line "The address your computer opens.". A field has ".local" beside it, and the hint reads "Letters, numbers and hyphens.". | ☐ Pass ☐ Fail |
| 15.20 | Clear the field. Then type "my_name", then a name of 64 characters, then "-name". | "Save" stays grey and the page says, in turn, "Type a name.", "Use only letters a to z, numbers and hyphens.", "Use 63 characters or fewer." and "A name can't start or end with a hyphen." | ☐ Pass ☐ Fail |
| 15.21 | Type "Acceptance" and tap "Save". | The page goes back. The name is saved in lower case: the row reads "Name: acceptance.local". | ☐ Pass ☐ Fail |
| 15.22 | Open the "Name" page, type something else, and tap "Reset". Then press Back. | "Reset" puts "<name>" (the default made from the phone's name) in the field without saving it. After Back the row still reads "Name: acceptance.local". | ☐ Pass ☐ Fail |
| 15.23 | Start sharing. | The renamed address shows: "http://acceptance.local". A rename applies the next time sharing starts. | ☐ Pass ☐ Fail |
| 15.24 | If another device on the Wi-Fi already uses the name, start sharing. Skip this step if you cannot set that up. | The screen reads "Another device on this Wi-Fi already uses <name>.local. You can change the name in Settings." The IP address still works. | ☐ Pass ☐ Fail ☐ Skipped |
| 15.25 | With Wi-Fi and mobile data both on, tap "Start sharing". | The IP address under the address is the one Android shows for the connected Wi-Fi network (Settings > Wi-Fi, the network's details), not a mobile-data address. The computer on that Wi-Fi opens it. | ☐ Pass ☐ Fail |
| 15.26 | In Android Settings > Apps > E-Ink Launcher > Permissions > Location, choose "Don't allow". Then open "LAN sharing". | If Android's own location dialog shows, nothing is shown before it and it never offers "All the time"; tap "Don't allow". Under "WI-FI" the screen reads "Connected", and "Start sharing" starts sharing at once. Stop sharing. | ☐ Pass ☐ Fail |
| 15.27 | Leave the screen and open "LAN sharing" again, each time tapping "Don't allow" if Android's dialog shows, until it no longer shows. | Once Android stops asking, the screen opens with no dialog, reads "Connected", and sharing works. | ☐ Pass ☐ Fail |
| 15.28 | With the LAN sharing screen open, go to Android Settings > Apps > E-Ink Launcher > Permissions > Location, choose "Allow only while using the app" with "Use precise location" on, and come back. | Back on the screen, the Wi-Fi network's name replaces "Connected" under "WI-FI". | ☐ Pass ☐ Fail |
| 15.29 | Turn location off in Android's quick settings, then leave the screen and open "LAN sharing" again. | No dialog shows. Under "WI-FI" the screen reads "Connected", and "Start sharing" works. Turn location back on. | ☐ Pass ☐ Fail |
| 15.30 | Clear the launcher's notification permission in Android's settings (or use a fresh install), tap "Start sharing", then answer "Don't allow" to Android's dialog for notifications. Stop sharing, then tap "Start sharing" again. | Android's dialog shows before sharing starts, and sharing starts whatever the answer. Android may ask once more on the next start; after a second "Don't allow" it no longer asks. Without the permission the notification stays hidden, and sharing still runs. | ☐ Pass ☐ Fail |
| 15.31 | Start sharing, then pull down the notifications panel. | A silent notification titled "LAN sharing is on" reads "Open http://<name>.local:8080 on your computer." (the address the phone serves). Expanded, it adds "It stops after 30 minutes with no computer connected." and has the action "Stop sharing". It never shows the PIN. | ☐ Pass ☐ Fail |
| 15.32 | Swipe the notification away while sharing runs. Then tap "Stop sharing" in the notification that comes back. | The notification comes back while sharing runs. Tapping "Stop sharing" stops sharing: "LAN sharing" then shows the ready state with "Start sharing" and no message. The computer can no longer reach the phone. | ☐ Pass ☐ Fail |
| 15.33 | Start sharing, leave the launcher for another app, then tap the notification. | "LAN sharing" opens with the same address and PIN as before. Sharing is still on. | ☐ Pass ☐ Fail |
| 15.34 | Start sharing, then leave it for 30 minutes with no computer connected: no page open, no request from a computer. | Sharing stops. Opening "LAN sharing" shows the ready state with "Sharing stopped after 30 minutes with no computer connected." and "Start sharing". The computer can no longer reach the phone. | ☐ Pass ☐ Fail |
| 15.35 | Start sharing, lock the phone, then look at the lock screen and the notification. | The PIN is not on the lock screen or in the notification. The address is. | ☐ Pass ☐ Fail |
| 15.36 | On a phone with Android 17 or later, clear the launcher's "Nearby devices" permission in Android's settings (or use a fresh install), open "LAN sharing", then tap "Start sharing" and choose "Allow" in Android's dialog for nearby devices. | Before the tap, the ready state also reads "To share over Wi-Fi, allow nearby devices on your network to reach this phone.". Android's dialog for nearby devices shows before sharing starts (and before its notifications dialog, if that shows too), and nothing listens until it is answered. After "Allow", sharing starts as in 15.6 and the computer reaches the phone. | ☐ Pass ☐ Fail ☐ Skipped |
| 15.37 | On Android 17 or later, stop sharing, clear the "Nearby devices" permission again, open "LAN sharing", tap "Start sharing" and choose "Don't allow". Then tap "Open settings", allow "Nearby devices" under Permissions, and come back. | After "Don't allow", sharing does not start and the computer cannot reach the phone. The screen reads "Sharing needs the Nearby devices permission so computers on your Wi-Fi can reach this phone." and "Android opens the launcher's settings. Under Permissions, allow Nearby devices, then come back.", and the main button reads "Open settings". It opens Android's App info page for E-Ink Launcher. Back on the screen, the ready state shows with "Start sharing", and sharing starts only when you tap it. | ☐ Pass ☐ Fail ☐ Skipped |
| 15.38 | On a phone with Android 16 or lower, open "LAN sharing" and tap "Start sharing". | The ready state has no line about nearby devices, Android shows no dialog for nearby devices, and sharing starts as in 15.6. | ☐ Pass ☐ Fail ☐ Skipped |
| 15.39 | Start sharing, leave its screen and open Settings > "LAN sharing". Then stop sharing (on home, on its screen or in the notification) and open Settings > "LAN sharing" again. | The "LAN sharing" row reads "On" while sharing runs, and "Off" after it stops. | ☐ Pass ☐ Fail |

Set the name back to what it was before section 15 when done.

## 16. LAN sharing from a computer

Start sharing on the phone first (section 15). Sharing keeps running while the phone is locked or on another screen.

| # | Step | Expected | Result |
|---|---|---|---|
| 16.1 | In the computer's browser, open the address from the phone. | The PIN page opens with the title "E-Ink Launcher" (tab "E-Ink Launcher"), the line "Enter the PIN shown on the phone.", a PIN box, the button "Open" and the hint "Opens on its own after the 6th digit." | ☐ Pass ☐ Fail |
| 16.2 | Type the 6 digits of the PIN. | The 6th digit sends the PIN at once, and the hub opens at the address from the phone: "E-Ink Launcher" (tab "E-Ink Launcher"), "Choose what to work on.", then "Files" with "Storage · <free space> free" and "Tasks" with the open tasks, such as "6 open · 2 today". At the top right, a sign reads "● Live". | ☐ Pass ☐ Fail |
| 16.3 | In a private window, paste the PIN and click "Open". | The hub opens. | ☐ Pass ☐ Fail |
| 16.4 | Enter a wrong PIN. | A message reads "Wrong PIN. 4 tries left." Further wrong PINs count down to "Wrong PIN. 1 try left." | ☐ Pass ☐ Fail |
| 16.5 | Enter 5 wrong PINs in a row. | The message reads "Wrong PIN. The phone now shows a new PIN." and the phone shows a new PIN. | ☐ Pass ☐ Fail |
| 16.6 | Keep entering wrong PINs until the 15th since sharing started. | The page reads "Too many wrong PINs. Sharing stopped on the phone after 15 wrong PINs, counted since sharing started. Start it again there to get a new PIN." The phone reads "Sharing stopped after too many wrong PINs. Start again for a new PIN." Start sharing again for the next steps. | ☐ Pass ☐ Fail |
| 16.7 | On the hub, click "Files". | The address ends in "/files". The page starts with a top line "E-Ink Launcher › Files", where "E-Ink Launcher" is a link (tab "Files · E-Ink Launcher"), then shows all of the phone's shared storage, with a trail that starts at "Storage". | ☐ Pass ☐ Fail |
| 16.8 | Open the "Books" folder, then refresh the page. | The address ends in "/files?path=Books". The refresh, and opening that link in a new tab, land in the same folder. | ☐ Pass ☐ Fail |
| 16.9 | Click "Download" on a file. | The browser downloads the file. | ☐ Pass ☐ Fail |
| 16.10 | Open the "⋯" menu of a folder and click "Download .zip". | The browser downloads the folder as a .zip. | ☐ Pass ☐ Fail |
| 16.11 | Click "Upload files" and choose 2 files. | They show in the folder, and the phone has them. | ☐ Pass ☐ Fail |
| 16.12 | Click "New folder", type a name and click "Create". | The folder shows in the list. | ☐ Pass ☐ Fail |
| 16.13 | Open the "⋯" menu of a file and click "Rename". Type a new name and click "Rename". | The dialog is titled "Rename <name>". The new name shows in the list. | ☐ Pass ☐ Fail |
| 16.14 | Open the "⋯" menu of a file and click "Move". | A "Move <name>" dialog opens. Browsing its folders puts "?path=" in the address. "Move here" moves the file into the folder you browsed to. | ☐ Pass ☐ Fail |
| 16.15 | Move a file into a folder that already holds a file with the same name. | A message reads "<folder> already has a file named <name>. Nothing was moved." Nothing is overwritten. | ☐ Pass ☐ Fail |
| 16.16 | Open the "⋯" menu of a file and click "Delete". | The dialog asks "Delete <name>?" and says "<name> will be deleted from the phone." with "Cancel" and "Delete". | ☐ Pass ☐ Fail |
| 16.17 | Do the same on a folder that holds files. | The dialog names the folder and what goes with it, for example "<name> and the 2 files inside it will be deleted from the phone." "Cancel" leaves everything. | ☐ Pass ☐ Fail |
| 16.18 | Tick the box of two items. | A black bar reads "2 selected" with "Download .zip", "Move", "Delete" and "Clear". | ☐ Pass ☐ Fail |
| 16.19 | Click "Clear". Then tick the box in the header of the list. | "Clear" unticks everything. The header box ticks everything in the folder. | ☐ Pass ☐ Fail |
| 16.20 | With 2 items ticked, click "Delete". | One dialog asks "Delete 2 items?" for the whole selection, naming what goes. "Cancel" brings back the same items ticked. | ☐ Pass ☐ Fail |
| 16.21 | In the address bar, change the path to "?path=..", then to "?path=/data", then to "?path=Nope". | The first two show "This address isn't a folder on the phone." with a button "Open Storage". Nothing outside shared storage shows. The third shows "Folder not found." with a button to the nearest folder that exists. | ☐ Pass ☐ Fail |
| 16.22 | Open the address in a second browser, or a private window. | It asks for the PIN first. | ☐ Pass ☐ Fail |
| 16.23 | On the phone, tap "Stop sharing", then "Start sharing". Reload the old tab. | The old tab asks for the new PIN. | ☐ Pass ☐ Fail |
| 16.24 | Sign in again with the new PIN. Open the "⋯" menu of a file and click "Delete". In the dialog, click "Delete". | The item leaves the list, and it is gone from the phone. | ☐ Pass ☐ Fail |
| 16.25 | Open the "Books" folder, tick 2 items and click "Download .zip". | The browser downloads one file, "Books (2 items).zip", holding both items. | ☐ Pass ☐ Fail |
| 16.26 | Tick 2 items and click "Move". Browse to another folder and click "Move here". | Both items leave the first folder and show in the folder you browsed to. | ☐ Pass ☐ Fail |
| 16.27 | Tick 2 items and click "Delete". In the dialog, click "Delete". | Both items leave the list, and both are gone from the phone. | ☐ Pass ☐ Fail |
| 16.28 | Open the "Android" folder. | The list shows "media" but no "data" or "obb" folder. | ☐ Pass ☐ Fail |
| 16.29 | In the browser's address bar, add `/files?path=Android/data` to the address the phone shows and open it. Drag a file from the computer onto the page. | The page reads "Android doesn't let apps read this folder." with no "New folder" or "Upload files". The dropped file is not uploaded, and the browser stays on the page. | ☐ Pass ☐ Fail |
| 16.30 | Start sharing, open a folder in the browser, then lock the phone and leave its screen. Reload the page and download a file. | The page keeps working while the phone is locked: the folder opens and the file downloads. | ☐ Pass ☐ Fail |
| 16.31 | On the phone, have 6 open tasks: 1 due today, 1 overdue, 2 due later and 2 with no date. Turn on Tasks on home with Today. Then open the hub on the computer. | The Tasks line reads "6 open · 2 today", and home's status line reads "2 today". Complete every task due today or before: the hub, after a reload, reads "4 open". Complete them all: it reads "Nothing to do." | ☐ Pass ☐ Fail |
| 16.32 | On the files page, click "E-Ink Launcher" in the top line. Do the same on the Tasks page. | Both open the hub. | ☐ Pass ☐ Fail |
| 16.33 | Add `/?path=Books` to the address the phone shows and open it, as an old link would. | The address changes to "/files?path=Books" and the "Books" folder opens. | ☐ Pass ☐ Fail |
| 16.34 | Add `/download?path=Books/<a file in Books>` to the address the phone shows and open it. | The browser downloads the file: links to file actions keep their addresses. | ☐ Pass ☐ Fail |
| 16.35 | On the hub, click "Tasks". | The address ends in "/tasks". The page starts with the top line "E-Ink Launcher › Tasks · <project> ▾", where "E-Ink Launcher" is a link (tab "Tasks · E-Ink Launcher"). It opens the project Tasks opens on the phone (normally Inbox): the add field "Add a task", the tabs "All", "Today" and "This week", then its open tasks. | ☐ Pass ☐ Fail |
| 16.36 | Open the address the phone shows with `/files?path=Books` added in a new private window. Do the same with `/tasks`, and with `/?path=Books`, each in its own new private window. | Each asks for the PIN first and shows nothing else. After the PIN, each opens what it asked for: the "Books" folder, the Tasks page, and the "Books" folder at "/files?path=Books". | ☐ Pass ☐ Fail |
| 16.37 | On the Tasks page, click "<project> ▾" and pick another project. | The menu lists every project. The picked project's list opens at "/tasks?project=<id>", and the top line shows its name. | ☐ Pass ☐ Fail |
| 16.38 | On a Simple list, type "Milk" in the field "Add to <name>" and click "Add". Then click "Milk"'s box, click its box again, click its "⋯" > "Edit", change the text and click "Save", then "⋯" > "Delete" and "Delete". | "Milk" shows with an empty box, under the open items. Ticked, it moves below them; unticked, it returns. The edit and the deletion show at once. The dialog asks "Delete this task?" and says '"<text>" is deleted from the phone.' The phone shows each change at once. | ☐ Pass ☐ Fail |
| 16.39 | On a Shopping list, type "Eggs" in "Add to <name>", set the Amount field to 2 and the Aisle to a listed aisle, then click "Add". Tick "Eggs", then "⋯" > "Clear checked". | "Eggs" shows as "Eggs ×2" under its aisle, and when ticked under "In the cart". "⋯" > "Clear checked" asks "Clear 1 checked item?" with "Cancel" and "Clear". "Clear" removes it from the list and from the phone. | ☐ Pass ☐ Fail |
| 16.40 | On a Checklist, pick a group in the "Group" choice, add a step, then "⋯" > "Set date", pick a day and click "Set <day>". Then "⋯" > "Reset". | The step shows under its group heading. The line under the title shows the date, "in N days" and "X of Y done". "Reset this checklist?" with "Cancel" and "Reset" unticks every step and deletes nothing. | ☐ Pass ☐ Fail |
| 16.41 | On a To-do list, add "Call dentist" on "All", "Pay rent" on "Today" and "Book flight" on "This week". Then, in each task's "⋯", pick "Set date", "Priority" and "! High", where offered. Tick a task, then untick it in "Done". | Each task shows on its tab. "Pay rent" has the date "Today" and "Call dentist" has no date. The "Due date" dialog offers "Today", "Tomorrow", "Next Monday" and "No date", then a month to pick a day, then "Set <day>". High tasks start with "!", Low ones are grey, and the "Done" section is last, newest first. Unticking returns the task to the open list. | ☐ Pass ☐ Fail |
| 16.42 | From the "<project> ▾" menu, open a Development project. | It opens as a board with its add field in "To do", and "Board" and "List" at the top right (14.101 to 14.109). There is no timer button. | ☐ Pass ☐ Fail |
| 16.43 | Open the Tasks page and leave it open. On the phone, tap "Stop sharing", then "Start sharing". In the old tab, tick a task, then enter the new PIN. | Nothing changes on the phone. The old tab shows "You were signed out, so nothing changed. Enter the PIN shown on the phone." After the PIN, the Tasks page opens again, with the task still unticked. | ☐ Pass ☐ Fail |
| 16.44 | Open a task's "⋯" > "Edit" on the Tasks page and leave it open. On the phone, delete that task. On the computer, change the text and click "Save". | The page reads "This task is no longer on the phone." with a button "Open <project>". Nothing is added or changed on the phone. | ☐ Pass ☐ Fail |
| 16.45 | On the phone, make a Habit tracker with a yes or no habit "Read 20 pages" every day and a count habit "Water" of 8 a day, and tick both a few days. On the computer, open it from the "<project> ▾" menu. | The page shows "Year", "Month" and "List", with "Year" chosen, and "Click a past day to tick or untick it. Future days do nothing." Each habit shows its name, its line ("Every day · streak N · best N · N days this year"; for "Water" "8 a day · X a day on average · target met N days") and its whole year as squares, one column a week, under "Jan" to "Dec". The squares match the phone's: white with a grey outline, light grey, dark grey and black, with today outlined. There is no add field. | ☐ Pass ☐ Fail |
| 16.46 | Click a past white square of "Read 20 pages", then click it again. Click a past square of "Water", then a square after today. | The first click turns the square black and the phone shows that day done at once; the second turns it back. "Water"'s square turns black (8 that day), or back to white when it was black. Squares after today are not buttons and nothing happens. | ☐ Pass ☐ Fail |
| 16.47 | Click "Month", tick a past day, then click "List" and tick one of the last 7 days. | "Month" shows the month's name and each habit's days of this month with their numbers and "Done N of N days"; after the click the page stays on "Month". "List" shows each habit's line as on the phone's list and its last 7 days; after the click it stays on "List". | ☐ Pass ☐ Fail |
| 16.48 | Open the habits page and leave it open. On the phone, tap "Stop sharing", then "Start sharing". In the old tab, click a past square. | Nothing changes on the phone. The old tab shows "You were signed out, so nothing changed. Enter the PIN shown on the phone." After the PIN, the habits page opens again with the day unchanged. | ☐ Pass ☐ Fail |
| 16.49 | Open the Tasks page of a To-do project on the computer and leave it. On the phone, add a task, tick another and change a third one's date. | Each change shows on the computer within about a second, without reloading, and the top line still reads "● Live". The page stays on the same project, tab and scroll position. | ☐ Pass ☐ Fail |
| 16.50 | Open the same Tasks page in a second browser, or a private window, and sign in. Add a task in one of them. | The other window shows it within about a second, and the phone shows it at once. | ☐ Pass ☐ Fail |
| 16.51 | On the computer, start typing in "Add a task" without sending it. On the phone, add a task. Then open a task's "⋯" menu on the computer, and on the phone add another. Close the menu, and clear or send the text. | Nothing moves while you type or while the menu is open; the typed text stays. Once the field is left empty, or the text is sent, and the menu is closed, both new tasks show. The same holds while an Edit field, a dialog or a dragged card is open. | ☐ Pass ☐ Fail |
| 16.52 | Open a Development project's board on the computer. On the phone, move a task to "In progress", start its timer, and add an epic. | The card moves to "In progress", its minutes go up about once a minute, and "Epic: All ▾" lists the new epic, all without reloading. | ☐ Pass ☐ Fail |
| 16.53 | Open the "Books" folder on the computer and tick one item. With another app on the phone (or a file manager), add a file to Books. Untick the item. | Nothing changes while the item is ticked. Within a few seconds after unticking, the new file shows. A rename or delete from another browser of this site shows within about a second. | ☐ Pass ☐ Fail |
| 16.54 | Leave the hub open. On the phone, complete a task due today. | The hub's Tasks line changes without reloading, and the corner still reads "● Live". The free space shown changes only on the next refresh. | ☐ Pass ☐ Fail |
| 16.55 | Open the site in 4 tabs of the same browser. Then download a folder's .zip and upload a file in one of them. | Three tabs read "● Live"; the fourth reads "○ Not live" and works as before, only without live updates. The download and the upload go at their usual speed. Closing a live tab lets the fourth one connect within about 30 s. | ☐ Pass ☐ Fail |
| 16.56 | With a page open, turn the computer's Wi-Fi off for a minute, then on. | Within about 25 s the sign turns to "○ Reconnecting…", and the page stays usable. Once the Wi-Fi is back, it reads "● Live" again and shows what changed meanwhile. | ☐ Pass ☐ Fail |
| 16.57 | With a page open, tap "Stop sharing" on the phone, then "Start sharing". | The sign turns to "○ Reconnecting…", then, once sharing runs again and nothing is being typed, the page shows the PIN page; after the new PIN the same page opens. | ☐ Pass ☐ Fail |
| 16.58 | Leave a page open on the computer for 40 minutes without touching it. Then close the tab and wait 30 minutes. | Sharing keeps running while the page is open, even with no clicks. About 30 minutes after the tab was closed (and at most half a minute more), sharing stops as idle. | ☐ Pass ☐ Fail |

Notes:

- Live updates need the page's script; without it the site works as before, with no Live sign. A browser keeps at most 3 pages live at once (the phone counts the browser's address), and 8 from all computers together; more pages work, marked "Not live". A page refreshes about once a second at most, and only while that loses nothing: not while a field has the cursor or unsaved text, a menu, dialog or Edit field is open, files are ticked, a card is dragged, text is selected, or an upload runs, and not while its tab is hidden. A file changed on the phone by another app shows within a few seconds when it is added, removed or renamed; one that only grew or changed shows within about 20 s. In a folder of over 1,000 items, only adds, removals and renames show.
- Only the phone's main shared storage is shared. Removable volumes, such as an SD card or a USB drive, are not.
- The page never shows `Android/data` or `Android/obb`: the "Android" folder does not list them, the Move list leaves them out, and a .zip never holds them. Opened by address, either one reads "Android doesn't let apps read this folder." with no "New folder", "Upload files" or drop zone.
- A selection acts on at most 1,000 items, and its form can hold at most 128 KB. Long names, such as ones in Chinese, reach the limit sooner. Over 1,000 items the page reads "Too many items selected. Select up to 1,000 at a time. Nothing changed." Over the size limit it reads "The selected names are too long to send at once. Select fewer items. Nothing changed."

## 17. Settings persistence

Every setting must keep its value after an app restart and after a device reboot.

### Set the values

1. Tasks: do this first. On "All", add "Call dentist", "Water plants", "Pay rent" and "Old report". Long-press "Pay rent": "Priority" > "! High", then "Set date" > "Today". Long-press "Water plants": "Priority" > "Low". Tap "Old report" to complete it. Tap "Completed · 1 ›", tap "Auto clear after 7 days ›" and pick "2 days" (this turns auto clear on), then "Back". Tap the "Today" tab and "Close".
2. Text size: tap the row and pick "S" in the pop-up.
3. Theme: pick "Dark". Do this before Flash every: the default is 10 page turns in Light and 5 in Dark.
4. Typeface: pick "Atkinson Hyperlegible". The whole value must show; at large text sizes it wraps onto a second line, which is fine.
5. Clock: the format opposite to the phone's ("Clock: 12 h" if the phone uses 24-hour, else "Clock: 24 h"), so a reset to Automatic is visible.
6. Date: "Date: Off".
7. "Refresh flash: On".
8. Flash every: tap "−" twice, so it reads "3 page turns" with no " (default)".
9. Layout: "Layout: Centered".
10. Footer note: "Acceptance".
11. "Count on home: Off" and "Badges on favorites: Off" (notification access stays on).
12. Tasks on home: "Tasks on home: This month".
13. Name (LAN sharing): open the "Name" page, type "acceptance" and tap "Save".
14. Favorites: exactly A, B and C, ordered C, A, B in "Favorites order".
15. Hidden apps: D hidden. Do not use A, B or C: hiding removes an app from favorites.
16. Rename B to "Bee".
17. Haptic feedback (Gestures): "Haptic feedback: Strong".

### Restart the app

Android Settings > Apps > See all apps > E-Ink Launcher > Force stop > OK, then press Home. Alternative: `adb shell am force-stop com.elvisgastelum.einklauncher`, then press Home. Fill in the "After app restart" column. Check the "Remembered tab" row first: opening Tasks from the home count changes the remembered tab.

### Reboot the device

Hold power > Restart, unlock the phone, and press Home. Fill in the "After reboot" column.

### Results

| Setting | Expected | After app restart | After reboot |
|---|---|---|---|
| Remembered tab | Swipe left to right on home opens Tasks on the "Today" tab (it lists "! Pay rent") | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Tasks | On "All": "! Pay rent", "Call dentist", "Water plants", in that order, with 3 open tasks | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Task priority and date | "! Pay rent" is High with the due line "Today"; "Water plants" is Low (grey); "Call dentist" has no date | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Completed task | "Completed · 1 ›"; "Old report" is struck through with a "Done …" line | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Auto clear | The box is ticked and the text reads "Auto clear after 2 days ›" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Text size | "Text size: S" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Theme | "Theme: Dark"; all screens are dark | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Typeface | "Typeface: Atkinson Hyperlegible" in full, with no "…" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Clock | The row and the home clock use the format set in step 5 | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Date | "Date: Off"; no date in the status line | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Refresh flash | "Refresh flash: On"; flips in the list flash now and then | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Flash every | "Flash every: 3 page turns" with no " (default)"; after the first flash, every 3rd flip flashes | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Layout | "Layout: Centered"; rows have no circles | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Home button | The home button opens the list, with the "Search apps" field not focused | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Footer note | "Footer note: Acceptance"; shown at the bottom of home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Double tap | Double tap on home flashes the screen | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Swipe left to right | The swipe on home opens Tasks | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Swipe right to left | The swipe on home opens the list with the "Search apps" field not focused | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Notification access | "Notification access: On" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Count on home | "Count on home: Off"; no bell on home | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Badges on favorites | "Badges on favorites: Off"; no "*" on favorites | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Tasks on home | "Tasks on home: This month" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Haptic feedback | "Haptic feedback: Strong"; turning a page on home gives the strong click | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Name | "Name: acceptance.local"; the "Name" page field shows "acceptance" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Favorites order | C, A, "Bee" in that order on home and in "Favorites order" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Hidden apps | D is not in the list or search; it is under "Hidden apps" with "Unhide" | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |
| Renamed app | B shows as "Bee" on home, in the list and in search | ☐ Pass ☐ Fail | ☐ Pass ☐ Fail |

When done, put the settings back the way you want them.

### Notes

- If the first-run screen appears after a restart or reboot, the saved settings were lost. Mark every row Fail.
- Judge text size and typeface by the Settings row text, not by eye. A long row may wrap onto a second line, but it must never be cut off with "…": a cut-off row is a Fail.
