package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Every page of the LAN file site, as plain HTML and CSS in the black-and-white style of the approved
 * design (screens 26 and 27 in `docs/design/redesign/`). The only script is the PIN page's auto-submit.
 *
 * Later tickets extend this one module: MVP-77 fills [toolbar] (New folder, Upload files) and adds the ⋯
 * menu in [rowActions]; MVP-78 adds a checkbox column in [row]. Every name from the phone goes through
 * [escape], and every path in a link through [folderHref] or [downloadHref].
 *
 * [clock] gives the phone's time zone and the current year for file dates.
 */
class LanPages(private val title: String, private val clock: Clock) {

    /** Allows only this module's own style and script, by hash; nothing loads from anywhere else. */
    val contentSecurityPolicy: String =
        "default-src 'none'; style-src ${sha256(STYLE)}; script-src ${sha256(PIN_SCRIPT)}; " +
            "img-src 'none'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"

    /**
     * Screen 26: the PIN form. [next] is where a right PIN leads (already checked to stay on this site);
     * [notice] is the message after a failed try, if any.
     */
    fun pinPage(next: String, notice: String?): String {
        val described = if (notice != null) "pin-msg pin-hint" else "pin-hint"
        val invalid = if (notice != null) """ aria-invalid="true"""" else ""
        val message = notice?.let { """<p class="msg" id="pin-msg" role="alert">${escape(it)}</p>""" }.orEmpty()
        return layout(
            pageTitle = escape(title),
            body = """
<main class="pin">
<h1>${escape(title)}</h1>
<form id="pin-form" method="post" action="/signin">
<label class="sub" for="pin">Enter the PIN shown on the phone.</label>
<input type="hidden" name="next" value="${escape(next)}">
<input class="pinbox" id="pin" name="pin" type="text" inputmode="numeric" autocomplete="off" autocapitalize="off" spellcheck="false" autofocus required aria-describedby="$described"$invalid>
$message
<button class="btn filled" id="pin-open" type="submit">Open</button>
</form>
<p class="hint" id="pin-hint">Opens on its own after the 6th digit.</p>
</main>
<script>$PIN_SCRIPT</script>""",
        )
    }

    /**
     * Screen 27: one folder. [segments] are the folder's names from the root; [entries] are its rows in
     * order, or null when Android does not let the app read it.
     */
    fun filesPage(segments: List<String>, entries: List<StorageEntry>?): String {
        val content = when {
            entries == null -> """<p class="empty">Android doesn't let apps read this folder.</p>"""
            entries.isEmpty() -> """<p class="empty">This folder is empty.</p>"""
            else -> entries.joinToString("\n", prefix = "<table class=\"files\">\n", postfix = "\n</table>") {
                row(segments, it)
            }
        }
        return layout(
            pageTitle = "${escape(segments.lastOrNull() ?: ROOT_NAME)} · ${escape(title)}",
            body = """
<main class="files-page">
<header class="bar">
<nav class="trail" aria-label="Folder">${trail(segments)}</nav>
<div class="tools">${toolbar(segments)}</div>
</header>
$content
</main>""",
        )
    }

    /** A short page with one message and one way on, such as "Folder not found." with "Open Books". */
    fun messagePage(message: String, linkLabel: String, linkHref: String): String = layout(
        pageTitle = escape(title),
        body = """
<main class="pin">
<h1>${escape(title)}</h1>
<p class="sub">${escape(message)}</p>
<a class="btn filled" href="${escape(linkHref)}">${escape(linkLabel)}</a>
</main>""",
    )

    /** "Dec 9" in the phone's time zone, with the year added when it is not this year. */
    fun formatDate(millis: Long): String {
        val date = Instant.ofEpochMilli(millis).atZone(clock.zone).toLocalDate()
        val format = if (date.year == LocalDate.now(clock).year) SAME_YEAR else OTHER_YEAR
        return date.format(format)
    }

    /** "Storage / Books / Calibre": every parent is a link, the current folder is underlined text. */
    private fun trail(segments: List<String>): String {
        val names = listOf(ROOT_NAME) + segments
        return names.indices.joinToString(" / ") { i ->
            val name = escape(names[i])
            if (i == names.lastIndex) {
                """<span aria-current="page">$name</span>"""
            } else {
                """<a href="${folderHref(segments.take(i))}">$name</a>"""
            }
        }
    }

    /** The buttons at the top right. Empty in MVP-76; MVP-77 adds New folder and Upload files. */
    @Suppress("UNUSED_PARAMETER")
    private fun toolbar(segments: List<String>): String = ""

    private fun row(segments: List<String>, entry: StorageEntry): String {
        val path = segments + entry.name
        val name = escape(entry.name)
        // A name the path check refuses (a backslash or a control character) is shown but not linked.
        val reachable = SharedStorage.isValidRelativePath(entry.name)
        val nameCell = when {
            !entry.isFolder -> name
            reachable -> """<a href="${folderHref(path)}"><span class="ico" aria-hidden="true">📁</span>$name</a>"""
            else -> """<span class="ico" aria-hidden="true">📁</span>$name"""
        }
        val size = if (entry.isFolder) "—" else formatSize(entry.size)
        val actions = if (reachable) rowActions(path, entry) else ""
        return "<tr><td class=\"n\">$nameCell</td><td class=\"s\">$size</td>" +
            "<td class=\"d\">${formatDate(entry.modifiedMillis)}</td><td class=\"a\">$actions</td></tr>"
    }

    /** The actions at the end of a row: Download for files. MVP-77 adds the ⋯ menu here. */
    private fun rowActions(path: List<String>, entry: StorageEntry): String =
        if (entry.isFolder) {
            ""
        } else {
            """<a class="dl" href="${downloadHref(path)}" aria-label="Download ${escape(entry.name)}" download>Download</a>"""
        }

    private fun layout(pageTitle: String, body: String): String = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="same-origin">
<title>$pageTitle</title>
<style>$STYLE</style>
</head>
<body>$body
</body>
</html>
"""

    companion object {
        private const val ROOT_NAME = "Storage"
        private val SAME_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
        private val OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

        /** The link to a folder: `/` for the root, else `/?path=Books/Calibre` with each name encoded. */
        fun folderHref(segments: List<String>): String =
            if (segments.isEmpty()) "/" else "/?path=" + UrlCoding.encode(segments.joinToString("/"))

        fun downloadHref(segments: List<String>): String =
            "/download?path=" + UrlCoding.encode(segments.joinToString("/"))

        /** Escapes text for HTML content and quoted attribute values. */
        fun escape(text: String): String {
            val out = StringBuilder(text.length + 16)
            for (c in text) {
                when (c) {
                    '&' -> out.append("&amp;")
                    '<' -> out.append("&lt;")
                    '>' -> out.append("&gt;")
                    '"' -> out.append("&quot;")
                    '\'' -> out.append("&#39;")
                    else -> out.append(c)
                }
            }
            return out.toString()
        }

        /**
         * "340 KB", "1.2 MB": decimal units, rounded first and then given a unit, with one decimal below 10.
         */
        fun formatSize(bytes: Long): String {
            if (bytes < 1000) return "$bytes B"
            val units = listOf("KB", "MB", "GB", "TB")
            var value = bytes / 1000.0
            var unit = 0
            while (value >= 999.5 && unit < units.lastIndex) {
                value /= 1000.0
                unit++
            }
            return if (value < 9.95) {
                String.format(Locale.ROOT, "%.1f %s", value, units[unit])
            } else {
                "${value.roundToLong()} ${units[unit]}"
            }
        }

        private fun sha256(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'"
        }

        /**
         * Keeps only digits, sends the form when the 6th digit arrives, and never sends it twice: after the
         * first submit the field is read-only and Open is off until the page is shown again.
         */
        private const val PIN_SCRIPT = """
(function () {
  var form = document.getElementById("pin-form");
  var input = document.getElementById("pin");
  var open = document.getElementById("pin-open");
  var sent = false;
  var count = 0;
  function lock() {
    sent = true;
    input.readOnly = true;
    open.disabled = true;
  }
  form.addEventListener("submit", function (event) {
    if (sent) {
      event.preventDefault();
      return;
    }
    lock();
  });
  input.addEventListener("input", function () {
    var digits = input.value.replace(/[^0-9]/g, "").slice(0, 6);
    if (digits !== input.value) input.value = digits;
    var reached = digits.length === 6 && count < 6;
    count = digits.length;
    if (!reached || sent) return;
    if (form.requestSubmit) {
      form.requestSubmit();
    } else {
      lock();
      form.submit();
    }
  });
  window.addEventListener("pageshow", function (event) {
    if (!event.persisted) return;
    sent = false;
    count = 0;
    input.readOnly = false;
    open.disabled = false;
    input.value = "";
    input.focus();
  });
})();
"""

        private const val STYLE = """
*{box-sizing:border-box}
html{background:#fff;color:#000;-webkit-text-size-adjust:100%}
body{margin:0;font-family:Inter,system-ui,-apple-system,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;font-size:20px;line-height:28px;font-weight:600}
a{color:#000}
.pin{max-width:640px;margin:0 auto;padding:96px 24px;text-align:center}
h1{margin:0;font-size:40px;line-height:48px;font-weight:800}
.sub{display:block;margin:8px 0 0;color:#333}
.pinbox{display:block;width:100%;max-width:440px;margin:40px auto 0;padding:0 0 4px;border:0;border-bottom:4px solid #000;border-radius:0;background:none;color:#000;font:inherit;font-size:48px;line-height:64px;font-weight:800;letter-spacing:.3em;text-align:center;outline:none}
.msg{margin:16px 0 0;font-weight:700}
.btn{display:inline-block;min-height:48px;margin-top:32px;padding:10px 36px;border:0;border-radius:0;background:none;color:#000;font:inherit;font-weight:700;text-decoration:none;cursor:pointer}
.filled{background:#000;color:#fff}
.btn:disabled{background:#ccc;color:#fff;cursor:default}
.hint{margin:24px 0 0;color:#666}
.files-page{max-width:1400px;margin:0 auto;padding:40px 56px}
.bar{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:16px;min-height:72px}
.trail{font-size:32px;line-height:40px;font-weight:800}
.trail a{text-decoration:none}
.trail [aria-current]{text-decoration:underline}
.tools{display:flex;gap:16px}
.files{width:100%;margin-top:24px;border-collapse:collapse}
.files td{padding:20px 24px 20px 0;border-bottom:2px solid #ddd;vertical-align:middle;white-space:nowrap}
.files td.n{width:100%;font-weight:700;white-space:normal;overflow-wrap:anywhere}
.files td.n a{text-decoration:none}
.ico{margin-right:8px}
.files td.s,.files td.d{font-weight:500}
.files td.a{padding-right:0;text-align:right}
.dl{display:inline-block;min-height:48px;padding:10px 0;font-weight:700;text-decoration:none}
.empty{margin:24px 0 0;color:#666}
:focus-visible{outline:3px solid #000;outline-offset:3px}
@media (max-width:640px){.files-page{padding:24px 16px}.trail{font-size:24px;line-height:32px}.files td.d{display:none}}
"""
    }
}
