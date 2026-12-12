# Approved Tasks design (December 2026)

Approved by the owner on 2026-12-12. These drawings are the reference for the Kaneo epic **MVP-123**: Tasks with projects, types, states, effort, time and habits.

Tasks becomes projects of six types: Simple list, Shopping, Checklist, Habit tracker, To-do and Development project.

Each page is a standalone HTML file. Open it in a browser. The drawings are rough sketches at text size M, in black and white with greys and no animation, so take sizes from the rules in [the redesign README](../redesign/README.md), not by measuring the drawings.

## Pages

| Page | What it shows |
| --- | --- |
| [`01-picks-and-types.html`](01-picks-and-types.html) | The owner's picks as drawn, the six project types with the table of what each type has, making a project, and the Shopping and Simple list types. |
| [`02-development-phone.html`](02-development-phone.html) | A Development project on the phone: the five states with tap-the-box and Undo, the Backlog list, the task menu and timer, epics and Stats. |
| [`03-types-computer-decisions.html`](03-types-computer-decisions.html) | Checklist, To-do and home with icon A on the phone, the computer board without Backlog, the LAN page name, and the seven decisions. |
| [`04-habit-tracker.html`](04-habit-tracker.html) | The habit tracker: the habit list, a habit's heat map, a count habit, the month page, a new habit, the year, and each habit's year on the computer. |

## Locked decisions

1. Points to time: each project learns its rate from finished tasks with time (1 pt = 60 min until 5 exist); spent effort = minutes ÷ rate, rounded to 1, 2, 3, 5, 8 or 13.
2. Moving a box to In progress changes the state only; Start task starts the minutes.
3. One timer at a time; moving a task to In review or Done stops its minutes.
4. Home counts tasks due today in To-do and Development projects, plus habits left today.
5. Today's tasks move into a To-do project named Inbox, unchanged.
6. A project's type can change later; data is always kept.
7. LAN pages say "E-Ink Launcher"; the default .local name comes from the phone's device name, with fallback "eink-launcher"; a typed name wins (MVP-122).

## Owner's approvals (verbatim)

- The design, with all seven recommended decisions: "Approved"
- The habit tracker (page 4): "Approved"
- The habit tracker in place of the earlier daily type: "Approved your recommendation" (see the note below)

## Owner's requests (verbatim)

- "For the tasks flows i liked the `2 · Projects in the title` variant but with the feature of `Tap the marker to move on` to get each tasks past on every state"
- "Backlog its a own list apart to be opened to keep as clean as possible the view"
- "we can track the time spend on it by clicking on a button "start task" ... it can have a minutes counter with options to add, remove or set specific time counted"
- "this effort time is apart of the planned effort, it can differ and are stats to be able to compare"
- "Inside a project we have "epics" this epic can have a optional description of the goal"
- "based on the points planned for each tasks the epic calculated the remaining time to spend, the time spent already for the total timing"
- "This projects can have different types ... plus a blank/simple type with just items to be check"
- "add a project type for "habit tracking" and have the typical heat map"
- "On computer the backlog is not direct part of the board, it is more hidden to its own screen"
- "Icon A is my favorite"

## Note: Routine was replaced by the habit tracker

The design first had a Routine type for items that come back every day. The owner approved the recommendation that the habit tracker replaces Routine ("Approved your recommendation"): a morning routine is a group of habits, such as Morning or Evening, each with its own history, so there are still six types. These copies differ from the pages the owner saw only in that change:

- Page 1: the Routine type card, its column in the table and its entry in the New project list now read Habit tracker.
- Page 2: the backlog example "Routine streaks" reads "Habit streaks".
- Page 3: the Routine phone is now a short card pointing to page 4, and decision 4 counts habits left today.
- Page 4: the note that weighed the habit tracker against Routine now states the decision.

Each page also got a fallback dark theme so it renders on its own in a plain browser.
