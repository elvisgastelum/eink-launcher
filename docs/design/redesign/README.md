# Approved redesign (December 2026)

The owner approved screens 1–27c and A–G on 2026-12-10, after reviewing the launcher on the HiBreak S and going through four rounds of changes. They are the reference for five Kaneo epics:

- **MVP-63**: Redesign every screen after the HiBreak review
- **MVP-75**: Share the phone's storage over LAN from the launcher
- **MVP-81**: Tasks list on the left-to-right swipe
- **MVP-99**: Curated e-ink gestures, haptics, page indicators and spacing (see [Standards](#standards-measured-on-the-hibreak-s))
- **MVP-106**: LAN sharing hub with live Files and Tasks (screens 28–33a, added and approved on 2026-12-11)

Tasks with projects, types, effort, time and habits (epic **MVP-123**) has its own design, approved on 2026-12-12, in [docs/design/tasks](../tasks/README.md). It changes the Tasks screens A–G and the computer pages 31–33a.

| File | What it is |
| --- | --- |
| `screens.html` | Every approved screen with its notes. Open it in a browser. It loads Inter from Google Fonts and falls back to the system font when offline. |
| `png/` | One 2× PNG per screen: 600 × 1200 for the phone, 1400 × 880 for the browser. The names match the screen numbers below. Each PNG is a 2× screenshot of one drawing in screens.html, without the preview zoom, corner radius or frame shadow. |

The phone drawings show text size M on a 720 × 1440 screen. They are proportional sketches, so take sizes from the rules below, not by measuring the drawings.

## Rules

### Type scale (Inter, text size M)

| Role | Size and weight |
| --- | --- |
| Clock | 96 Black |
| Screen title | 32 ExtraBold |
| Favorites | 32 Bold |
| App list, choices, menus | 28 Bold |
| Setting name | 24 Bold |
| Value, body, status line | 20 SemiBold |
| Buttons | 20 Bold, sentence case |
| Section header, A–Z letters | 16 Bold, uppercase |

- S, L and XL scale in proportion. Sizes and line heights are multiples of 4 sp.
- Inter is the default. Public Sans and Atkinson Hyperlegible stay selectable. When a font lacks a weight, use its Bold.

### Buttons

- No outlines anywhere. The main action is bold white text on solid black; every other action is bold black text with no box.
- A button is as wide as its text plus padding, never full width, with a 48 dp minimum touch target.
- Disabled buttons are grey. On a disabled main button, the box turns light grey.
- Icon buttons (home corners) are plain icons with a spoken description and no circle.
- Controls sit at the bottom centre. The screen's Close or Back sits at the right of the title.

### Choices

- Short choice lists, up to 6 short options, open as a pop-up over the screen (screen 8). The current choice is underlined. Tapping one saves it and closes the pop-up; Cancel or Back closes without changes.
- Longer lists, such as Favorites order, open as a page. The selected item is underlined there too.
- Confirmation pop-ups put the action in the main button and a plain Cancel beside it.
- On/Off settings switch with one tap and need no pop-up.

### Layout

- Content is padded once, at the app shell, for the status bar, the display cutout and the bottom gesture strip. On the HiBreak, the navigation bar inset is 0 with gesture navigation, but the bottom 55 px is a gesture strip.
- The left and right margins are equal. The A–Z index sits inside the right margin. Page dots follow [Page indicators](#page-indicators-mvp-104).
- Lists page with dots and never scroll. There is no animation.
- Settings rows show the name with the value below. Section headers are uppercase.

### Known deviations

Android stops apps from listening on ports below 1024, and the HiBreak S refuses port 80, so the LAN page is served on 8080. The owner chose to keep `http://<name>.local:8080` (2026-12-11). Screens 23, 26 and 27 show the address without the port; screens 28 onward show it with the port, as the phone serves it. When the address is too long for one line, the phone shrinks it to fit.

Day cells on a habit's month page can be narrower than the 48 dp touch minimum (MVP-135, accepted 2026-12-12). This is the same squeeze as the due date page's grid, which ships 46.9 dp cells.

- **Where:** the page is a paged screen, so its 7 columns share what is left after the 16 dp left margin and the 48 dp dots strip: (screen width − 64 dp) / 7.
- **Width:** 42 dp on a 360 dp screen (296 dp for 7 cells), 48 dp at 400 dp, and 50 dp on the HiBreak S.
- **Height:** every cell stays at least 48 dp tall.
- **The only way to 48 dp:** a month page without the dots strip.

## Standards (measured on the HiBreak S)

The owner uses the inkOS launcher as a reference for its page indicators and the spacing between favorites. On 2026-12-11, MVP-100 measured inkOS 0.6 running on the owner's HiBreak S from screenshots, pixel by pixel (±1 px; 1 dp = 1.725 px). No inkOS code, resources or images are in this repository.

The rules below turn those measurements into this launcher's sizes. "Text size" means the favorites text size: 28, 32, 36 and 44 sp at S, M, L and XL. Where a drawing in `screens.html` differs from these rules, the rules win.

### Measured

| | inkOS 0.6 | This launcher at M, before MVP-104 and MVP-105 |
| --- | --- | --- |
| Page dot | Rounded square, 21 px (12.2 dp), corner ≈ 7 px (3.9 dp) | Circle, 14 px (8.1 dp) |
| Current page / other pages | Filled / 4 px (2.3 dp) outline, same outer size | Filled / 3 px (1.7 dp) outline |
| Dot centre to centre | 38 px (22.0 dp), with 17 px (9.9 dp) empty between dots | 83 px (48.1 dp) |
| Dots' right edge from the screen edge | 55 px (31.9 dp), the same as its left text margin | 17 px (9.9 dp) |
| Centre of the dot group | 50.0 % of the screen height | 50.2 % |
| Favorites text | About 32 sp, Regular | 32 sp, Bold |
| Favorites row pitch (baseline to baseline) | 98 px (56.8 dp), 1.78 × the text size | 83 px (48.1 dp), 1.50 × the text size |
| Empty gap (baseline to the next row's cap top) | 58 px (33.6 dp), 1.05 × the text size | 42 px (24.3 dp) |
| Favorites per page | 5 | 10 |

This launcher's favorites before MVP-105:

| | S | M | L | XL |
| --- | --- | --- | --- | --- |
| Row pitch | 83 px (48.1 dp) | 83 px (48.1 dp) | 89 px (51.6 dp) | 106 px (61.4 dp) |
| Empty gap | 47 px | 42 px | 44 px | 51 px |
| Favorites per page | 11 | 10 | 9 | 8 |

The 48 dp minimum row height holds the pitch still through S and M, so the gap shrinks as the text grows. The dots are the same at every text size.

### Page indicators (MVP-104)

| | Rule | S | M | L | XL |
| --- | --- | --- | --- | --- | --- |
| Side | 0.375 × the text size | 10.5 dp | 12 dp (21 px) | 13.5 dp | 16.5 dp |
| Corner radius | ⅓ of the side | 3.5 dp | 4 dp | 4.5 dp | 5.5 dp |
| Outline of the other pages | 0.2 × the side | 2.1 dp | 2.4 dp (4 px) | 2.7 dp | 3.3 dp |
| Centre to centre | 1.8 × the side | 19 dp | 22 dp (38 px) | 24 dp | 30 dp |

- **Shape.** A rounded square. The current page is filled; the other pages are outlined, with the same outer size.
- **Position.** The dots' right edge is 16 dp (one side margin) in from the screen's right edge. The group is centred vertically on the paged area, which is 50 % of the screen height on the HiBreak.
- **Touch.** A tap on a dot opens that dot's page. The 48 dp wide strip at the screen's right edge, as tall as the group and at least 48 dp, is split into one band per dot: each band reaches halfway to the next dot, and the first and last bands reach the strip's ends. A tap on the current page's dot does nothing: no page change and no tick. When only a window of dots is shown, a tapped dot opens its own page. TalkBack reads and activates each dot as "Page n of N".
- **Text.** Text on a paged screen ends where that strip begins, 48 dp from the right edge. That leaves at least 15 dp between text and dots at every text size.
- **Many pages.** When the dots do not fit the height, a window around the current page is shown, as today.

### Spacing between items (MVP-105)

- One-line rows are 1.3 × their text size apart, baseline to baseline, so the empty gap between them is about half the text size. MVP-105 used 1.75 ×, a gap of about the text size, after inkOS (1.05 ×).
- Favorites, app list rows and Settings rows with only a name have no 48 dp floor. Each is exactly its pitch tall, and never shorter than the text's own line height. Menu and pop-up rows keep their own 48 dp minimum.

| Row pitch | S | M | L | XL |
| --- | --- | --- | --- | --- |
| Favorites (28, 32, 36, 44 sp) | 36.4 dp | 41.6 dp | 46.8 dp | 57.2 dp |
| App list (24, 28, 32, 40 sp) | 32 dp | 36.4 dp | 41.6 dp | 52 dp |
| Settings sections (20, 24, 28, 36 sp) | 28 dp | 32 dp | 36.4 dp | 46.8 dp |

- Home shows at most 9 favorites per page at every text size. Paging measures the rows it draws, so every favorite stays reachable by paging.
- **2026-12-12, MVP-142:** the owner found the rows still too far apart and chose "Tightest 1.3 x text size, but keep 9 max items per row" (at most 9 favorites on a home page). It replaces MVP-105's 1.75 × pitch and its 48 dp floor.
- Only the spacing changes: the favorites block stays under the clock.
- Other gaps (between sections, buttons and menu rows) scale with the text size by the type scale's factors: 6/7 at S, 1 at M, 8/7 at L and 10/7 at XL.

#### As built

The gaps live in one place, the spacing tokens in `ui/theme/Tokens.kt` (`EInkSpacing`), and every screen reads them; the paging measures the same rows it draws.

| | S | M | L | XL |
| --- | --- | --- | --- | --- |
| Favorites row pitch | 36.4 dp | 41.6 dp | 46.8 dp | 57.2 dp |
| Favorites per page on the HiBreak S | 9 | 9 | 9 | 8 |
| App list row pitch | 32 dp | 36.4 dp | 41.6 dp | 52 dp |
| Settings rows with only a name (the Settings sections) | 28 dp | 32 dp | 36.4 dp | 46.8 dp |
| Menu and pop-up rows (app menu, task menu, choice pop-ups) | 48 dp | 48 dp | 55 dp | 69 dp |
| Gap tokens XS, S, M, L, XL | 3, 7, 14, 21, 27 dp | 4, 8, 16, 24, 32 dp | 5, 9, 18, 27, 37 dp | 6, 11, 23, 34, 46 dp |

- The row pitch is the row's least height: a one-line row is exactly the pitch tall, with its label centred. A row of text that wraps keeps (pitch − line height) / 2 above and below, which is 0 where the line height sets the pitch (Settings names at S and M).
- Menu and pop-up rows were 48 dp at every size, so at L and XL the labels touched; now each row is 48 dp scaled by the factor, never under 48 dp.
- Everything else scales through the gap tokens: settings rows with a value (S above and below), section headers (M above, XS below), task rows, buttons in a row (S between), pop-up and sheet padding (M), the gap under the clock (L) and above the footer (S).
- Margins do not scale. Content stays 16 dp from the screen's edges at every size and a pop-up's box 24 dp from its sides, so the page dots and the A–Z index keep the places MVP-104 and MVP-119 gave them.

## Screens

Each row links its PNG, the Kaneo story that builds it and the design notes. Screens with letters (A–G) are Tasks. 5a and 5b are the favorite's menu and moving a favorite on home. 27a–27c are the selection and confirmation states of the file page.

### Home and app list

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 1 · Home | [png](png/01-home.png) | MVP-68, MVP-79 | The rows have no monograms and follow the measured spacing, so at most 9 fit on a page at every text size (see [Spacing between items](#spacing-between-items-mvp-105)). **Top right** is icon A, a phone in front of a computer ([tasks page 03](../tasks/03-types-computer-decisions.html)), and opens LAN sharing. **Bottom right** always opens the app list. The footer note sits bottom left. Dots show only when there is a second page. |
| 2 · Home · centred, no favorites | [png](png/02-home-centred-no-favorites.png) | MVP-68 | This is the empty home with a 12-hour clock. The Layout setting becomes **Left** (default) or **Centered**; a saved "Left with circles" loads as Left. |
| 3 · App list | [png](png/03-app-list.png) | MVP-72 | Rows are bold and left aligned, and the A–Z index hugs the right margin. Swipe down on page 1 to focus the search field and bring up the keyboard; swipe left to right to return home (MVP-97). The last row of the last page is **E-Ink Launcher Settings**, named apart from Android's Settings app; search results show it only when the query matches it. |
| 4 · Search | [png](png/04-search.png) | MVP-72 | The results sit above the keyboard, with page dots when needed. With no match it shows **No apps match**. The keyboard's Go key opens the only match. |
| 5 · App menu (long-press) | [png](png/05-app-menu-long-press.png) | MVP-72 | This is a bottom sheet with a heavy top rule. Each item is only as wide as its text. An error such as a full favorites list shows above the items. Uninstall hands off to Android's own dialog. |
| 5b · App menu · from a favorite | [png](png/05b-app-menu-from-a-favorite.png) | MVP-71 | **Move** comes first, but only when you long-press a favorite on home. From the app list the menu stays as it was. |
| 5a · Home · moving a favorite | [png](png/05a-home-moving-a-favorite.png) | MVP-71 | The favorite you are moving is underlined. **Up** and **Down** move it one place, crossing to the next or previous page when needed. **Done**, Back or tapping another app ends the move. Each step is saved as you go. The status line reads "Moving Bank", and the icons and footer hide until you finish. |
| 6 · Rename | [png](png/06-rename.png) | MVP-72 | The rename sheet sits above the keyboard. **Save** is the main action; **Cancel** goes back to the menu. |

### Settings

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 7 · Settings · page 1 | [png](png/07-settings-page-1.png) | MVP-69 | Each setting shows its **name** in bold with its **value** below. On/Off settings switch with one tap. Settings with choices open a pop-up (8). The − and + buttons are only as wide as their text. Close sits at the right margin. |
| 8 · Choice pop-up · Text size | [png](png/08-choice-pop-up-text-size.png) | MVP-69 | A pop-up for Text size, Theme, Typeface, Clock, Layout and Haptic feedback. The current choice is underlined. Tapping a choice saves it and closes the pop-up; Cancel or Back closes it without changes. |
| 9 · Settings · page 2 | [png](png/09-settings-page-2.png) | MVP-69, MVP-86, MVP-103 | New settings: **Tasks on home** (default This week; pop-up E1, status line E) and **Tasks** as the left-to-right swipe. The Home section's home button is a grey read-only line, "Home button · App list". The Gestures section starts with **Haptic feedback** (Off, Light or Strong, default Light; a choice pop-up as in 8): the one short tick each page change gives (MVP-103). Under it, the fixed gesture map as grey read-only lines, paged like any list; there are no gesture pickers. |
| 10 · Settings · page 3 | [png](png/10-settings-page-3.png) | MVP-69, MVP-79, MVP-80 | The new LAN sharing section has the sharing screen (22–23), the name (25) and the All files access page (21). Count and badges get shorter names. |

### Settings sub-pages

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 13 · Footer note | [png](png/13-footer-note.png) | MVP-70 | **Save** (or the keyboard's Done key) stores the note and goes back. Back leaves without saving. |
| 14 · Favorites order | [png](png/14-favorites-order.png) | MVP-71 | This replaces three button rows under every favorite. Tap a favorite to select it (underlined); the bottom controls move or remove it, and it stays selected so you can keep moving it. |
| 15 · Hidden apps | [png](png/15-hidden-apps.png) | MVP-70 | Each row has its name on the left and a plain **Unhide** on the same line. Empty state: **No hidden apps.** |
| 16 · About & licences | [png](png/16-about-licences.png) | MVP-70 | The privacy line is new, since LAN sharing does use the network. |
| 17 · Privacy / licence text | [png](png/17-privacy-licence-text.png) | MVP-70, MVP-73 | Long text is paged, never scrolled. Licence pages look the same. |

### Permissions and first run

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 18 · Permission page | [png](png/18-permission-page.png) | MVP-72 | The page is the same for Notification access and All files access. Each page has one section; the main button sits at the bottom centre, and it no longer gets cut off ("Open notification acc…"). |
| 19 · First run · step 1 | [png](png/19-first-run-step-1.png) | MVP-72 | If it is already the default: **Continue** (filled). If you said no: **Skip** · **Open home settings**. |
| 20 · First run · step 2 | [png](png/20-first-run-step-2.png) | MVP-72 | Every row keeps a fixed space for the ✓, so names never shift when you tick or untick them. |

### Tasks (swipe left to right)

Projects, types and habits change these screens; see [docs/design/tasks](../tasks/README.md).

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| A · Tasks · All | [png](png/A-tasks-all.png) | MVP-83 | All open tasks, dated or not. High tasks come first, then Medium, then Low in grey. Overdue tasks keep their priority place and say "Overdue". |
| A2 · Tasks · Today | [png](png/A2-tasks-today.png) | MVP-83 | **Today** shows tasks due today plus overdue ones. A task added on this tab gets today's date. |
| A3 · Tasks · This week | [png](png/A3-tasks-this-week.png) | MVP-83 | **This week** shows overdue tasks and those due by the end of the week (Sunday, or as your phone's calendar sets it). A task added here is due on the week's last day, so it stays on This week. The tab you last used is remembered. |
| B · Adding a task | [png](png/B-adding-a-task.png) | MVP-83 | **Add** turns black once there is text, and stays grey while the field is empty or only spaces. It never moves the list. |
| C · Task menu (long-press) | [png](png/C-task-menu-long-press.png) | MVP-84 | **Edit** puts the text back in the field, and the Add button reads Save. **Move** works like moving a favorite (C1). **Set date** and **Priority** open pop-ups (C2, C4). **Delete** asks first. |
| C1 · Moving a task | [png](png/C1-moving-a-task.png) | MVP-84 | The task being moved is underlined. The field and the Completed bar hide until **Done**. |
| C2 · Set date pop-up | [png](png/C2-set-date-pop-up.png) | MVP-84 | **Pick a date…** opens a month page (C3). The current choice is underlined. |
| C3 · Pick a date | [png](png/C3-pick-a-date.png) | MVP-84 | This is a month grid with no animation. Today is underlined and the chosen day is filled. ‹ and › change the month, and swiping up or down does too. The main button names the date it will set. |
| C4 · Priority pop-up | [png](png/C4-priority-pop-up.png) | MVP-84 | New tasks are Medium. Changing the priority moves the task to the end of its new group. **Move** (C1) moves a task only within its own priority group. |
| D · No tasks | [png](png/D-no-tasks.png) | MVP-83 | Each tab shows this when it has no open tasks. The Completed bar stays at the bottom. |
| E · Home · tasks this week | [png](png/E-home-tasks-this-week.png) | MVP-86 | The status line ends with the count and its period: "4 tasks", "2 today", "3 this week", "4 this sprint" or "9 this month". Overdue tasks always count. It counts the tasks of To-do and Development projects, then adds the habits left today: "3 this week · 2 habits left" ("1 habit left"; with none left, no habits part). With nothing to do it shows nothing, and tapping the count or the habits opens Tasks on the matching tab. Off hides both. |
| E1 · Settings · Tasks on home | [png](png/E1-settings-tasks-on-home.png) | MVP-86 | "Tasks count" becomes **Tasks on home**, with six short choices in a pop-up (default: This week). **This sprint** means the next 14 days including today, and **This month** runs to the end of the calendar month. |
| F · Completed | [png](png/F-completed.png) | MVP-85 | Auto clear and Clear list share the bottom of the screen. The box turns auto clear on or off, and tapping the text opens the delay pop-up (1, 2, 5 or 7 days). Unticking a task sends it back to the list. |
| F1 · Clear list confirmation | [png](png/F1-clear-list-confirmation.png) | MVP-85 | Confirmation pop-ups use the main button for the action and a plain Cancel. Deleting one task asks the same way. |
| F2 · Completed task menu | [png](png/F2-completed-task-menu.png) | MVP-85 | Long-pressing a completed task gives Restore (back to the list), Edit and Delete. Date and priority are kept when restored. |
| G · Auto clear pop-up | [png](png/G-auto-clear-pop-up.png) | MVP-85 | The same pop-up as the other short choices. Picking a delay also turns auto clear on. Auto clear is off by default, with 7 days preset. |

### LAN sharing on the phone

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 21 · Needs access (first time) | [png](png/21-needs-access-first-time.png) | MVP-79 | Shown until access is on. "Allow access" opens Android's All files access page for the launcher. |
| 22 · Ready | [png](png/22-ready.png) | MVP-79 | Nothing listens on the network until you tap **Start sharing**. |
| 23 · Sharing | [png](png/23-sharing.png) | MVP-79 | The screen is kept awake so transfers aren't interrupted. Back, Home, a sideways swipe or **Stop sharing** all stop it. A new PIN is made every time. Replaced by 28 (MVP-108): sharing now keeps running after you leave the screen. |
| 24 · No Wi-Fi | [png](png/24-no-wi-fi.png) | MVP-79 | If Wi-Fi drops while sharing, sharing stops and this screen shows. |
| 25 · Name | [png](png/25-name.png) | MVP-80 | The default name is the phone's name from Android settings made into a .local name, or **eink-launcher** when nothing usable is left, and **Reset** restores it. An invalid name keeps Save off and explains why. |

### LAN sharing in the computer's browser

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 26 · Enter PIN | [png](png/26-enter-pin.png) | MVP-76 | Typing the 6th digit sends the PIN at once. **Open** stays as a hint and for pasted PINs. After 5 wrong PINs the phone makes a new one. |
| 27 · Files | [png](png/27-files.png) | MVP-76, MVP-77 | The folder is in the address as **?path=Books**, so a link or refresh lands in the same folder. Storage root is **/files**; the root, **/**, is the hub (30). |
| 27a · Several selected | [png](png/27a-several-selected.png) | MVP-78 | Ticking boxes replaces the toolbar with a black selection bar: **Download .zip**, **Move**, **Delete** and **Clear**. A box in the header selects everything in the folder. Delete asks once for the whole selection. |
| 27b · Move to… | [png](png/27b-move-to.png) | MVP-77, MVP-78 | Only the address changed: it is now **?path=**. |
| 27c · Delete confirmation | [png](png/27c-delete-confirmation.png) | MVP-77, MVP-78 | Every delete (one file, a folder or a selection) asks first and names what goes. A folder's message says how many files are inside. |

### LAN hub on the phone (MVP-106)

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 28 · Sharing · keeps running | [png](png/28-sharing-keeps-running.png) | MVP-108 | Replaces 23. Back, Home and swipes leave the screen **without stopping** sharing, and the screen is no longer kept awake. Sharing stops on **Stop sharing** (here, on home or in the notification), after 30 minutes with no request and no computer with the page open, or when Wi-Fi drops (24). A notification shows while it runs; a new PIN is made every time it starts. |
| 29 · Home · sharing on | [png](png/29-home-sharing-on.png) | MVP-109 | While sharing runs, a black bar sits above the footer on every home page. Tapping it opens LAN sharing (28) with the PIN; **Stop** stops sharing at once and the bar goes. The favorites give up the rows the bar needs, and the rest move to the next page, so nothing overlaps. The same bar shows in the Centered layout and while moving a favorite. |

#### Notification while sharing (MVP-108)

- Title: **LAN sharing is on**
- Text: **Open http://e-ink.local:8080 on your computer.** (the address the phone serves, with the port when 80 is refused)
- Expanded text adds: **It stops after 30 minutes with no computer connected.**
- Action: **Stop sharing**. Tapping the notification opens LAN sharing (28).
- It is silent, can't be swiped away while sharing runs, and never shows the PIN, so the PIN stays off the lock screen.

### LAN hub in the computer's browser (MVP-106)

| Screen | Image | Story | Notes |
| --- | --- | --- | --- |
| 30 · Hub | [png](png/30-hub.png) | MVP-110 | The PIN now opens this hub. **Files** opens the file page (27) unchanged and **Tasks** opens 31. The hub is the root, **e-ink.local:8080/**; Files moves to **/files?path=**, and old **/?path=** links still open the same folder. Files and Tasks pages start with a top line: **E-Ink Launcher › Files** or **E-Ink Launcher › Tasks** on the left, where **E-Ink Launcher** leads back here, and the live sign on the right. The PIN page (26) reads **E-Ink Launcher**. Tabs read **E-Ink Launcher** on the hub and the PIN page, and **Files · E-Ink Launcher**, **<folder> · E-Ink Launcher** and **Tasks · E-Ink Launcher** on the other pages. The Tasks line counts open tasks and, like home (E), today's tasks with the overdue ones. |
| 31 · Tasks · All | [png](png/31-tasks-all.png) | MVP-111, MVP-113 | The same tasks, order and rules as the phone (A–A3): High first, then Medium, then Low in grey; overdue tasks keep their place. The tab is in the address (**?tab=today**, **?tab=week**), so a refresh stays on it; **/tasks** opens All. A task added on Today gets today's date, and on This week the week's last day. **Add** turns black once there is text, and Enter adds too. Ticking a box completes the task. **● Live** means changes from the phone show here at once, without reloading. With no open tasks a tab shows "Nothing to do." (D). |
| 31a · Editing a task | [png](png/31a-editing-a-task.png) | MVP-111, MVP-113 | Clicking a task's text, or **Edit** in its menu (31b), turns the row into a field. Enter or **Save** keeps the change; Esc or **Cancel** drops it. A change from the phone never replaces the text you are typing. If the task is deleted on the phone first, Save says "This task is no longer on the phone." and the row goes. |
| 31b · Task menu | [png](png/31b-task-menu.png) | MVP-111 | The same actions as the phone's task menu (C), without Move: order changes stay on the phone. **Set date** and **Priority** open 31c and 31d. **Delete** asks first (31e). |
| 31c · Set date | [png](png/31c-set-date.png) | MVP-111 | One dialog holds the phone's Set date pop-up (C2) and month page (C3). A choice on the left saves at once. A day is picked first, and the main button names the date it will set. The current choice is underlined; today is underlined in the month and the picked day is filled. |
| 31d · Priority | [png](png/31d-priority.png) | MVP-111 | Like the phone (C4): clicking a priority saves it and closes; the task moves to the end of its new group. New tasks are Medium. |
| 31e · Delete confirmation | [png](png/31e-delete-confirmation.png) | MVP-111 | Every delete asks first, in the phone's words (C): the question, the task's text, a plain Cancel and **Delete** as the main button. Deleting a completed task (32) asks the same way. |
| 32 · Completed | [png](png/32-completed.png) | MVP-111 | The same list as the phone (F, F2): **Restore** sends the task back with its date and priority, **Edit** works as in 31a, and **Delete** asks first. Unticking a box restores the task too. Auto clear and Clear list stay on the phone. **Tasks** in the trail goes back to the open list. |
| 33 · Connection lost | [png](png/33-connection-lost.png) | MVP-113 | When the live connection drops (the computer's or the phone's Wi-Fi, or the phone out of reach), the page says so at once and tries again by itself. The list stays visible but can't be changed; typed text stays in its field. When the phone answers, the notice goes, the list updates and the sign reads **● Live** again. If the PIN session has ended, the page goes to the PIN (26). Files and the hub behave the same. |
| 33a · Sharing stopped | [png](png/33a-sharing-stopped.png) | MVP-108, MVP-113 | Shown when the phone stops sharing (Stop, or 30 minutes idle) while this page is open. The page draws it itself from the live connection's last message, since the phone no longer answers. Everything saved before is on the phone. |
