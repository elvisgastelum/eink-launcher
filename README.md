<img src="assets/icon.svg" width="64" height="64" alt="">

# E-Ink Launcher

## Purpose

A minimal Android home-screen launcher designed for e-ink devices: high contrast, no motion, text-first.

## Scope

v1 is owner-first: built for the owner's own device and daily use first.

v1 includes:

- a home screen with a large clock, a status line (date, battery percent, notification count and an optional count of open tasks and of the habits left today), paged favorites (up to 24) with notification badges, a LAN sharing icon at the top right (icon A, a phone in front of a computer), a black bar above the footer while LAN sharing runs (with the address and Stop; a tap on it opens LAN sharing), a home button at the bottom right (a 3 × 3 dot grid) that opens the app list and an optional footer note
- an all-apps list with search and an A-Z letter index
- Tasks, opened by a left-to-right swipe on home, holds projects. Tapping the title (for example "Inbox ▾") opens the project pop-up: All projects, every project with how many of its items are still open, and + New project. A new project gets a name and one of six types (Simple list, Shopping, Checklist, Habit tracker, To-do or Development project), and ⋯ renames it, changes its type (a simpler type hides fields but keeps them) or deletes it with all its items after a confirmation. Today's tasks are in Inbox, a To-do project, and Tasks opens on the first To-do project.
  - A To-do project: add, complete, edit, move, date, prioritise and delete tasks, filter them by All, Today and This week, and restore or clear completed tasks by hand or automatically (auto clear only touches To-do projects)
  - A Simple list: items with a box, ticked items below the open ones; tap again to untick
  - A Shopping list: items grouped by aisle (Produce, Dairy, Bakery and so on, edited in ⋯ > Aisles), each with an optional amount (×2). Ticked items move to In the cart at the bottom, and ⋯ > Clear checked removes them. Typing suggests items bought before, with their last amount and aisle; picking one still in the cart unticks it
  - A Checklist: steps in groups you name, with one optional date. The line under the title shows the date, how far away it is and the steps done (for example "Sat, Dec 19 · in 7 days · 4 of 11 done"); ticked steps stay in their place. ⋯ › Groups picks the group Add puts new steps in, or makes a new one; ⋯ › Set date sets or clears the date; ⋯ › Reset unticks every step after a confirmation, deleting nothing
  - A Development project: tasks in the sections In progress, In review, To do and Done, priority order in each. Tap a task's box to move it one state forward (Backlog → To do → In progress → In review → Done) or long-press it to pick any state, with an Undo bar until the next action. New tasks go to To do; "Backlog · n ›" opens the Backlog page, which adds to the Backlog and groups its tasks by epic, with each group's points ("No epic" last). Tabs show All, Epics, Today and This week. The Epics tab lists each epic with a progress bar and "21 of 34 pts · 9 h 40 m spent · ≈ 9 h left"; "+ New epic" makes one with a name and an optional goal, and an epic's page shows its goal, Planned, Done, Spent, Left (the points not done × the project's rate) and Total, then its tasks and its own Backlog. The long-press menu's "Epic…" puts a task in an epic or takes it out, and deleting an epic keeps its tasks. Tapping a task's name opens its page: its state boxes (tap one to set it), planned effort chips 1, 2, 3, 5, 8 and 13 (tap the filled one for none), due date and priority; the long-press menu's "Effort…" sets it too, and a row shows its planned effort boxed at the right; a page too long for the screen (at large text, say) pages like the list. "Start task" (in the menu and on the page) puts a task at the top of In progress and counts its minutes, one task at a time; In review and Done stop them, the page's −5, +5 and Set… change the total, the running task's row shows its minutes as a black tag, and home shows a thin line with the task and its minutes that opens it. The minutes keep counting while the phone is locked or restarted (a stored start time, nothing in the background). Each project learns its rate from its last 12 finished tasks with effort and time (60 minutes a point until 5 exist), the task page shows the spent effort in points, and ⋯ > Stats compares planned and spent for this month and by epic, with the rate and the finished tasks
  - A Habit tracker: habits that are yes or no, or a count with a daily target, done every day, on picked weekdays or a number of times a week, with an optional Morning or Evening group. Each row has today's box (a count habit adds one per tap), the last 7 days as squares and a line with the streak, the average or "n of N times this week"; a day off never breaks a streak, and every day's history is kept. List items kept from an earlier type stay hidden, with a line saying how many. A tap on a habit's name opens its page: the streak, the best one and this month, then a 26-week heat map (a column per week, four shades, today outlined) with earlier weeks a swipe away. A tap on the heat map opens the month page, where a past day can be ticked or unticked; ⋯ > Year shows every habit's year
  - All projects: every open item of every project, with its project's name
  - Home's task count and the LAN page count the tasks of To-do and Development projects, then the habits left today in Habit tracker projects
- LAN sharing: while sharing is on, it keeps running when the phone locks or you leave its screen, with a notification that has a Stop sharing action and a bar on home with Stop; a computer on the same Wi-Fi opens the address shown on the phone (for example `http://e-ink.local`, with `:8080` added when port 80 cannot be opened; the name comes from the phone's name in Android settings unless one is set in Settings › LAN sharing › Name, or is "eink-launcher" when the phone's name has nothing usable), enters the PIN and can browse, download, upload, create folders, rename, move and delete files in the phone's shared storage, and can tick several items to download them as one .zip, move them or delete them; the sharing screen shows the Wi-Fi network's name once you allow location access when it asks, and "Connected" without it
  - From the hub, the computer also reads and changes the phone's tasks: each project as a list like the phone (Simple list; Shopping with aisles and amounts; Checklist with its groups and date; To-do with All, Today and This week, and Done last), adding, editing, ticking, restoring, deleting, and setting dates and priorities through the same rules as the phone; a Habit tracker shows each habit's whole year in the phone's shades with month labels and its line (or this month, or the list), and a click on a day of this year up to today ticks or unticks it as on the phone's month page
  - While a page is open on the computer, what changes on the phone or in another browser shows on it at once without reloading, with "● Live" at the top right; the page waits while you type, have a menu or dialog open or files ticked, and an open page counts as a connected computer for the 30-minute idle stop
  - A Development project opens on the computer as a board or a list. The board's four columns (To do, In progress, In review, Done) show their count and points, and each card its effort, epic, running timer and, once done, "planned → spent". Drag a card to another column to change its state, or within its column to reorder it among the tasks of its priority; every move is also in the card's ⋯ menu, so the page works without a script. "Backlog · n ›" opens the Backlog, where "To do ›" puts a task on the board, and "Epic: All ▾" shows one epic's tasks with its goal and totals on top. "Epics" lists each epic with its goal, progress, spent, left and total time, as the phone words them, and makes, edits and deletes epics (its tasks stay); "Stats" shows the phone's This month and By epic numbers. Timers are started, and a task's epic is changed, on the phone
- one fixed set of gestures per screen, designed for e-ink (long-press means on empty space; a favorite, app or task keeps its own long-press menu):
  - Home: swipe up and down turn the favorites pages, right to left opens the app list, left to right opens Tasks
  - App list: swipe up and down turn pages, swipe down on page 1 opens search with the keyboard up, left to right goes home
  - Tasks and its Completed page: swipe up and down turn pages, right to left goes home, left to right goes back; swipe down on the first page of Tasks puts the cursor in the "Add a task" field with the keyboard up
  - Settings, LAN sharing, About and the other pages: swipe up and down turn pages, left to right is Back, as Android's Back
  - everywhere: double tap refreshes the screen, long-press opens Settings (on a Settings page, the list of sections)
  - Settings > "Gestures" lists this map under its one setting, "Haptic feedback"; the map itself cannot be changed (choices saved by older versions are kept but ignored)
- paging by swipe and by page dots on the right edge instead of scrolling, with one short haptic tick for each page you turn: Off, Light (the default) or Strong in Settings > Gestures > "Haptic feedback". It uses Android's touch feedback, so it needs no permission and is silent while Android's "Touch feedback" setting is off
- settings in six sections, each on its own page (Display, Home, Gestures, Notifications, LAN sharing and More), with choice pop-ups: light and dark themes, four text sizes, three bundled typefaces (Inter by default) or the system font, and an optional e-ink refresh flash, and the page-turn haptic tick (Off, Light or Strong)

## Out of scope for v1

- app icons
- widgets
- wallpaper
- store listings
- analytics
- tablet layouts

## Privacy

- The launcher keeps your settings, favorites, hidden apps, custom app names, footer note and tasks on this phone only. It never connects to the internet, and it has no analytics or crash reporting.
- LAN sharing serves your storage to computers on the same Wi-Fi only while sharing is on, behind a PIN that changes every time. Nothing listens on the network until you tap Start sharing, and sharing never uses mobile data. It keeps running when the phone locks or you leave its screen, with a notification that never shows the PIN. It stops when you tap Stop sharing, after 30 minutes with no computer connected, or when the phone loses Wi-Fi. While sharing, the phone also answers for its name, such as e-ink.local, on that Wi-Fi. The connection is not encrypted (plain HTTP), so share only on a Wi-Fi you trust.
- With the PIN, a computer can browse, download, upload, create folders, rename, move and delete files anywhere in the phone's shared storage, see how many tasks are open and due today and how many habits are left today, read, add, change and delete the tasks of Simple list, Shopping, Checklist, To-do and Development projects, read, add, change and delete the epics of Development projects and see their stats, and see each habit's days and tick or untick its past days, and nothing else. Android's internet permission is there only so the phone can accept these connections.
- LAN sharing needs All files access, which is off until you turn it on in Android's settings. The launcher reads your files only to serve them while sharing.
- When you open LAN sharing, the launcher may ask for location access with Android's own dialog. It is used only to show the Wi-Fi network's name on that screen, because Android gives the name only to apps with precise location access, and only while location is on. The launcher reads no location, and never stores or sends the name. Android may still list the launcher among apps that used location, because it counts giving out the name as a location access. If you refuse, the screen shows "Connected" and sharing works the same.
- On Android 17 and later, Start sharing also asks for Android's Nearby devices permission, so computers on your Wi-Fi can reach the phone. It is used only while sharing. If you refuse, sharing does not start.
- Notification access is optional and off until you turn it on. It is used only to know which apps have notifications and how many. The launcher never reads a notification's title, text or contents, and keeps the count only in memory. Nothing it reads leaves the phone.

The same statement is in the app under Settings > About & licences > Privacy.

## Build

Requirements: JDK 17 and the Android SDK (via `ANDROID_HOME` or `sdk.dir` in `local.properties`).

```
./gradlew assembleDebug lintDebug testDebugUnitTest
```

## License

Apache-2.0, see [LICENSE](LICENSE).
