package com.elvisgastelum.einklauncher.lan

/**
 * The extra CSS and browser script of the files page, kept as constants because the page's
 * Content-Security-Policy names the SHA-256 of each one.
 */
internal object LanAssets {
    /**
     * CSS appended after the base style of the files page: toolbar buttons, the notice, row menus, the
     * checkboxes and selection bar, the dialogs drawn over a dimmed list, and the drop target. Black and
     * white only, no radius, no shadow. A ticked box swaps the toolbar for the selection bar through `:has()`
     * (no script needed) and through the `selecting` class the server and the script set.
     */
    const val FILES_STYLE = """
.tools .btn{margin-top:0}
.plain{background:none;color:#000;font-weight:700}
#upload{margin:0}
.vh{position:absolute;width:1px;height:1px;margin:-1px;padding:0;border:0;overflow:hidden;clip:rect(0 0 0 0);clip-path:inset(50%);white-space:nowrap}
#upload-label:focus-within{outline:3px solid #000;outline-offset:3px}
#upload-label[aria-disabled=true]{background:#ccc;color:#fff;cursor:default}
.notice{margin-top:24px;border:4px solid #000;padding:16px 24px}
.notice ul{margin:8px 0 0;padding:0;list-style:none}
.notice li{font-weight:500}
.files td.a{white-space:nowrap}
.files td.a>*{vertical-align:middle}
.files td.a>.dl{margin-right:24px}
details.menu{display:inline-block;position:relative}
details.menu summary{display:flex;align-items:center;justify-content:center;min-width:48px;min-height:48px;font-weight:700;cursor:pointer;list-style:none}
details.menu summary::-webkit-details-marker{display:none}
.menu-list{position:absolute;right:0;top:100%;z-index:2;min-width:220px;border:4px solid #000;background:#fff;text-align:left}
.menu-list a{display:block;padding:12px 20px;font-weight:700;text-decoration:none}
.menu-list a:hover,.menu-list a:focus{text-decoration:underline}
.dim,.dim a,.dim summary,.dim .plain,.dim .notice,.dim .trail a{color:#b3b3b3}
.dim .filled{background:#b3b3b3;color:#fff}
.dim .files td{border-bottom-color:#e6e6e6}
.dim .notice{border-color:#b3b3b3}
.dialog{position:fixed;top:120px;left:50%;transform:translateX(-50%);width:min(800px,calc(100% - 32px));max-height:calc(100vh - 160px);overflow:auto;border:6px solid #000;background:#fff;padding:40px 36px 36px;z-index:3}
.dialog h2{margin:0;font-size:40px;line-height:48px;font-weight:800}
.dialog .trail.small{margin:20px 0 0;font-size:28px;line-height:36px}
.folders{margin:16px 0 0;padding:0;list-style:none}
.folders li{padding:6px 0;font-size:28px;line-height:36px;font-weight:700}
.folders a{text-decoration:none}
.off{color:#b3b3b3}
.field-label{display:block;margin:24px 0 8px;font-weight:700}
.field{display:block;width:100%;margin:0;padding:4px 0;border:0;border-bottom:4px solid #000;border-radius:0;background:none;color:#000;font:inherit;font-size:28px;line-height:40px;font-weight:700;outline:none}
.field[aria-invalid=true]{border-bottom:4px solid #000}
.actions{display:flex;justify-content:flex-end;align-items:center;gap:36px;margin-top:32px}
.actions .btn{margin-top:0}
.dialog .msg{margin:16px 0 0}
.dialog .hint{margin:12px 0 0}
.files th{padding:0 20px 0 0;text-align:left;font-weight:700}
.files td.c,.files th.c{width:1%;padding-right:20px}
input.cb{-webkit-appearance:none;appearance:none;width:28px;height:28px;margin:0;border:3px solid #000;border-radius:0;background:#fff;vertical-align:middle;cursor:pointer}
input.cb:checked{background:#000}
input.cb:indeterminate{background:linear-gradient(#000,#000) center/12px 4px no-repeat #fff}
input.cb[hidden]{display:none}
.selbar{display:none;flex-basis:100%;flex-wrap:wrap;align-items:center;gap:0 44px;min-height:68px;padding:0 28px;background:#000;color:#fff;font-weight:700}
.selbar .btn{min-height:48px;margin:0;padding:10px 0;background:none;color:#fff}
#sel-clear{margin-left:auto}
.selecting .tools{display:none}
.selecting .selbar{display:flex}
.files-page:has(.files input.cb[name=item]:checked) .tools{display:none}
.files-page:has(.files input.cb[name=item]:checked) .selbar{display:flex}
.dim .selbar{background:#b3b3b3}
.dim .selbar .btn{display:none}
.dim input.cb{border-color:#b3b3b3}
.dim input.cb:checked{background:#b3b3b3}
.drop{position:fixed;top:16px;right:16px;bottom:16px;left:16px;z-index:4;display:flex;align-items:center;justify-content:center;border:6px dashed #000;background:rgba(255,255,255,.92);padding:24px;font-size:40px;line-height:48px;font-weight:800;text-align:center}
.drop[hidden]{display:none}
@media (max-width:640px){.tools{flex-wrap:wrap}.selbar{gap:0 24px;padding:0 16px}.dialog{top:24px;padding:24px 16px}.dialog h2{font-size:32px;line-height:40px}}
"""

    /** The Tasks pages (screens 31 to 31e): tabs, the add field, tick boxes, group headings and the date dialog. */
    const val TASKS_STYLE = """
.tasks-page .hubline{justify-content:flex-start}
.switcher .menu-list{left:0;right:auto}
.switcher summary{min-width:0;padding:10px 0}
.tabs{display:flex;flex-wrap:wrap;gap:0 36px;margin-top:16px;font-weight:700}
.tabs a{display:inline-block;min-height:48px;padding:10px 0;text-decoration:none}
.tabs [aria-current]{text-decoration:underline;text-decoration-thickness:3px}
.add{display:flex;flex-wrap:wrap;align-items:flex-end;gap:16px 24px;margin:16px 0 0}
.add .field{flex:1 1 320px;width:auto}
.add .amount{flex:0 0 140px}
.add select.field{flex:0 1 260px}
.add .btn{margin-top:0}
.tick-form{margin:0}
.tick{display:block;width:28px;height:28px;padding:0;border:3px solid #000;border-radius:0;background:#fff;cursor:pointer}
.tick[aria-checked=true]{background:#000}
.tasks tr.done td.n{color:#555;text-decoration:line-through}
.tasks tr.low td.n{color:#8a8a8a}
.bang{margin-right:6px;font-weight:900}
.tasks th{padding:28px 0 8px;border-bottom:2px solid #000;font-size:16px;line-height:20px;font-weight:800;letter-spacing:.08em;text-align:left;text-transform:uppercase}
.section{margin:40px 0 0;font-size:16px;line-height:20px;font-weight:800;letter-spacing:.08em;text-transform:uppercase}
.edit{margin:0}
.edit .actions{justify-content:flex-start;margin-top:16px}
.choice-list{margin-top:16px}
.choice-btn{display:block;width:100%;min-height:48px;padding:10px 0;border:0;background:none;color:#000;font:inherit;font-weight:700;text-align:left;cursor:pointer}
.choice-btn.u{text-decoration:underline;text-decoration-thickness:3px}
.choice-btn.low{color:#8a8a8a}
.date-pick{display:flex;flex-wrap:wrap;gap:24px 48px;margin-top:16px}
.quick{flex:0 0 200px;margin:0}
.month{flex:1 1 320px}
.cal-head{display:flex;justify-content:space-between;align-items:center;font-weight:800}
.cal-head a{display:inline-block;min-width:48px;min-height:48px;padding:10px 0;text-align:center;text-decoration:none}
.cal{display:grid;grid-template-columns:repeat(7,1fr);gap:4px;margin-top:8px;text-align:center}
.cal span,.cal a{display:block;min-height:44px;padding:8px 0;text-decoration:none}
.cal .wd{color:#666}
.cal .today{text-decoration:underline}
.cal .sel{background:#000;color:#fff}
.dim .tick{border-color:#b3b3b3}
.dim .tick[aria-checked=true],.dim .cal .sel{background:#b3b3b3}
@media (max-width:640px){.tabs{gap:0 24px}.quick{flex-basis:100%}}
"""

    /**
     * A Habit tracker's page (design 04, "On the computer"): each habit's name and line, its squares as week columns
     * under the month labels, this month's days, or the last 7 days. The squares take the phone's four shades in white,
     * greys and black: an outlined white square, the light and dark greys the phone mixes (its LIGHT_SHADE and
     * DARK_SHADE of the way to black) and black; today is outlined in black.
     */
    const val HABITS_STYLE = """
.habit{margin:32px 0 0}
.habit-head{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:baseline;gap:4px 24px}
.habit-name{margin:0;font-size:24px;line-height:32px;font-weight:800}
.habit-line{margin:0;color:#555555;font-weight:700}
.year,.week,.month-days{margin:12px 0 0;overflow-x:auto}
.months,.squares{display:grid;grid-auto-flow:column;grid-auto-columns:14px;gap:3px}
.months{height:20px;font-size:13px;line-height:20px;font-weight:800;color:#555555}
.months span{white-space:nowrap}
.squares{grid-template-rows:repeat(7,14px);padding:3px 0}
.sq,.day{display:block;box-sizing:border-box;width:14px;height:14px;margin:0;padding:0;border:1px solid #767676;border-radius:0;background:#ffffff;color:#000000;font:inherit;cursor:pointer}
span.sq{cursor:default}
.sq.blank{border-color:transparent;background:none}
.week{display:flex;gap:6px;padding:3px}
.week .sq{width:28px;height:28px}
.month-days{display:grid;grid-template-columns:repeat(7,48px);gap:4px;padding:3px;text-align:center}
.month-days .wd{color:#555555;font-weight:700}
.day{width:48px;height:48px;font-weight:700}
.day.future{border-color:transparent;color:#767676;cursor:default;line-height:46px}
.s0{border-color:#767676;background:#ffffff}
.s1{border-color:#aeaeae;background:#aeaeae}
.s2{border-color:#484848;background:#484848}
.s3{border-color:#000000;background:#000000}
.s2,.s3{color:#ffffff}
.today{outline:2px solid #000000;outline-offset:1px}
@media (max-width:640px){.month-days{grid-template-columns:repeat(7,1fr)}.day{width:auto}}
"""

    /**
     * A Development project's pages (design 03, "On the computer"): the epic filter and Backlog link, the four columns and
     * their cards, the running task's black tag, the place a dragged card would land, the epic's totals, and the moves in
     * the ⋯ menus. The columns go two to a row, then one, on a narrower window. Nothing animates.
     */
    const val BOARD_STYLE = """
.bar .tabs{margin-top:0}
.board-bar{display:flex;flex-wrap:wrap;align-items:center;gap:0 36px;font-weight:700}
.board-bar .menu-list{max-width:min(560px,calc(100vw - 32px));overflow-wrap:anywhere}
.board-bar summary{justify-content:flex-start;text-align:left;overflow-wrap:anywhere}
.backlog-link,.close{display:inline-block;min-height:48px;padding:10px 0;font-weight:700;text-decoration:none}
.trail{overflow-wrap:anywhere}
.goal{margin:8px 0 0;overflow-wrap:anywhere}
.epic-progress{display:block;width:100%;height:14px;margin:12px 0 0;border:2px solid #000;border-radius:0;background:#fff;-webkit-appearance:none;appearance:none}
.epic-progress::-webkit-progress-bar{background:#fff}
.epic-progress::-webkit-progress-value{background:#000}
.epic-progress::-moz-progress-bar{background:#000}
.totals{display:flex;flex-wrap:wrap;gap:8px 48px;margin:12px 0 0}
.totals dt{font-size:16px;line-height:20px}
.totals dd{margin:0;font-size:24px;line-height:32px;font-weight:800}
.board{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:16px;margin-top:16px}
.col{padding:12px;background:#f2f2f2}
.col-head{display:flex;justify-content:space-between;gap:12px;font-size:16px;line-height:24px;font-weight:800;letter-spacing:.04em;text-transform:uppercase}
.col-head h2{margin:0;font:inherit}
.col-head>span{white-space:nowrap;text-transform:none}
.col .add{gap:8px;margin:8px 0 0}
.col .add .field{flex:1 1 100px;min-width:0;font-size:20px;line-height:32px}
.col .add .btn{min-height:44px;padding:8px 16px}
.cards{min-height:48px;margin:12px 0 0;padding:0;list-style:none}
.card{margin:0 0 8px;padding:4px 4px 12px 12px;border:2px solid #000;background:#fff}
.card[draggable=true]{cursor:grab}
.card.moving{border-style:dashed;color:#767676}
.card.editing{padding:12px}
.card .field{font-size:20px;line-height:32px}
.card .actions{flex-wrap:wrap;gap:8px 16px}
.card .actions .btn{padding:10px 16px}
.card-top{display:flex;justify-content:space-between;align-items:flex-start}
.card-text{flex:1 1 auto;min-width:0;padding-top:10px;font-weight:800;overflow-wrap:anywhere}
.card.done .card-text{color:#555;text-decoration:line-through}
.card-line{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:4px 12px;margin:0;padding-right:8px;color:#333;font-size:16px;line-height:24px;overflow-wrap:anywhere}
.card-line>span:first-child{min-width:0}
.timer{padding:0 6px;background:#000;color:#fff;font-size:16px;line-height:24px;font-weight:800;white-space:nowrap}
.landing{display:flex;align-items:center;justify-content:center;min-height:48px;margin:0 0 8px;border:2px dashed #000;color:#555;font-size:16px}
.board-list .timer{margin-right:12px}
.board-list td.e{text-align:right}
.board-list td.epic{min-width:160px;white-space:normal;overflow-wrap:anywhere}
.due{display:block;font-size:16px;line-height:24px;font-weight:500}
.move{margin:0}
.menu-head{display:block;padding:12px 20px 4px;color:#555;font-size:16px;line-height:20px;font-weight:800}
.menu-list button{display:block;width:100%;min-height:48px;padding:8px 20px;border:0;background:none;color:#000;font:inherit;font-weight:700;text-align:left;cursor:pointer}
.menu-list button:hover,.menu-list button:focus{text-decoration:underline}
.to-do{min-height:48px;padding:10px 0;border:0;background:none;color:#000;font:inherit;font-weight:700;white-space:nowrap;cursor:pointer}
.dim .card{border-color:#b3b3b3}
.dim .card-line,.dim .card.done .card-text,.dim .goal,.dim .totals,.dim .due,.dim .to-do{color:#b3b3b3}
.dim .col{background:#f9f9f9}
.dim .timer{background:#b3b3b3}
.dim .epic-progress{border-color:#b3b3b3}
.dim .epic-progress::-webkit-progress-value{background:#b3b3b3}
.dim .epic-progress::-moz-progress-bar{background:#b3b3b3}
@media (max-width:1100px){.board{grid-template-columns:repeat(2,minmax(0,1fr))}}
@media (max-width:640px){
.board{grid-template-columns:minmax(0,1fr)}
.backlog,.backlog tbody{display:block}
.backlog thead{display:none}
.backlog tr{display:grid;grid-template-columns:minmax(0,1fr) auto auto auto;align-items:center;gap:0 12px;border-bottom:2px solid #ddd}
.backlog td{border:0;padding:4px 0}
.backlog td.n{grid-column:1/-1;width:auto;padding-top:12px}
.backlog td.epic{min-width:0}
.backlog td.pt::after{content:" pt"}
.backlog td.pts::after{content:" pts"}
}
"""

    /**
     * Drag and drop on a Development project's board: while a card is dragged a dashed box shows where it would land, the
     * nearest place in its own priority as the phone orders a column (`data-rank`, with the running card always first),
     * and a drop sends the page's hidden form once, with the two cards it landed between by id. It is the same POST the ⋯
     * menus send, and the server decides the place again. It also closes an open ⋯ menu on a click elsewhere or Escape.
     */
    const val BOARD_SCRIPT = """
(function () {
  var board = document.getElementById("board");
  var form = document.getElementById("board-move");
  if (!board || !form) return;
  var dragged = null;
  var sent = false;
  var landing = document.createElement("li");
  landing.className = "landing";
  landing.setAttribute("aria-hidden", "true");
  landing.textContent = "Drop here";

  function columnOf(node) {
    if (node && node.nodeType === 3) node = node.parentNode;
    return node && node.closest ? node.closest(".col") : null;
  }

  function cardsIn(column) {
    return Array.prototype.filter.call(column.querySelectorAll(".card"), function (card) {
      return card !== dragged;
    });
  }

  function rank(card) {
    return Number(card.getAttribute("data-rank"));
  }

  // Where the dragged card would land in the column at this height: between cards[slot - 1] and cards[slot].
  function slotAt(column, cards, y) {
    if (dragged.hasAttribute("data-running") && !column.hasAttribute("data-stops")) return 0;
    var slot = 0;
    var first = 0;
    var last = 0;
    for (var i = 0; i < cards.length; i++) {
      var box = cards[i].getBoundingClientRect();
      if (y > box.top + box.height / 2) slot = i + 1;
      var leads = cards[i].hasAttribute("data-running");
      if (leads || rank(cards[i]) < rank(dragged)) first = i + 1;
      if (leads || rank(cards[i]) <= rank(dragged)) last = i + 1;
    }
    return Math.min(Math.max(slot, first), last);
  }

  function hideLanding() {
    if (landing.parentNode) landing.parentNode.removeChild(landing);
  }

  function endDrag() {
    if (dragged) dragged.classList.remove("moving");
    dragged = null;
    hideLanding();
  }

  Array.prototype.forEach.call(board.querySelectorAll(".card:not(.editing)"), function (card) {
    card.setAttribute("draggable", "true");
  });

  board.addEventListener("dragstart", function (event) {
    var card = event.target;
    if (sent || !card.classList || !card.classList.contains("card")) {
      event.preventDefault();
      return;
    }
    dragged = card;
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", card.getAttribute("data-task"));
    closeMenus(null);
    card.classList.add("moving");
  });

  // Only a card of this board is taken; anything else dragged over the page is left to the browser.
  document.addEventListener("dragover", function (event) {
    if (!dragged) return;
    var column = columnOf(event.target);
    if (!column) {
      hideLanding();
      return;
    }
    event.preventDefault();
    event.dataTransfer.dropEffect = "move";
    var cards = cardsIn(column);
    var next = cards[slotAt(column, cards, event.clientY)] || null;
    var list = column.querySelector(".cards");
    if (landing.parentNode !== list || landing.nextSibling !== next) list.insertBefore(landing, next);
  });

  document.addEventListener("drop", function (event) {
    if (!dragged) return;
    var column = columnOf(event.target);
    if (!column) return;
    event.preventDefault();
    if (sent) return;
    var from = columnOf(dragged);
    var cards = cardsIn(column);
    var slot = slotAt(column, cards, event.clientY);
    var before = cards[slot];
    var after = cards[slot - 1];
    var card = dragged;
    endDrag();
    if (from === column) {
      var all = cardsIn(column);
      if (all.indexOf(card) === slot) return;
    }
    sent = true;
    form.setAttribute("action", card.getAttribute("data-move"));
    form.elements["from"].value = from.getAttribute("data-state");
    form.elements["state"].value = column.getAttribute("data-state");
    form.elements["before"].value = before ? before.getAttribute("data-task") : "";
    form.elements["after"].value = after ? after.getAttribute("data-task") : "";
    form.submit();
  });

  document.addEventListener("dragend", endDrag);

  function closeMenus(except) {
    var open = document.querySelectorAll("details.menu[open]");
    for (var i = 0; i < open.length; i++) {
      if (!except || !open[i].contains(except)) open[i].removeAttribute("open");
    }
  }
  document.addEventListener("click", function (event) {
    closeMenus(event.target);
  });
  document.addEventListener("keydown", function (event) {
    if (event.key !== "Escape") return;
    var menu = document.querySelector("details.menu[open]");
    closeMenus(null);
    if (menu) menu.querySelector("summary").focus();
  });

  window.addEventListener("pageshow", function (event) {
    if (!event.persisted) return;
    sent = false;
    endDrag();
  });
})();
"""

    /**
     * Sends picked or dropped files at once and only once, shows the free-space and folder messages
     * before anything is sent, keeps the row menus and dialogs usable from the keyboard, counts the ticked
     * items for the selection bar, ticks or unticks them all, and resets the page when it comes back from the
     * back/forward cache.
     */
    const val FILES_SCRIPT = """
(function () {
  var form = document.getElementById("upload");
  var input = document.getElementById("upload-files");
  var label = document.getElementById("upload-label");
  var text = document.getElementById("upload-text");
  var msg = document.getElementById("upload-msg");
  var drop = document.getElementById("drop");
  var dialog = document.querySelector(".dialog");
  var sending = false;
  var idleText = text ? text.textContent : "";

  // Same units and rounding as the server: 999 B, 1.2 MB, 340 KB.
  function formatSize(bytes) {
    if (bytes < 1000) return bytes + " B";
    var units = ["KB", "MB", "GB", "TB"];
    var value = bytes / 1000;
    var i = 0;
    while (value >= 999.5 && i < units.length - 1) {
      value /= 1000;
      i++;
    }
    return (value < 9.95 ? value.toFixed(1) : String(Math.round(value))) + " " + units[i];
  }

  function show(message) {
    if (!msg) return;
    msg.textContent = message;
    msg.hidden = false;
  }

  function hideDrop() {
    if (drop) drop.hidden = true;
  }

  // True when the files fit; otherwise says so and returns false.
  function fits(files) {
    var free = form.getAttribute("data-free");
    if (free === null || free === "") return true;
    var total = 0;
    for (var i = 0; i < files.length; i++) total += files[i].size;
    var room = Number(free);
    if (total <= room) return true;
    show("Nothing was uploaded. These files need " + formatSize(total) + "; the phone has " + formatSize(room) + " free.");
    return false;
  }

  // Folders the drop skipped travel as "skipped" fields ahead of the file input, so the server reads them first.
  function clearSkipped() {
    var old = form.querySelectorAll("input[name=skipped]");
    for (var i = 0; i < old.length; i++) form.removeChild(old[i]);
  }

  // While an upload is sending, the folder trail and the list cannot be clicked away from.
  function setBusyPage(busy) {
    var parts = document.querySelectorAll("#files nav.trail, #files .files");
    for (var i = 0; i < parts.length; i++) {
      if (busy) {
        parts[i].setAttribute("inert", "");
      } else {
        parts[i].removeAttribute("inert");
      }
    }
  }

  function send(skippedNames) {
    sending = true;
    clearSkipped();
    for (var i = 0; i < skippedNames.length; i++) {
      var field = document.createElement("input");
      field.type = "hidden";
      field.name = "skipped";
      field.value = skippedNames[i];
      form.insertBefore(field, form.firstChild);
    }
    text.textContent = "Uploading…";
    label.setAttribute("aria-disabled", "true");
    setBusyPage(true);
    show("Uploading… keep this page open.");
    form.submit();
  }

  function pick() {
    if (sending || !input.files || input.files.length === 0) return;
    if (!fits(input.files)) {
      input.value = "";
      return;
    }
    send([]);
  }

  function hasFiles(event) {
    var types = event.dataTransfer && event.dataTransfer.types;
    if (!types) return false;
    for (var i = 0; i < types.length; i++) {
      if (types[i] === "Files") return true;
    }
    return false;
  }

  function dropAllowed() {
    return !sending && !document.querySelector(".dialog") && !!form && !!drop;
  }

  if (form && input && label && text && msg) {
    input.addEventListener("change", pick);

    // A drop is refused while an upload is sending or a dialog is open. The browser then never fires drop,
    // so this says why while the file is dragged over the page.
    // With a dialog open the page behind it is inert, so the dialog itself says it.
    var refused = function () {
      if (sending) {
        show("Wait for the upload to finish.");
        return;
      }
      var box = document.querySelector(".dialog");
      if (!box) return;
      var note = document.getElementById("drop-refused");
      var fresh = !note;
      if (fresh) {
        note = document.createElement("p");
        note.className = "msg";
        note.id = "drop-refused";
        note.setAttribute("role", "status");
        box.appendChild(note);
      }
      var say = function () {
        note.textContent = "Close this dialog to upload.";
      };
      // A status region announces changes made after it is on the page.
      if (fresh) {
        setTimeout(say, 100);
      } else {
        say();
      }
    };

    // A dragged file is always ours to handle, so the browser never opens it and leaves the page.
    var over = function (event) {
      if (!hasFiles(event)) return;
      event.preventDefault();
      var allowed = dropAllowed();
      try {
        event.dataTransfer.dropEffect = allowed ? "copy" : "none";
      } catch (ignored) {}
      if (allowed) {
        drop.hidden = false;
      } else if (event.type === "dragenter") {
        refused();
      }
    };
    document.addEventListener("dragenter", over);
    document.addEventListener("dragover", over);
    document.addEventListener("dragleave", function (event) {
      if (!drop || drop.hidden) return;
      var outside = event.clientX <= 0 || event.clientY <= 0 ||
        event.clientX >= window.innerWidth || event.clientY >= window.innerHeight;
      if (event.relatedTarget === null || outside) hideDrop();
    });
    document.addEventListener("drop", function (event) {
      if (!hasFiles(event)) return;
      event.preventDefault();
      hideDrop();
      if (!dropAllowed()) {
        refused();
        return;
      }
      var data = event.dataTransfer;
      var files = [];
      var skipped = [];
      var items = data.items;
      if (items && items.length > 0 && items[0].webkitGetAsEntry) {
        for (var i = 0; i < items.length; i++) {
          if (items[i].kind !== "file") continue;
          var entry = items[i].webkitGetAsEntry();
          if (entry && entry.isDirectory) {
            skipped.push(entry.name);
            continue;
          }
          var file = items[i].getAsFile();
          if (file) files.push(file);
        }
      } else {
        for (var j = 0; j < data.files.length; j++) files.push(data.files[j]);
      }
      if (files.length === 0) {
        if (skipped.length > 0) show("Folders can't be uploaded. Open the folder and drop its files.");
        return;
      }
      if (!fits(files)) return;
      var placed = false;
      try {
        var transfer = new DataTransfer();
        for (var k = 0; k < files.length; k++) transfer.items.add(files[k]);
        input.files = transfer.files;
        placed = true;
      } catch (first) {
        if (skipped.length === 0) {
          try {
            input.files = data.files;
            placed = true;
          } catch (second) {}
        }
      }
      if (!placed || input.files.length === 0) {
        show("Your browser can't upload dropped files here. Use Upload files.");
        return;
      }
      send(skipped);
    });
  } else {
    // A folder Android keeps to itself has no upload: a dragged file is refused, never opened in place of the page.
    var refuse = function (event) {
      if (!hasFiles(event)) return;
      event.preventDefault();
      try {
        event.dataTransfer.dropEffect = "none";
      } catch (ignored) {}
    };
    document.addEventListener("dragover", refuse);
    document.addEventListener("drop", refuse);
  }

  // Forms marked data-once go out a single time; the button goes off after the submit has started.
  var onceForms = document.querySelectorAll("form[data-once]");
  function submitButtons(each) {
    for (var i = 0; i < onceForms.length; i++) {
      var buttons = onceForms[i].querySelectorAll("button[type=submit]");
      for (var j = 0; j < buttons.length; j++) each(buttons[j]);
    }
  }
  var locked = false;
  var cancelLink = dialog ? dialog.querySelector("a[data-cancel]") : null;

  // A sent dialog form shows what it is doing and cannot be cancelled until the answer comes back.
  function lockDialog() {
    locked = true;
    submitButtons(function (button) {
      var busy = button.getAttribute("data-busy");
      if (busy) {
        if (button.getAttribute("data-idle") === null) button.setAttribute("data-idle", button.textContent);
        button.textContent = busy;
      }
      button.disabled = true;
    });
    if (cancelLink && cancelLink.hasAttribute("href")) {
      cancelLink.setAttribute("data-href", cancelLink.getAttribute("href"));
      cancelLink.removeAttribute("href");
      cancelLink.setAttribute("aria-disabled", "true");
    }
  }

  function unlockDialog() {
    locked = false;
    submitButtons(function (button) {
      var idle = button.getAttribute("data-idle");
      if (idle !== null) button.textContent = idle;
      button.disabled = false;
    });
    if (cancelLink && cancelLink.getAttribute("data-href") !== null) {
      cancelLink.setAttribute("href", cancelLink.getAttribute("data-href"));
      cancelLink.removeAttribute("data-href");
      cancelLink.removeAttribute("aria-disabled");
    }
  }

  Array.prototype.forEach.call(onceForms, function (once) {
    once.addEventListener("submit", function (event) {
      if (once.getAttribute("data-sent") === "1") {
        event.preventDefault();
        return;
      }
      once.setAttribute("data-sent", "1");
      setTimeout(lockDialog, 0);
    });
  });

  // Row menus: one open at a time, closed by a click elsewhere or Escape.
  function openMenus() {
    return document.querySelectorAll("details.menu[open]");
  }
  document.addEventListener("toggle", function (event) {
    var opened = event.target;
    if (!opened || !opened.open || !opened.classList || !opened.classList.contains("menu")) return;
    var all = openMenus();
    for (var i = 0; i < all.length; i++) {
      if (all[i] !== opened) all[i].removeAttribute("open");
    }
  }, true);
  document.addEventListener("click", function (event) {
    var all = openMenus();
    for (var i = 0; i < all.length; i++) {
      if (!all[i].contains(event.target)) all[i].removeAttribute("open");
    }
  });
  // A menu closes when focus leaves it.
  document.addEventListener("focusout", function (event) {
    var target = event.target;
    var menu = target && target.closest ? target.closest("details.menu") : null;
    if (!menu || !menu.open) return;
    var next = event.relatedTarget;
    if (next && menu.contains(next)) return;
    if (next) menu.removeAttribute("open");
  });
  document.addEventListener("keydown", function (event) {
    if (event.key !== "Escape" && event.key !== "Esc") return;
    if (locked) return;
    var all = openMenus();
    if (all.length > 0) {
      var summary = all[0].querySelector("summary");
      for (var i = 0; i < all.length; i++) all[i].removeAttribute("open");
      if (summary) summary.focus();
      return;
    }
    if (dialog && dialog.getAttribute("data-cancel")) {
      window.location.href = dialog.getAttribute("data-cancel");
    }
  });

  // Selection (screen 27a): the bar says how many items are ticked, the header box ticks or unticks every
  // row, and Clear unticks them in place. A page behind a dialog is inert and keeps what the server drew.
  var page = document.getElementById("files");
  var selectionForm = document.getElementById("selection");
  var selectAll = document.getElementById("select-all");
  var selCount = document.getElementById("sel-count");
  var selClear = document.getElementById("sel-clear");
  var selecting = !!page && !!selectionForm && !page.hasAttribute("inert");

  function rowBoxes() {
    return document.querySelectorAll("#files input.cb[name=item]");
  }

  function showSelection() {
    var boxes = rowBoxes();
    var ticked = 0;
    for (var i = 0; i < boxes.length; i++) {
      if (boxes[i].checked) ticked++;
    }
    if (ticked > 0) {
      page.classList.add("selecting");
    } else {
      page.classList.remove("selecting");
    }
    if (selCount) selCount.textContent = ticked + " selected";
    if (selectAll) {
      selectAll.checked = boxes.length > 0 && ticked === boxes.length;
      selectAll.indeterminate = ticked > 0 && ticked < boxes.length;
    }
  }

  function tickAll(ticked) {
    var boxes = rowBoxes();
    for (var i = 0; i < boxes.length; i++) boxes[i].checked = ticked;
    showSelection();
  }

  if (selecting) {
    if (selectAll) {
      selectAll.hidden = false;
      selectAll.addEventListener("change", function () {
        tickAll(selectAll.checked);
      });
    }
    page.addEventListener("change", function (event) {
      var box = event.target;
      if (box && box.name === "item" && box.classList && box.classList.contains("cb")) showSelection();
    });
    if (selClear) {
      selClear.addEventListener("click", function (event) {
        event.preventDefault();
        tickAll(false);
        // The bar and its Clear are gone now; keep focus in the list.
        if (selectAll) selectAll.focus();
      });
    }
    showSelection();
  }

  // Rename: select the name without its extension so typing keeps ".epub".
  var base = document.querySelector("input[data-select-base]");
  if (base) {
    base.focus();
    var dot = base.value.lastIndexOf(".");
    if (dot > 0 && base.setSelectionRange) {
      base.setSelectionRange(0, dot);
    } else {
      base.select();
    }
  }

  window.addEventListener("pageshow", function (event) {
    if (!event.persisted) return;
    sending = false;
    if (text) text.textContent = idleText;
    if (label) label.removeAttribute("aria-disabled");
    if (input) input.value = "";
    for (var i = 0; i < onceForms.length; i++) onceForms[i].removeAttribute("data-sent");
    unlockDialog();
    if (form) clearSkipped();
    setBusyPage(false);
    if (msg) msg.hidden = true;
    var note = document.getElementById("drop-refused");
    if (note) note.parentNode.removeChild(note);
    hideDrop();
    // The browser may bring the boxes back ticked or not; count them again.
    if (selecting) showSelection();
  });
})();
"""
}
