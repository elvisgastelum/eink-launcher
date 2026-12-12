package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LanRouterTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 0L
    private lateinit var root: File
    private lateinit var outside: File
    private lateinit var auth: LanAuth
    private lateinit var router: LanRouter
    private val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)

    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        outside = temp.newFolder("outside")
        File(outside, "secret.txt").writeText("TOP-SECRET")
        File(root, "Books/Calibre").mkdirs()
        File(root, "Books/Dune.epub").apply {
            writeBytes(ByteArray(1_200_000) { 7 })
            setLastModified(millis("2026-12-09T10:00:00Z"))
        }
        File(root, "Books/Notes on reading.pdf").apply {
            writeBytes(ByteArray(340_000))
            setLastModified(millis("2026-12-08T10:00:00Z"))
        }
        File(root, "Books/The Hobbit.epub").apply {
            writeBytes(ByteArray(880_000))
            setLastModified(millis("2026-11-30T10:00:00Z"))
        }
        File(root, "Books/Calibre").setLastModified(millis("2026-12-02T10:00:00Z"))
        auth = LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })
        router = LanRouter(SharedStorage(root), auth, LanPages("E-Ink Launcher", clock)) { it == HOST }
    }

    private fun get(target: String, cookie: String? = null, host: String? = HOST): HttpResponse =
        router.handle(rawRequest("GET", target, host, listOfNotNull(cookie?.let { "Cookie" to it })))

    private fun postPin(
        pin: String,
        next: String = "/",
        cookie: String? = null,
        origin: String? = "http://$HOST",
        host: String? = HOST,
    ): HttpResponse {
        val headers = listOfNotNull(
            "Content-Type" to "application/x-www-form-urlencoded",
            origin?.let { "Origin" to it },
            cookie?.let { "Cookie" to it },
        )
        val body = "pin=${UrlCoding.encode(pin, keepSlash = false)}&next=${UrlCoding.encode(next, keepSlash = false)}"
        return router.handle(rawRequest("POST", "/signin", host, headers, body))
    }

    private fun cookieNamed(response: HttpResponse, name: String): String? =
        response.headerValues("Set-Cookie").firstOrNull { it.startsWith("$name=") }

    /** Signs in and returns the `name=value` pair to send back as a Cookie header. */
    private fun signIn(): String = cookieNamed(postPin("482913"), LanRouter.SESSION_COOKIE)!!.substringBefore(';')

    /** Follows a sign-in POST the way a browser does: GET the Location with the notice cookie. */
    private fun follow(response: HttpResponse): HttpResponse {
        assertEquals(303, response.status)
        val notice = cookieNamed(response, LanRouter.NOTICE_COOKIE)?.substringBefore(';')
        return get(response.header("Location")!!, cookie = notice)
    }

    private fun written(response: HttpResponse): ByteArray =
        ByteArrayOutputStream().also { HttpWriter.write(response, it) }.toByteArray()

    @Test
    fun signedOutRootShowsThePinPage() {
        val response = get("/")
        assertEquals(200, response.status)
        val html = response.bodyText()
        assertTrue(html.contains("<h1>E-Ink Launcher</h1>"))
        assertTrue(html.contains("Enter the PIN shown on the phone."))
        assertTrue(html.contains("""<form id="pin-form" method="post" action="/signin">"""))
        assertTrue(html.contains("""<input type="hidden" name="next" value="/">"""))
        assertTrue(html.contains(">Open</button>"))
        assertTrue(html.contains("Opens on its own after the 6th digit."))
        assertTrue(html.contains("requestSubmit"))
        assertTrue(html.contains("<title>E-Ink Launcher</title>"))
    }

    @Test
    fun signedOutFolderShowsThePinPageThatReturnsThere() {
        val html = get("/files?path=Books/The%20Hobbit").bodyText()
        assertTrue(html.contains("""name="next" value="/files?path=Books/The%20Hobbit""""))
        assertTrue(get("/files?path=../outside").bodyText().contains("""name="next" value="/files""""))
    }

    @Test
    fun signedOutDownloadShowsThePinPageForItsFolderAndNoFile() {
        val response = get("/download?path=Books/Dune.epub")
        assertEquals(403, response.status)
        assertTrue(response.body is HttpResponse.Body.Bytes)
        assertTrue(response.bodyText().contains("""name="next" value="/files?path=Books""""))
        assertNull(response.header("Content-Disposition"))
    }

    @Test
    fun otherSignedOutRequestsGoToThePinPage() {
        listOf("/anything", "/signin", "/download/x").forEach {
            val response = get(it)
            assertEquals(it, 303, response.status)
            assertEquals(it, "/", response.header("Location"))
        }
        val post = router.handle(rawRequest("POST", "/upload", HOST, listOf("Origin" to "http://$HOST")))
        assertEquals(303, post.status)
        assertEquals("/files", post.header("Location"))
    }

    @Test
    fun rightPinSignsInWithAStrictHttpOnlySessionCookie() {
        val response = postPin("482913", next = "/files?path=Books")
        assertEquals(303, response.status)
        assertEquals("/files?path=Books", response.header("Location"))
        val cookie = cookieNamed(response, LanRouter.SESSION_COOKIE)!!
        val token = cookie.substringAfter('=').substringBefore(';')
        assertEquals(32, Base64.getUrlDecoder().decode(token).size)
        val attributes = cookie.split(';').map { it.trim() }.drop(1)
        assertEquals(listOf("Path=/", "HttpOnly", "SameSite=Strict"), attributes)
        assertFalse("Ends with the browser session", cookie.contains("Max-Age") || cookie.contains("Expires"))

        val files = get("/files?path=Books", cookie = cookie.substringBefore(';'))
        assertEquals(200, files.status)
        assertTrue(files.bodyText().contains("Dune.epub"))
    }

    @Test
    fun nextOutsideThePageIsIgnored() {
        listOf("//evil.example/", "http://evil.example/", "/\\evil.example", "/files?path=Books\r\nX-A: b", "/?path=Books\r\nX-A: b", "/download?path=x")
            .forEach { next ->
                now += LanAuth.MIN_CHECK_INTERVAL_NANOS
                assertEquals(next, "/", postPin("482913", next = next).header("Location"))
            }
    }

    /**
     * Browsers send the page's real Origin on its own POST only when the referrer policy is not
     * no-referrer (under no-referrer they send `Origin: null`). Pins the policy, then signs in with the
     * headers a browser sends under it.
     */
    @Test
    fun theSitesOwnPinFormSignsInWithTheHeadersABrowserSends() {
        val page = get("/")
        assertEquals("same-origin", page.header("Referrer-Policy"))
        assertTrue(page.bodyText().contains("""<meta name="referrer" content="same-origin">"""))
        val response = router.handle(
            rawRequest(
                "POST",
                "/signin",
                HOST,
                listOf(
                    "Content-Type" to "application/x-www-form-urlencoded",
                    "Origin" to "http://$HOST",
                    "Referer" to "http://$HOST/",
                    "Sec-Fetch-Site" to "same-origin",
                    "Sec-Fetch-Mode" to "navigate",
                ),
                "next=%2F&pin=482913",
            ),
        )
        assertEquals(303, response.status)
        assertTrue(cookieNamed(response, LanRouter.SESSION_COOKIE) != null)
    }

    @Test
    fun wrongPinRedirectsBackAndShowsTheTriesLeftOnce() {
        val response = postPin("111111", next = "/files?path=Books")
        assertEquals(303, response.status)
        assertEquals("/files?path=Books", response.header("Location"))
        assertNull(cookieNamed(response, LanRouter.SESSION_COOKIE))

        val page = follow(response)
        assertEquals(200, page.status)
        assertTrue(page.bodyText().contains("Wrong PIN. 4 tries left."))
        assertTrue(page.bodyText().contains("""aria-invalid="true""""))
        val cleared = cookieNamed(page, LanRouter.NOTICE_COOKIE)!!
        assertTrue(cleared, cleared.contains("Max-Age=0"))

        assertFalse(get("/files?path=Books").bodyText().contains("Wrong PIN"))
    }

    @Test
    fun rightPinsBetweenWrongOnesNeverResetTheCountThatStopsSharing() {
        repeat(3) {
            repeat(LanAuth.MAX_WRONG_PINS - 1) { postPin("111111") }
            assertTrue(cookieNamed(postPin("482913"), LanRouter.SESSION_COOKIE) != null)
        }
        // 12 wrong PINs and never a new one: the 15th stops sharing, and the page says so before it comes.
        val thirteenth = follow(postPin("111111")).bodyText()
        assertTrue(thirteenth, thirteenth.contains("Wrong PIN. 2 more wrong PINs stop sharing."))
        val fourteenth = follow(postPin("111111")).bodyText()
        assertTrue(fourteenth, fourteenth.contains("Wrong PIN. 1 more wrong PIN stops sharing."))

        val last = postPin("111111")
        assertEquals(403, last.status)
        assertTrue(
            last.bodyText(),
            last.bodyText().contains("Too many wrong PINs. Sharing stopped on the phone after 15 wrong PINs, counted since sharing started."),
        )
    }

    @Test
    fun aNewPinMadeJustBeforeTheStopSaysSo() {
        repeat(2) {
            repeat(LanAuth.MAX_WRONG_PINS - 1) { postPin("111111") }
            assertTrue(cookieNamed(postPin("482913"), LanRouter.SESSION_COOKIE) != null)
        }
        postPin("111111")
        assertTrue(cookieNamed(postPin("482913"), LanRouter.SESSION_COOKIE) != null)
        // 9 wrong PINs so far; a row of 5 more makes a new PIN at the 14th, one before the stop.
        repeat(LanAuth.MAX_WRONG_PINS - 1) { postPin("111111") }
        val renewed = follow(postPin("111111")).bodyText()
        assertTrue(renewed, renewed.contains("Wrong PIN. The phone now shows a new PIN. 1 more wrong PIN stops sharing."))
        assertEquals(403, postPin("111111").status)
    }

    @Test
    fun oneTryLeftIsSingular() {
        repeat(3) { postPin("111111") }
        assertTrue(follow(postPin("111111")).bodyText().contains("Wrong PIN. 1 try left."))
    }

    @Test
    fun theFifthWrongPinMakesANewPinAndSaysSo() {
        repeat(4) { postPin("111111") }
        val page = follow(postPin("111111"))
        assertTrue(page.bodyText().contains("Wrong PIN. The phone now shows a new PIN."))
        assertEquals("105726", auth.pin)
    }

    @Test
    fun malformedPinSaysWhatToEnterAndUsesNoTry() {
        val page = follow(postPin("12a"))
        assertTrue(page.bodyText().contains("Enter the 6 digits shown on the phone."))
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
    }

    @Test
    fun forgedNoticeCookiesShowNothing() {
        listOf("wrong-9", "wrong-0", "wrong-<b>", "renewed2", "<script>").forEach {
            val html = get("/", cookie = "${LanRouter.NOTICE_COOKIE}=$it").bodyText()
            assertFalse(it, html.contains("""role="alert""""))
        }
    }

    @Test
    fun crossOriginSignInIsRefusedWithoutUsingATry() {
        assertEquals(403, postPin("482913", origin = "http://evil.example").status)
        assertEquals(403, postPin("482913", origin = "null").status)
        val crossSite = router.handle(
            rawRequest(
                "POST",
                "/signin",
                HOST,
                listOf(
                    "Sec-Fetch-Site" to "cross-site",
                    "Content-Type" to "application/x-www-form-urlencoded",
                ),
                "pin=482913",
            ),
        )
        assertEquals(403, crossSite.status)
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
    }

    @Test
    fun signInWhileSignedInSkipsTheCheck() {
        val cookie = signIn()
        val response = postPin("000000", next = "/files?path=Books", cookie = cookie)
        assertEquals(303, response.status)
        assertEquals("/files?path=Books", response.header("Location"))
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
    }

    @Test
    fun unknownHostsAreRefused() {
        assertEquals(400, get("/", host = "evil.example").status)
        assertEquals(400, get("/", host = null).status)
        assertEquals(400, postPin("482913", host = "evil.example", origin = "http://evil.example").status)
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
    }

    @Test
    fun filesPageListsFoldersFirstWithSizeDateAndTrail() {
        val response = get("/files?path=Books", cookie = signIn())
        assertEquals(200, response.status)
        val html = response.bodyText()
        val order = listOf("Calibre", "Dune.epub", "Notes on reading.pdf", "The Hobbit.epub").map { html.indexOf(">$it<") }
        assertTrue("Rows in order: $order", order.all { it >= 0 } && order == order.sorted())
        listOf("1.2 MB", "340 KB", "880 KB", "Dec 9", "Dec 8", "Nov 30", "Dec 2", "—").forEach {
            assertTrue(it, html.contains(">$it<"))
        }
        assertTrue(html.contains("""<a href="/files">Storage</a>"""))
        assertTrue(html.contains("""<span aria-current="page">Books</span>"""))
        assertTrue(html.contains("""<a href="/files?path=Books/Calibre">"""))
        assertTrue(html.contains("""<a class="dl" href="/download?path=Books/Dune.epub" aria-label="Download Dune.epub" download>Download</a>"""))
        assertTrue(html.contains("""href="/download?path=Books/Notes%20on%20reading.pdf""""))
        // A folder has no Download link of its own: its .zip is in the ⋯ menu.
        assertFalse(html.contains("aria-label=\"Download Calibre\""))
        assertTrue(html.contains("<title>Books · E-Ink Launcher</title>"))
    }

    @Test
    fun rootPageIsStorage() {
        val html = get("/files", cookie = signIn()).bodyText()
        assertTrue(html.contains("""<span aria-current="page">Storage</span>"""))
        assertTrue(html.contains("""<a href="/files?path=Books">"""))
        assertTrue(get("/files?path=", cookie = signIn()).bodyText().contains("""<span aria-current="page">Storage</span>"""))
    }

    @Test
    fun deeperTrailLinksEveryParent() {
        val html = get("/files?path=Books/Calibre", cookie = signIn()).bodyText()
        assertTrue(html.contains("""<a href="/files">Storage</a> / <a href="/files?path=Books">Books</a> / <span aria-current="page">Calibre</span>"""))
        assertTrue(html.contains("This folder is empty."))
    }

    @Test
    fun dateFromAnotherYearShowsTheYear() {
        File(root, "old.txt").apply {
            writeText("x")
            setLastModified(millis("2025-03-04T10:00:00Z"))
        }
        assertTrue(get("/files", cookie = signIn()).bodyText().contains(">Mar 4, 2025<"))
    }

    @Test
    fun missingFolderIs404WithALinkToTheNearestFolder() {
        val response = get("/files?path=Books/Nope/Deeper", cookie = signIn())
        assertEquals(404, response.status)
        assertTrue(response.bodyText().contains("Folder not found."))
        assertTrue(response.bodyText().contains("""<a class="btn filled" href="/files?path=Books">Open Books</a>"""))
    }

    @Test
    fun aFilePathOpensItsFolder() {
        val response = get("/files?path=Books/Dune.epub", cookie = signIn())
        assertEquals(303, response.status)
        assertEquals("/files?path=Books", response.header("Location"))
    }

    @Test
    fun downloadStreamsTheFileAsAnAttachment() {
        val response = get("/download?path=Books/Dune.epub", cookie = signIn())
        assertEquals(200, response.status)
        assertEquals("application/octet-stream", response.header("Content-Type"))
        assertEquals("attachment; filename=\"Dune.epub\"; filename*=UTF-8''Dune.epub", response.header("Content-Disposition"))
        val bytes = written(response)
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.contains("Content-Length: 1200000\r\n"))
        val body = bytes.copyOfRange(text.indexOf("\r\n\r\n") + 4, bytes.size)
        assertTrue(body.contentEquals(ByteArray(1_200_000) { 7 }))
    }

    @Test
    fun downloadNamesAreSafeInTheHeader() {
        File(root, "Ünï \"quote\";x.txt").writeText("x")
        val response = get("/download?path=${UrlCoding.encode("Ünï \"quote\";x.txt")}", cookie = signIn())
        assertEquals(
            "attachment; filename=\"_n_ _quote_;x.txt\"; filename*=UTF-8''%C3%9Cn%C3%AF%20%22quote%22%3Bx.txt",
            response.header("Content-Disposition"),
        )
    }

    @Test
    fun downloadOfAMissingFileOrOfStorageItselfIs404() {
        val cookie = signIn()
        // A folder downloads as a .zip (LanRouterWriteTest).
        assertEquals(404, get("/download?path=Books/Nope.epub", cookie = cookie).status)
        assertEquals(404, get("/download", cookie = cookie).status)
    }

    @Test
    fun traversalAttemptsNeverServeFilesOutsideStorage() {
        val cookie = signIn()
        val attempts = mapOf(
            "/download?path=../outside/secret.txt" to 400,
            "/download?path=..%2Foutside%2Fsecret.txt" to 400,
            "/download?path=%2e%2e%2foutside%2fsecret.txt" to 400,
            "/download?path=Books%2F..%2F..%2Foutside%2Fsecret.txt" to 400,
            "/download?path=%2F${UrlCoding.encode(outside.path.drop(1))}%2Fsecret.txt" to 400,
            "/download?path=Books%5C..%5C..%5Coutside%5Csecret.txt" to 400,
            "/download?path=%252e%252e%252foutside%252fsecret.txt" to 404,
            "/download?path=..%252foutside%252fsecret.txt" to 404,
            "/files?path=..%2F..%2F" to 400,
            "/files?path=%2Fetc" to 400,
        )
        attempts.forEach { (target, status) ->
            val response = get(target, cookie = cookie)
            assertEquals(target, status, response.status)
            assertTrue(target, response.body is HttpResponse.Body.Bytes)
            assertFalse(target, response.bodyText().contains("TOP-SECRET"))
        }
        assertTrue(get("/files?path=..%2F..%2F", cookie = cookie).bodyText().contains("This address isn&#39;t a folder on the phone."))
    }

    @Test
    fun oldFolderLinkWithATraversalNeverServesOutside() {
        val cookie = signIn()
        val old = get("/?path=..%2F..%2F", cookie = cookie)
        assertEquals(303, old.status)
        val response = get(old.header("Location")!!, cookie = cookie)
        assertEquals(400, response.status)
        assertFalse(response.bodyText().contains("TOP-SECRET"))
    }

    @Test
    fun linksLeadingOutsideAreRefusedAndHidden() {
        Files.createSymbolicLink(File(root, "Books/escape").toPath(), outside.toPath())
        Files.createSymbolicLink(File(root, "Books/secret.txt").toPath(), File(outside, "secret.txt").toPath())
        val cookie = signIn()
        val listing = get("/files?path=Books", cookie = cookie).bodyText()
        assertFalse(listing.contains("escape"))
        assertFalse(listing.contains("secret.txt"))
        assertEquals(404, get("/files?path=Books/escape", cookie = cookie).status)
        assertEquals(404, get("/download?path=Books/escape/secret.txt", cookie = cookie).status)
        assertEquals(404, get("/download?path=Books/secret.txt", cookie = cookie).status)
    }

    @Test
    fun namesThePathCheckRefusesAreListedWithoutLinks() {
        File(root, "Books/odd\\name.txt").writeText("x")
        File(root, "Books/odd\\folder").mkdirs()
        val html = get("/files?path=Books", cookie = signIn()).bodyText()
        assertTrue(html.contains(">odd\\name.txt<"))
        assertTrue(html.contains("</span>odd\\folder<"))
        assertFalse(html.contains("odd%5C"))
    }

    @Test
    fun fileNamesAreEscapedInThePage() {
        File(root, "<b onmouseover=\"x\">'&.txt").writeText("x")
        val html = get("/files", cookie = signIn()).bodyText()
        assertTrue(html.contains("&lt;b onmouseover=&quot;x&quot;&gt;&#39;&amp;.txt"))
        assertFalse(html.contains("<b onmouseover"))
    }

    @Test
    fun pagesCarryAStrictContentSecurityPolicyMatchingTheirScriptAndStyle() {
        val response = get("/")
        val csp = response.header("Content-Security-Policy")!!
        val html = response.bodyText()
        fun hashOf(tag: String): String {
            val content = Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).find(html)!!.groupValues[1]
            val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
            return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'"
        }
        assertTrue(csp, csp.contains("default-src 'none'"))
        assertTrue(csp, csp.contains("script-src ${hashOf("script")}"))
        assertTrue(csp, csp.contains("style-src ${hashOf("style")}"))
        assertTrue(csp, csp.contains("form-action 'self'"))
        assertTrue(csp, csp.contains("frame-ancestors 'none'"))
        assertTrue(csp, csp.contains("base-uri 'none'"))
    }

    @Test
    fun everyResponseIsUncachedAndUnsniffed() {
        val cookie = signIn()
        listOf(
            get("/"),
            get("/anything"),
            get("/", host = "evil.example"),
            get("/files?path=Books", cookie = cookie),
            get("/download?path=Books/Dune.epub", cookie = cookie),
            get("/nope", cookie = cookie),
            router.rejected(400),
        ).forEach {
            assertEquals("no-store", it.header("Cache-Control"))
            assertEquals("nosniff", it.header("X-Content-Type-Options"))
            assertEquals("same-origin", it.header("Referrer-Policy"))
        }
    }

    @Test
    fun onlyGetAndPostAreAllowed() {
        listOf("PUT", "HEAD", "DELETE").forEach {
            val response = router.handle(rawRequest(it, "/"))
            assertEquals(it, 405, response.status)
            assertEquals("GET, POST", response.header("Allow"))
        }
        assertEquals(405, router.handle(rawRequest("POST", "/", headers = listOf("Cookie" to signIn()))).status)
    }

    @Test
    fun unknownPagesAre404WhenSignedIn() {
        assertEquals(404, get("/nope", cookie = signIn()).status)
        assertEquals(404, get("/favicon.ico").status)
    }

    @Test
    fun sameOriginNeedsAMatchingOriginOrASameOriginFetch() {
        fun check(vararg headers: Pair<String, String>) = router.isSameOrigin(rawRequest("POST", "/signin", HOST, headers.toList()))
        assertTrue(check("Origin" to "http://$HOST"))
        assertFalse(check("Origin" to "http://evil.example"))
        assertFalse(check("Origin" to "https://$HOST"))
        assertFalse(check("Origin" to "null"))
        assertTrue(check("Origin" to "null", "Sec-Fetch-Site" to "same-origin"))
        assertFalse(check("Origin" to "null", "Sec-Fetch-Site" to "cross-site"))
        assertTrue(check("Sec-Fetch-Site" to "same-origin"))
        assertFalse(check("Sec-Fetch-Site" to "same-site"))
        assertFalse(check("Sec-Fetch-Site" to "cross-site"))
        assertTrue("Non-browser clients send neither", check())
    }

    private companion object {
        const val HOST = "192.168.1.5:8080"
    }
}
