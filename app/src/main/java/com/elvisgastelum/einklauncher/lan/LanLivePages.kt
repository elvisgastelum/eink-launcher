package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock

/**
 * What makes a page live (MVP-113): the revision of what it shows, the script that keeps its connection to [LIVE_PATH]
 * and shows "● Live", and the policy that lets that one script reach this site.
 *
 * [drawing] recognizes a page by its address, so every page under `/tasks` is live without doing anything itself. A
 * revision is a hash or a date and never holds a name or a text. What each page's revision covers:
 *
 * - Tasks pages: everything the tasks file holds, today's date, and the minute while a task's timer runs.
 * - The hub: everything the tasks file holds, and today's date. Its free space is as of the last refresh.
 * - A folder: its entries as the page lists them ([SharedStorage.revision]). Nothing signals a change made by another
 *   app, so the folder's own date is glanced at meanwhile ([SharedStorage.glance]); a file that only grew is found when
 *   the connection is renewed.
 * - A dialog or the edit field: nothing. The page is never refreshed, as that would lose what is typed, but it keeps
 *   its connection, so an open dialog counts as an open page.
 */
internal class LanLivePages(private val storage: SharedStorage, private val tasks: TasksRepository?, private val clock: Clock) {
    private enum class Kind(val param: String) { HUB("hub"), TASKS("tasks"), FILES("files"), DIALOG("dialog") }

    /** A page about to be drawn, with the [revision] from just before. */
    inner class Drawing internal constructor(private val address: String, private val isRefreshed: Boolean, private val revision: String) {
        /** [response] with the live script when it is a whole page; anything else as it is. [policy] is the site's own. */
        fun addTo(response: HttpResponse, policy: String): HttpResponse {
            val html = response.bodyText()
            // Texts are escaped, so the only tags that read so are the layout's own.
            val head = html.indexOf("</head>")
            val end = html.lastIndexOf("</body>")
            if (response.status != 200 || head < 0 || end < head) return response
            val refresh = if (isRefreshed) " data-refresh" else ""
            val script = """<script data-live="${LanPages.escape(address)}" data-rev="${LanPages.escape(revision)}"$refresh>$SCRIPT</script>"""
            val page = html.substring(0, head) + "<style>$STYLE</style>\n" + html.substring(head, end) + script + "\n" + html.substring(end)
            return HttpResponse(response.status, response.headers, HttpResponse.Body.Bytes(page.toByteArray(Charsets.UTF_8)))
                .withHeaders(listOf(LanRouter.POLICY to livePolicy(policy)))
        }
    }

    /** The page a signed-in [request] is about to get, or null when it does not ask for one that can be live. */
    fun drawing(request: HttpRequest): Drawing? {
        if (request.method != "GET") return null
        val path = request.path
        val kind = when {
            path == LanPages.HUB_PATH -> Kind.HUB
            path == LanPages.FILES_PATH -> Kind.FILES
            path in LanRouter.DIALOG_ROUTES || path in LanTasks.DIALOG_ROUTES -> Kind.DIALOG
            path == LanPages.TASKS_PATH || path.startsWith(LanPages.TASKS_PATH + "/") -> Kind.TASKS
            else -> return null
        }
        val folder = request.query["path"].orEmpty()
        val address = "$LIVE_PATH?page=${kind.param}" + if (kind == Kind.FILES) "&path=" + UrlCoding.encode(folder) else ""
        val revision = try {
            revision(kind, folder)
        } catch (e: RuntimeException) {
            // Differs from every real one, so the page refreshes once it can be read.
            UNREAD
        }
        return Drawing(address, isRefreshed = kind != Kind.DIALOG, revision)
    }

    /** What a page's connection waits for, or null when [request] does not say. */
    fun watch(request: HttpRequest, isAllowed: () -> Boolean): LiveWatch? {
        val kind = Kind.entries.firstOrNull { it.param == request.query["page"] } ?: return null
        val known = request.query["rev"] ?: return null
        val folder = request.query["path"].orEmpty()
        val glance = if (kind == Kind.FILES) ({ storage.glance(folder) }) else null
        return LiveWatch(known, isAllowed, glance) { revision(kind, folder) }
    }

    /** Throws [IllegalStateException] when the tasks cannot be read right now. */
    private fun revision(kind: Kind, folder: String): String = when (kind) {
        Kind.HUB -> tasksRevision(withMinutes = false)
        Kind.TASKS -> tasksRevision(withMinutes = true)
        Kind.FILES -> storage.revision(folder)
        Kind.DIALOG -> NOTHING
    }

    private fun tasksRevision(withMinutes: Boolean): String {
        val repository = tasks ?: return NOTHING
        val stored = checkNotNull(runBlocking { withTimeoutOrNull(READ_TIMEOUT_MS) { repository.revision() } }) { "The tasks file cannot be read" }
        val minute = if (withMinutes && stored.isTimerRunning) "-${clock.millis() / MINUTE_MS}" else ""
        return "${stored.id}-${repository.calendar().today}$minute"
    }

    companion object {
        /** A page's live connection: `?page=` and, for a folder, `&path=` say what it shows, `&rev=` its revision. */
        const val LIVE_PATH = "/live"
        private const val NOTHING = "none"
        private const val UNREAD = "unread"
        private const val READ_TIMEOUT_MS = 2_000L
        private const val MINUTE_MS = 60_000L

        /** The site's [policy] for a live page: this style and script too, and connections to this site only. */
        private fun livePolicy(policy: String): String = policy
            .replaceFirst("style-src ", "style-src $STYLE_HASH ")
            .replaceFirst("script-src ", "script-src $SCRIPT_HASH ") + "; connect-src 'self'"

        /** "● Live" as drawn on screens 30, 31 and 33: at the end of the top line, or in the hub's top right corner. */
        private const val STYLE = """
.live{display:inline-flex;align-items:center;gap:8px;font-weight:700;white-space:nowrap}
.live i{width:13px;height:13px;border:2px solid currentColor;border-radius:50%;background:currentColor}
.live.off i{background:none}
.hubline .live{margin-left:auto;padding-left:16px}
.hub .live{position:absolute;top:24px;right:24px}
"""

        /**
         * Keeps one request open to the phone ([LanLive]): its head means "connected", its end gives the revision now.
         * When that is not the one the page shows, the page reloads its own address, so the phone checks and draws it
         * as for any visit. It waits while that would lose something: a field with the cursor or unsaved text, a dialog,
         * an open menu, an edit row, ticked files, a drag, an upload, selected text, a pressed button, or a page on its
         * way out; and while the page is not visible. The scroll position, and the place in a sideways scrolled part,
         * come back after the reload; the address keeps the view, tab and filter.
         *
         * A failed connection is tried again after 1 s, then up to every 30 s, and at once when the page is shown again
         * or the computer is back online. A signed-out page stops asking and, once nothing is lost by it, reloads to the
         * PIN page. Nothing here is needed for the page to work, and without it no Live sign shows.
         */
        const val SCRIPT = """
(function () {
  var me = document.currentScript;
  if (!me || !window.fetch || !window.AbortController) return;
  var address = me.getAttribute("data-live");
  var shown = me.getAttribute("data-rev");
  var refreshes = me.hasAttribute("data-refresh");
  var KEEP = "lan-live-place";
  // The phone ends a connection after 20 s; one that says nothing for longer is dead.
  var SILENT_MS = 26000;
  var FIRST_RETRY_MS = 1000;
  var LAST_RETRY_MS = 30000;
  var latest = shown;
  var live = false;
  var signedOut = false;
  var request = null;
  var startedAt = 0;
  var retryIn = FIRST_RETRY_MS;
  var retryTimer = 0;
  var silentTimer = 0;
  var settleTimer = 0;
  var leavingUntil = 0;
  var draggedAt = 0;
  var pressed = false;

  var sign = document.createElement("span");
  sign.className = "live off";
  sign.appendChild(document.createElement("i")).setAttribute("aria-hidden", "true");
  var word = sign.appendChild(document.createElement("span"));
  function say(text, isLive) {
    live = isLive;
    sign.className = isLive ? "live" : "live off";
    if (word.textContent !== text) word.textContent = text;
    var line = document.querySelector(".hubline") || document.querySelector("main.hub");
    if (line && !sign.parentNode) line.appendChild(sign);
  }

  function each(selector, use) {
    Array.prototype.forEach.call(document.querySelectorAll(selector), use);
  }

  function isEdited(field) {
    if (field.tagName === "SELECT") {
      var usual = 0;
      for (var i = 0; i < field.options.length; i++) {
        if (field.options[i].defaultSelected) usual = i;
      }
      return field.selectedIndex !== usual;
    }
    if (field.type === "checkbox" || field.type === "radio") return field.checked;
    if (field.type === "file") return field.files.length > 0;
    return field.type !== "hidden" && field.value !== field.defaultValue;
  }

  // True while a reload would lose something the person is doing.
  function isBusy() {
    var at = document.activeElement;
    if (at && at.matches("input:not([type=checkbox]):not([type=radio]):not([type=file]), textarea, select, [contenteditable]")) return true;
    if (document.querySelector(".dialog, [role=dialog], .editing, details[open], .moving, [aria-disabled=true]")) return true;
    if (pressed || Date.now() - draggedAt < 1000 || Date.now() < leavingUntil) return true;
    var selection = window.getSelection && window.getSelection();
    if (selection && !selection.isCollapsed) return true;
    var edited = false;
    each("input, textarea, select", function (field) {
      if (!edited && isEdited(field)) edited = true;
    });
    return edited;
  }

  // The key and position of a part of the page that may be scrolled sideways, to find it again after the reload.
  function eachScrolled(use) {
    var seen = {};
    each("main *", function (part) {
      if (part.scrollWidth <= part.clientWidth) return;
      var name = part.id || part.className || part.tagName;
      seen[name] = (seen[name] || 0) + 1;
      use(part, name + " " + seen[name]);
    });
  }

  // What a control does, to give it the keyboard's focus again after the reload.
  function nameOf(control) {
    return [control.tagName, control.getAttribute("href"), control.getAttribute("aria-label"), control.textContent].join("|");
  }

  function refresh() {
    var place = { at: location.href, x: window.scrollX, y: window.scrollY, parts: {}, focus: null };
    eachScrolled(function (part, key) {
      if (part.scrollLeft) place.parts[key] = part.scrollLeft;
    });
    var at = document.activeElement;
    try {
      if (at && at !== document.body && at.matches(":focus-visible")) place.focus = nameOf(at);
    } catch (old) {}
    // A selection kept in the address would tick again what was unticked since.
    var target = location.pathname + location.search.replace(/([?&])sel=[^&]*&?/, "$1").replace(/[?&]$/, "");
    place.at = location.origin + target;
    try {
      sessionStorage.setItem(KEEP, JSON.stringify(place));
    } catch (full) {}
    leavingUntil = Date.now() + 10000;
    if (target === location.pathname + location.search) {
      location.reload();
    } else {
      location.replace(target);
    }
  }

  function restore() {
    var place = null;
    try {
      place = JSON.parse(sessionStorage.getItem(KEEP));
      sessionStorage.removeItem(KEEP);
    } catch (none) {}
    if (!place || place.at !== location.origin + location.pathname + location.search) return;
    eachScrolled(function (part, key) {
      if (place.parts[key]) part.scrollLeft = place.parts[key];
    });
    window.scrollTo(place.x, place.y);
    if (!place.focus) return;
    var found = false;
    each("main a, main button, main summary, main input", function (control) {
      if (found || nameOf(control) !== place.focus) return;
      found = true;
      control.focus({ preventScroll: true });
    });
  }

  // Refreshes, and returns true, once nothing is lost by it; until then it looks again twice a second, without
  // asking the phone.
  function settle() {
    clearTimeout(settleTimer);
    if (!refreshes || (latest === shown && !signedOut) || document.hidden) return false;
    if ((live || signedOut) && !isBusy()) {
      refresh();
      return true;
    }
    settleTimer = setTimeout(settle, 500);
    return false;
  }

  function drop() {
    clearTimeout(retryTimer);
    clearTimeout(silentTimer);
    var old = request;
    request = null;
    if (old) old.abort();
  }

  function failed() {
    drop();
    // A page on its way out cuts its own connection; it does not say so.
    if (Date.now() >= leavingUntil) say("Reconnecting…", false);
    retryTimer = setTimeout(connect, retryIn);
    retryIn = Math.min(retryIn * 2, LAST_RETRY_MS);
  }

  function connect() {
    if (signedOut) return;
    drop();
    var mine = new AbortController();
    request = mine;
    startedAt = Date.now();
    silentTimer = setTimeout(failed, SILENT_MS);
    fetch(address + "&rev=" + encodeURIComponent(latest), {
      signal: mine.signal, cache: "no-store", credentials: "same-origin", redirect: "error"
    }).then(function (answer) {
      if (request !== mine) return null;
      if (answer.status === 403) {
        signedOut = true;
        drop();
        say("Signed out", false);
        settle();
        return null;
      }
      if (answer.status === 503) {
        // Enough other pages are live: this one works as before, and asks again now and then.
        drop();
        say("Not live", false);
        retryTimer = setTimeout(connect, retryIn);
        retryIn = Math.min(retryIn * 2, LAST_RETRY_MS);
        return null;
      }
      if (!answer.ok) throw new Error("Not connected");
      say("Live", true);
      settle();
      return answer.text().then(function (text) {
        if (request !== mine) return;
        // Only a whole answer: a phone that cuts off right after the head is not asked again every second.
        retryIn = FIRST_RETRY_MS;
        latest = text.trim() || latest;
        if (!settle()) connect();
      });
    }).catch(function () {
      if (request === mine) failed();
    });
  }

  // Back from sleep, another tab or a lost Wi-Fi: a connection from before may be dead without a word.
  function wake() {
    if (document.hidden) return;
    if (!live || Date.now() - startedAt > SILENT_MS) {
      retryIn = FIRST_RETRY_MS;
      connect();
    }
    settle();
  }

  document.addEventListener("visibilitychange", wake);
  window.addEventListener("online", wake);
  window.addEventListener("offline", failed);
  window.addEventListener("pageshow", function (event) {
    if (!event.persisted) return;
    leavingUntil = 0;
    connect();
  });
  window.addEventListener("pagehide", drop);
  // A link or a form has been used: the page is on its way out, unless it was a download.
  window.addEventListener("beforeunload", function () {
    leavingUntil = Date.now() + 10000;
  });
  document.addEventListener("pointerdown", function () {
    pressed = true;
  }, true);
  ["pointerup", "pointercancel", "dragend"].forEach(function (type) {
    document.addEventListener(type, function () {
      // After the click that follows.
      setTimeout(function () {
        pressed = false;
      }, 0);
    }, true);
  });
  ["dragstart", "dragover"].forEach(function (type) {
    document.addEventListener(type, function () {
      draggedAt = Date.now();
    }, true);
  });

  restore();
  connect();
})();
"""

        private val STYLE_HASH = LanPages.sha256(STYLE)
        private val SCRIPT_HASH = LanPages.sha256(SCRIPT)
    }
}
