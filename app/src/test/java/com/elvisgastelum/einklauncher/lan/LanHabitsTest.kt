package com.elvisgastelum.einklauncher.lan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitHeatMap
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.ui.tasks.habits.DARK_SHADE
import com.elvisgastelum.einklauncher.ui.tasks.habits.LIGHT_SHADE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Base64
import java.util.Locale

/**
 * The computer's habit pages (MVP-139): a Habit tracker shows each habit's year as squares in the phone's shades, with
 * month labels and its line, and a click on a day of the year up to today does what the phone's month page does
 * ([TasksRepository.fixHabitDay]). A future day, a day of another year, a habit that is not the project's, or a project
 * that is no longer a Habit tracker stores nothing. "Now" is Thursday 2026-12-10 with UK weeks ([TasksSite]).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanHabitsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val job = Job()
    private lateinit var store: PhoneFirstStore
    private lateinit var phone: TasksRepository
    private lateinit var site: TasksSite
    private lateinit var cookie: String
    private var tracker = 0L
    private var read = 0L
    private var water = 0L
    private var meditate = 0L

    @Before
    fun setUp() {
        val real = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), file())
        store = PhoneFirstStore(real)
        phone = TasksRepository(real)
        site = TasksSite(temp.root, store)
        cookie = site.signIn()
        tracker = site.seed { createProject(name = "Habits", type = ProjectType.HABIT_TRACKER)!! }
        read = habit(tracker, "Read 20 pages")
        water = habit(tracker, "Water", kind = HabitKind.COUNT, target = 8)
        meditate = habit(tracker, "Meditate", schedule = HabitSchedule.TimesAWeek(times = 3))
        site.seed {
            fixHabitDay(read, day(8))
            fixHabitDay(read, day(9))
            tickHabit(read)
            fixHabitDay(water, day(8))
            fixHabitDay(water, day(9))
            fixHabitDay(meditate, day(7))
            fixHabitDay(meditate, day(8))
            fixHabitDay(meditate, day(9))
        }
    }

    @After
    fun tearDown() {
        site.close()
        runBlocking { job.cancelAndJoin() }
    }

    // The year

    @Test
    fun aHabitTrackerShowsEachHabitsYearWithItsLine() {
        val response = site.get("/tasks?project=$tracker", cookie)

        assertEquals(200, response.status)
        val page = response.bodyText()
        assertFalse(page.contains("Habit trackers open on the phone for now."))
        assertTrue(page.contains("""<h1 class="trail">Habits</h1>"""))
        assertTrue(
            page.contains(
                """<nav class="tabs" aria-label="View"><a href="/tasks?project=$tracker" aria-current="page">Year</a>""" +
                    """<a href="/tasks?project=$tracker&amp;view=month">Month</a>""" +
                    """<a href="/tasks?project=$tracker&amp;view=list">List</a></nav>""",
            ),
        )
        assertTrue(page.contains("Click a past day to tick or untick it. Future days do nothing."))
        assertEquals(
            listOf(
                "Read 20 pages" to "Every day · streak 3 · best 3 · 3 days this year",
                "Water" to "8 a day · 8 a day on average · target met 2 days",
                "Meditate" to "3 times a week · streak 1 week · best 1 week · 3 days this year",
            ),
            listOf(read, water, meditate).map { id -> head(page, id) },
        )
        // No add field: a Habit tracker has no list to add to from here.
        assertFalse(page.contains("""class="add""""))
    }

    @Test
    fun theYearHasEveryWeekOfTheYearWithMonthLabelsAndOnlyItsDaysUpToTodayClick() {
        val page = site.get("/tasks?project=$tracker", cookie).bodyText()
        val section = section(page, read)
        val map = HabitHeatMap.year(habitOf(read), history().of(read), site.repository.calendar(), year = 2026)

        // 2026 in UK weeks: Monday 29 Dec 2025 to Sunday 3 Jan 2027, 53 columns of 7 squares.
        assertEquals(53, map.weeks.size)
        assertEquals(53 * 7, Regex("""class="sq[ "]""").findAll(section).count())
        val clickable = squares(section)
        val days = generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }.takeWhile { !it.isAfter(day(10)) }.toList()
        assertEquals(days, clickable.map { it.date })
        assertEquals(listOf(day(10)), clickable.filter { it.today }.map { it.date })
        assertEquals("Thursday, 10 December 2026", clickable.last().label)
        assertTrue(section.contains("""<form class="year" method="post" action="/tasks/habit-day?project=$tracker&amp;habit=$read">"""))

        // One label cell per column, the month's short name over the column of its 1st, as on the phone.
        val labels = Regex("""<div class="months" aria-hidden="true">(.*?)</div>""").find(section)!!.groupValues[1]
        val cells = Regex("""<span>([^<]*)</span>""").findAll(labels).map { it.groupValues[1] }.toList()
        assertEquals(53, cells.size)
        val expected = List(53) { column ->
            map.months.firstOrNull { it.first == column }?.second?.month?.getDisplayName(TextStyle.SHORT, Locale.UK).orEmpty()
        }
        assertEquals(expected, cells)
        assertEquals(Month.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.UK) }, cells.filter { it.isNotEmpty() })
        assertEquals(Month.JANUARY.getDisplayName(TextStyle.SHORT, Locale.UK), cells.first())
    }

    @Test
    fun eachSquareTakesThePhonesShadeInBlackGreysAndWhite() {
        // Water's month: 8 (done) on the 1st, 4 on the 2nd, 2 on the 3rd and nothing on the 4th, made on the 1st.
        val drink = site.seed {
            site.clock.now = Instant.parse("2026-12-01T12:00:00Z")
            val id = addHabit(tracker, HabitDraft(name = "Drink", kind = HabitKind.COUNT, target = 8, schedule = HabitSchedule.EveryDay, group = null))!!
            fixHabitDay(id, day(1))
            site.clock.now = Instant.parse("2026-12-02T12:00:00Z")
            repeat(4) { tickHabit(id) }
            site.clock.now = Instant.parse("2026-12-03T12:00:00Z")
            repeat(2) { tickHabit(id) }
            site.clock.now = Instant.parse(TasksSite.NOW)
            id
        }
        val page = site.get("/tasks?project=$tracker", cookie).bodyText()
        val shown = squares(section(page, drink)).associate { it.date to it.shade }

        assertEquals("s3", shown[day(1)])
        assertEquals("s2", shown[day(2)])
        assertEquals("s1", shown[day(3)])
        assertEquals("s0", shown[day(4)])
        // Every day of the year up to today takes the phone's shade; a day before the habit's start is open, as on the
        // phone's month page.
        val map = HabitHeatMap.year(habitOf(drink), history().of(drink), site.repository.calendar(), year = 2026)
        val phone = map.weeks.flatten().filter { it.date.year == 2026 && !it.date.isAfter(day(10)) }.associate { day ->
            day.date to when (day.shade) {
                HabitShade.BLANK, HabitShade.EMPTY -> "s0"
                HabitShade.LIGHT -> "s1"
                HabitShade.DARK -> "s2"
                HabitShade.BLACK -> "s3"
            }
        }
        assertEquals(phone, shown)
        assertEquals("mixed", squares(section(page, drink)).single { it.date == day(2) }.checked)
        assertEquals("true", squares(section(page, drink)).single { it.date == day(1) }.checked)
        assertEquals("false", squares(section(page, drink)).single { it.date == day(4) }.checked)

        // The four shades are the phone's: an outlined white square, its light and dark greys, and black.
        val style = Regex("<style>(.*?)</style>", RegexOption.DOT_MATCHES_ALL).find(page)!!.groupValues[1]
        val light = hex(lerp(Color.White, Color.Black, LIGHT_SHADE))
        val dark = hex(lerp(Color.White, Color.Black, DARK_SHADE))
        assertTrue(style, style.contains(".s0{border-color:#767676;background:#ffffff}"))
        assertTrue(style, style.contains(".s1{border-color:$light;background:$light}"))
        assertTrue(style, style.contains(".s2{border-color:$dark;background:$dark}"))
        assertTrue(style, style.contains(".s3{border-color:#000000;background:#000000}"))
        val habitStyle = style.substring(style.indexOf(".habit{"))
        Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\\b").findAll(habitStyle).forEach { match ->
            val digits = match.groupValues[1].let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it }
            assertTrue("${match.value} is not a grey", digits.chunked(2).distinct().size == 1)
        }
    }

    @Test
    fun theHabitsPageStyleAddsToTheTasksPagesAndIsAllowedByTheContentSecurityPolicy() {
        fun style(target: String): Pair<String, String> {
            val css = Regex("<style>(.*?)</style>", RegexOption.DOT_MATCHES_ALL).find(site.get(target, cookie).bodyText())!!.groupValues[1]
            val hash = "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(css.toByteArray())) + "'"
            return css to hash
        }
        val (hubCss, hubHash) = style("/")
        val inbox = site.seed { createProject(name = "Inbox", type = ProjectType.TO_DO)!! }
        val (tasksCss, tasksHash) = style("/tasks?project=$inbox")
        val (habitsCss, habitsHash) = style("/tasks?project=$tracker")
        assertTrue(habitsCss.startsWith(tasksCss))
        assertFalse(tasksCss.contains(".habit{"))
        val csp = site.get("/tasks?project=$tracker", cookie).header("Content-Security-Policy")!!
        // The fourth style is a Development project's page (LanBoardTest).
        assertTrue(csp, csp.contains("style-src $hubHash $tasksHash $habitsHash '"))
        assertTrue(csp, csp.startsWith("default-src 'none';"))
        assertFalse(csp, csp.contains("unsafe-inline"))
        assertFalse(site.get("/tasks?project=$tracker", cookie).bodyText().contains(" style=\""))
    }

    // Fixing a day

    @Test
    fun clickingAPastDayStoresWhatThePhonesMonthPageStores() {
        // A twin file, fixed by the phone's own call.
        val twinJob = Job()
        val twinStore = TasksDataStore.create(CoroutineScope(Dispatchers.IO + twinJob), File(temp.newFolder(), "tasks.preferences_pb"))
        val twin = TasksRepository(dataStore = twinStore, clock = site.clock, zone = { ZoneOffset.UTC }, locale = { Locale.UK })
        val current = runBlocking { store.data.first() }
        runBlocking {
            twinStore.edit { prefs ->
                prefs.clear()
                prefs += current
            }
        }

        for ((id, date) in listOf(read to day(5), water to day(5), water to day(8), read to day(10))) {
            val response = fix(id, date)
            assertEquals("$id $date", 303, response.status)
            assertEquals("/tasks?project=$tracker", response.header("Location"))
            runBlocking { twin.fixHabitDay(id, date) }
            assertEquals("$id $date", runBlocking { twinStore.data.first().asMap() }, stored())
        }
        assertEquals(1, history().count(read, day(5)))
        assertEquals(8, history().count(water, day(5)))
        assertEquals(0, history().count(water, day(8)))
        assertEquals(0, history().count(read, day(10)))
        runBlocking { twinJob.cancelAndJoin() }
    }

    @Test
    fun aFixKeepsEveryOtherStoredKeyAndASecondClickRestoresTheFileByteForByte() {
        // Data this version cannot read stays as it is: a habit entry, another habit's days and a later version's key.
        val unreadableHabit = """{"id":"later","name":7}"""
        val otherDays = """"99":{"someday":1,"2026-12-01":"lots"}"""
        runBlocking {
            store.edit { prefs ->
                prefs[habitsKey] = prefs[habitsKey]!!.removeSuffix("]") + ",$unreadableHabit]"
                prefs[historyKey] = prefs[historyKey]!!.removeSuffix("}") + ",$otherDays}"
                prefs[laterKey] = "from a later version"
            }
        }
        val before = stored()
        val bytes = file().readBytes()
        store.edits = 0

        assertEquals(303, fix(read, LocalDate.of(2026, 3, 4)).status)

        assertEquals("one click is one edit", 1, store.edits)
        val fixed = stored()
        assertEquals(before - historyKey, fixed - historyKey)
        assertNotEquals(before[historyKey], fixed[historyKey])
        assertTrue(fixed[historyKey].toString().contains(otherDays))
        assertEquals(1, history().count(read, LocalDate.of(2026, 3, 4)))

        assertEquals(303, fix(read, LocalDate.of(2026, 3, 4)).status)

        assertEquals(before, stored())
        assertTrue(bytes.contentEquals(file().readBytes()))
    }

    @Test
    fun aFutureDayADayOfAnotherYearOrAnUnreadableDayStoresNothing() {
        val before = stored()
        val bytes = file().readBytes()
        store.edits = 0
        listOf(
            "2026-12-11" to "A future day can't be ticked.",
            "2027-01-04" to "A future day can't be ticked.",
            "2025-12-31" to "Only the days of 2026 can be ticked here.",
            "2025-06-01" to "Only the days of 2026 can be ticked here.",
            "2026-02-30" to "That day couldn't be read.",
            "10/12/2026" to "That day couldn't be read.",
            "" to "That day couldn't be read.",
        ).forEach { (date, message) ->
            val response = site.post("/tasks/habit-day?project=$tracker&habit=$read", cookie, "date" to date)
            assertEquals(date, 400, response.status)
            assertTrue(date, response.bodyText().contains(LanPages.escape(message)))
            assertTrue(date, response.bodyText().contains("""<a class="btn filled" href="/tasks?project=$tracker">Open Habits</a>"""))
        }
        val missing = site.post("/tasks/habit-day?project=$tracker&habit=$read", cookie)
        assertEquals(400, missing.status)
        assertTrue(missing.bodyText().contains(LanPages.escape("That day couldn't be read.")))
        assertEquals("a refused day makes no edit", 0, store.edits)
        assertEquals(before, stored())
        assertTrue(bytes.contentEquals(file().readBytes()))
    }

    @Test
    fun anUnknownHabitOrOneOfAnotherProjectStoresNothing() {
        val others = site.seed { createProject(name = "Others", type = ProjectType.HABIT_TRACKER)!! }
        val stretch = habit(others, "Stretch")
        val before = stored()
        store.edits = 0
        for (target in listOf(
            "/tasks/habit-day?project=$tracker&habit=999",
            "/tasks/habit-day?project=$tracker&habit=$stretch",
            "/tasks/habit-day?project=$tracker&habit=-1",
            "/tasks/habit-day?project=$tracker",
        )) {
            val response = site.post(target, cookie, "date" to "2026-12-05")
            assertEquals(target, 404, response.status)
            assertTrue(target, response.bodyText().contains("This habit is no longer on the phone."))
        }
        val gone = site.post("/tasks/habit-day?project=999&habit=$read", cookie, "date" to "2026-12-05")
        assertEquals(404, gone.status)
        assertTrue(gone.bodyText().contains("This project is no longer on the phone."))
        assertEquals("an unknown habit or project makes no edit", 0, store.edits)
        assertEquals(before, stored())
    }

    @Test
    fun aHabitInAProjectThatIsNotAHabitTrackerIsRefused() {
        val ideas = site.seed { createProject(name = "Ideas", type = ProjectType.SIMPLE_LIST)!! }
        val stray = habit(ideas, "Stray")
        val before = stored()

        val response = site.post("/tasks/habit-day?project=$ideas&habit=$stray", cookie, "date" to "2026-12-05")

        assertEquals(400, response.status)
        assertTrue(response.bodyText().contains("Only a Habit tracker has habits."))
        assertEquals(before, stored())
        // Its list page is the Simple list, not habits.
        val page = site.get("/tasks?project=$ideas", cookie).bodyText()
        assertFalse(page.contains("Stray"))
        assertTrue(page.contains("""class="add""""))
    }

    @Test
    fun aFixLandingAfterThePhoneDeletedTheProjectStoresNothingAndSaysItIsGone() {
        // What the file holds once the phone's delete is in, just before the computer's write.
        var after: Map<Preferences.Key<*>, Any>? = null
        store.phoneEdit = {
            phone.deleteProject(tracker)
            after = store.data.first().asMap()
        }

        val response = fix(read, day(5))

        assertEquals(404, response.status)
        assertTrue(response.bodyText().contains("This project is no longer on the phone."))
        assertEquals(after, stored())
        assertTrue(runBlocking { site.repository.habits.first() }.none { it.projectId == tracker })
    }

    @Test
    fun aFixLandingAfterThePhoneMadeTheProjectAListStoresNothing() {
        var after: Map<Preferences.Key<*>, Any>? = null
        store.phoneEdit = {
            phone.setProjectType(tracker, ProjectType.SIMPLE_LIST)
            after = store.data.first().asMap()
        }

        val response = fix(read, day(5))

        assertEquals(400, response.status)
        assertTrue(response.bodyText().contains("Only a Habit tracker has habits."))
        assertEquals(ProjectType.SIMPLE_LIST, site.project(tracker).type)
        assertEquals(0, history().count(read, day(5)))
        assertEquals(after, stored())
    }

    // Guards

    @Test
    fun withoutASessionEveryHabitsPageShowsThePinAndAFixStoresNothing() {
        val before = stored()
        listOf(
            "/tasks?project=$tracker",
            "/tasks?project=$tracker&view=month",
            "/tasks?project=$tracker&view=list",
        ).forEach { target ->
            val response = site.get(target)
            assertEquals(target, 200, response.status)
            assertTrue(target, isPinPage(response))
            assertTrue(target, response.bodyText().contains("""name="next" value="${LanPages.escape(target)}""""))
        }
        for (view in listOf("", "&view=month")) {
            val response = site.post("/tasks/habit-day?project=$tracker&habit=$read$view", null, "date" to "2026-12-05")
            assertEquals(303, response.status)
            assertEquals("/tasks?project=$tracker", response.header("Location"))
            val notice = response.headerValues("Set-Cookie").single { it.startsWith("${LanRouter.NOTICE_COOKIE}=") }.substringBefore(';')
            val page = site.get(response.header("Location")!!, notice)
            assertTrue(isPinPage(page))
            assertTrue(page.bodyText().contains("You were signed out, so nothing changed."))
        }
        assertEquals(before, stored())
    }

    @Test
    fun aFixFromAnotherSiteOrHostStoresNothing() {
        val before = stored()
        val target = "/tasks/habit-day?project=$tracker&habit=$read"
        assertEquals(403, site.post(target, cookie, "date" to "2026-12-05", origin = "http://evil.example").status)
        assertEquals(403, site.post(target, cookie, "date" to "2026-12-05", origin = "https://${TasksSite.HOST}").status)
        val crossSite = site.send(
            "POST",
            target,
            cookie,
            TasksSite.form("date" to "2026-12-05"),
            listOf("Content-Type" to "application/x-www-form-urlencoded", "Sec-Fetch-Site" to "cross-site"),
        )
        assertEquals(403, crossSite.status)
        val wrongHost = site.send(
            "POST",
            target,
            cookie,
            TasksSite.form("date" to "2026-12-05"),
            listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://evil.example"),
            host = "evil.example",
        )
        assertEquals(400, wrongHost.status)
        assertEquals(400, site.get("/tasks?project=$tracker", cookie, host = "evil.example").status)
        // Signed out, a fix from elsewhere gets no notice: it only goes to the hub's PIN page.
        val signedOut = site.post(target, null, "date" to "2026-12-05", origin = "http://evil.example")
        assertEquals(303, signedOut.status)
        assertEquals("/", signedOut.header("Location"))
        assertEquals(before, stored())
    }

    @Test
    fun theDayRouteTakesOnlyAPostAndTheHabitsPageOnlyAGet() {
        val before = stored()
        val get = site.get("/tasks/habit-day?project=$tracker&habit=$read&date=2026-12-05", cookie)
        assertEquals(405, get.status)
        assertEquals("POST", get.header("Allow"))
        val post = site.post("/tasks?project=$tracker", cookie, "date" to "2026-12-05")
        assertEquals(405, post.status)
        assertEquals(before, stored())
    }

    @Test
    fun taskRoutesStillChangeNoTaskOfAHabitTracker() {
        val before = stored()
        val add = site.post("/tasks/add?project=$tracker", cookie, "text" to "Hacked")
        assertEquals(403, add.status)
        assertTrue(add.bodyText().contains("Habit trackers have no tasks to change here."))
        assertEquals(403, site.get("/tasks/reset?project=$tracker", cookie).status)
        assertEquals(before, stored())
    }

    // Month and List

    @Test
    fun theMonthViewShowsThisMonthAndAFixComesBackToIt() {
        val page = site.get("/tasks?project=$tracker&view=month", cookie).bodyText()

        assertTrue(page.contains("""<a href="/tasks?project=$tracker&amp;view=month" aria-current="page">Month</a>"""))
        assertTrue(page.contains("""<p class="sub" id="month">December 2026</p>"""))
        assertEquals("Read 20 pages" to "Done 3 of 3 days", head(page, read))
        val section = section(page, read)
        assertTrue(section.contains("""<form class="month-days" method="post" action="/tasks/habit-day?project=$tracker&amp;habit=$read&amp;view=month">"""))
        val days = squares(section, "day")
        assertEquals((1..10).map(::day), days.map { it.date })
        assertEquals((1..10).map(Int::toString), days.map { it.text })
        assertEquals(listOf("s0", "s0", "s0", "s0", "s0", "s0", "s0", "s3", "s3", "s3"), days.map { it.shade })
        // The 11th to the 31st are there, but do nothing.
        (11..31).forEach { assertTrue(section.contains("""<span class="day future">$it</span>""")) }
        // UK weeks: Monday first; December 2026 starts on a Tuesday.
        assertTrue(section.contains("""<span class="wd" aria-hidden="true">M</span>"""))
        assertTrue(section.contains("""<span class="wd" aria-hidden="true">S</span><span></span><button"""))

        val response = site.post("/tasks/habit-day?project=$tracker&habit=$read&view=month", cookie, "date" to "2026-12-05")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$tracker&view=month", response.header("Location"))
        assertEquals(1, history().count(read, day(5)))
    }

    @Test
    fun theListViewShowsThePhonesLineAndTheLastSevenDays() {
        val page = site.get("/tasks?project=$tracker&view=list", cookie).bodyText()

        assertTrue(page.contains("""<a href="/tasks?project=$tracker&amp;view=list" aria-current="page">List</a>"""))
        assertEquals(
            listOf(
                "Read 20 pages" to "3-day streak",
                "Water" to "Average 8 a day",
                "Meditate" to "3 of 3 times this week",
            ),
            listOf(read, water, meditate).map { id -> head(page, id) },
        )
        val section = section(page, read)
        assertTrue(section.contains("""<form class="week" method="post" action="/tasks/habit-day?project=$tracker&amp;habit=$read&amp;view=list">"""))
        val days = squares(section)
        assertEquals((4..10).map(::day), days.map { it.date })
        assertEquals(listOf("s0", "s0", "s0", "s0", "s3", "s3", "s3"), days.map { it.shade })

        val response = site.post("/tasks/habit-day?project=$tracker&habit=$read&view=list", cookie, "date" to "2026-12-10")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$tracker&view=list", response.header("Location"))
        assertEquals(0, history().count(read, day(10)))
    }

    @Test
    fun inEarlyJanuaryLastYearsDaysKeepTheirShadesButOnlyThisYearsClick() {
        site.clock.now = Instant.parse("2027-01-02T12:00:00Z")
        site.seed { fixHabitDay(read, LocalDate.of(2026, 12, 31)) }

        val list = section(site.get("/tasks?project=$tracker&view=list", cookie).bodyText(), read)

        assertEquals(listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2)), squares(list).map { it.date })
        // 27 to 30 December missed, 31 December done: drawn as on the phone's list, but not buttons.
        assertTrue(list, list.contains("""<span class="sq s0"></span>""".repeat(4) + """<span class="sq s3"></span><button"""))
        val year = section(site.get("/tasks?project=$tracker", cookie).bodyText(), read)
        assertEquals(listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 2)), squares(year).map { it.date })
        val before = stored()
        val refused = site.post("/tasks/habit-day?project=$tracker&habit=$read&view=list", cookie, "date" to "2026-12-31")
        assertEquals(400, refused.status)
        assertTrue(refused.bodyText().contains("Only the days of 2027 can be ticked here."))
        assertEquals(before, stored())
    }

    @Test
    fun aHabitTrackerWithoutHabitsSaysSo() {
        val empty = site.seed { createProject(name = "New", type = ProjectType.HABIT_TRACKER)!! }
        for (view in listOf("", "&view=month", "&view=list")) {
            val page = site.get("/tasks?project=$empty$view", cookie)
            assertEquals(200, page.status)
            assertTrue(page.bodyText().contains("""<p class="empty">No habits yet.</p>"""))
        }
    }

    @Test
    fun namesFromThePhoneAreEscaped() {
        val odd = habit(tracker, """<b>"Run" & 'jump'</b>""")
        val page = site.get("/tasks?project=$tracker", cookie).bodyText()
        assertTrue(page.contains("&lt;b&gt;&quot;Run&quot; &amp; &#39;jump&#39;&lt;/b&gt;"))
        assertFalse(page.contains("<b>\"Run\""))
        assertEquals(371, Regex("""class="sq[ "]""").findAll(section(page, odd)).count())
    }

    // Helpers

    private data class Square(val date: LocalDate, val shade: String, val today: Boolean, val checked: String, val label: String, val text: String)

    private fun squares(section: String, kind: String = "sq"): List<Square> =
        Regex(
            """<button class="$kind (s[0-3])( today)?" type="submit" name="date" value="([0-9-]{10})" role="checkbox" """ +
                """aria-checked="(true|false|mixed)" aria-label="([^"]*)">([^<]*)</button>""",
        ).findAll(section).map { match ->
            val (shade, today, date, checked, label, text) = match.destructured
            Square(date = LocalDate.parse(date), shade = shade, today = today.isNotEmpty(), checked = checked, label = label, text = text)
        }.toList()

    private fun section(page: String, habit: Long): String {
        val start = page.indexOf("""<section class="habit" aria-labelledby="habit-$habit">""")
        assertTrue("no section for $habit", start >= 0)
        return page.substring(start, page.indexOf("</section>", start))
    }

    /** A habit's name and the line beside it. */
    private fun head(page: String, habit: Long): Pair<String, String> {
        val match = Regex(
            """<div class="habit-head"><h2 class="habit-name" id="habit-$habit">([^<]*)</h2><p class="habit-line">([^<]*)</p></div>""",
        ).find(section(page, habit))
        assertTrue("no head for $habit", match != null)
        return match!!.groupValues[1] to match.groupValues[2]
    }

    private fun isPinPage(response: HttpResponse): Boolean =
        response.bodyText().let { it.contains("""<form id="pin-form" method="post" action="/signin">""") && !it.contains("Read 20 pages") }

    private fun fix(habit: Long, date: LocalDate): HttpResponse =
        site.post("/tasks/habit-day?project=$tracker&habit=$habit", cookie, "date" to date.toString())

    private fun habit(
        project: Long,
        name: String,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
    ): Long = site.seed { addHabit(project, HabitDraft(name = name, kind = kind, target = target, schedule = schedule, group = null))!! }

    private fun habitOf(id: Long) = runBlocking { site.repository.habits.first() }.single { it.id == id }

    private fun history(): HabitHistory = runBlocking { site.repository.habitHistory.first() }

    private fun stored(): Map<Preferences.Key<*>, Any> = runBlocking { store.data.first().asMap() }

    private fun file(): File = File(temp.root, "tasks.preferences_pb")

    private fun day(dayOfMonth: Int): LocalDate = LocalDate.of(2026, 12, dayOfMonth)

    private fun hex(color: Color): String = "#%06x".format(color.toArgb() and 0xFFFFFF)

    private companion object {
        val habitsKey = stringPreferencesKey("habits")
        val historyKey = stringPreferencesKey("habit_history")
        val laterKey = stringPreferencesKey("a_later_key")
    }
}
