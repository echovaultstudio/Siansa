package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * Portal › Your Sound from Siansa Beats (1.3): its answer read, asked only while Siansa Beats makes mixes and they're
 * switched on, kept on the phone for each stretch, and asked again only when it's old.
 */
class BeatsPortalTest {
    private fun mix(id: String, name: String, songs: String = """[{"id":"s1","title":"One","artist":"A","album":"","own":true}]""") =
        """"id":"$id","key":"2026-12-22-portal-90-$id","name":"$name","named":"sound","why":"Like A.","about":"Calm deep house","tags":[],
           "genres":["Deep House"],"artists":["A"],"energy":0.4,"mood":0.5,"own":1,"cover":"api/mixes/cover/2026-12-22-portal-90-$id?user=max&v=ab12cd34ef","songs":$songs"""

    private val answer = """{"schema_version":1,"user":"max","at":1798000000,"tz":"Europe/Helsinki","range":"90","days":90,"listens":7614,"songs":840,
        "sides":[
          {${mix("side-1", "Hushed Deep House")},"share":0.62,"tempo":121.6,"when":{"part":"night","days":"weekdays","said":"Weekday nights"},"x":0.2,"y":0.7},
          {${mix("side-2", "Gone", "[]")},"share":0.2,"tempo":null,"when":null,"x":0.5,"y":0.5},
          {${mix("side-3", "Upbeat Drum n Bass")},"share":0.18,"tempo":null,"when":null,"x":0.9,"y":0.1}],
        "heading":{"said":"Faster, darker","tempo":[118.2,127.9],"energy":[0.4,0.62],"mood":[null,0.3],"mix":{${mix("next", "Next steps")}}},
        "then_now":[{"label":"December 2025","year":2025,"month":12,"tempo":116.0,"energy":0.3,"mood":0.5,"mix":{${mix("then", "December 2025")}}},
                    {"label":"December 2026","year":2026,"month":12,"tempo":null,"energy":0.6,"mood":0.4,"mix":{${mix("now", "December 2026")}}}],
        "forgotten":{${mix("forgotten", "Forgotten favourites")}},
        "times":[{"part":"night","days":"weekdays","said":"Weekday nights","hours":"22:00–05:00","share":0.41,"mix":{${mix("time-night-weekdays", "Weekday nights")}}}],
        "charts":[{"genre":"Deep House","share":0.31,"mix":{${mix("chart-deep-house", "Deep House, your way")}}}],
        "map":{"points":[{"x":0.1,"y":0.2,"side":0,"id":"s1"},{"x":0.8,"y":0.9,"side":2,"id":"s2"},{"x":0.5,"y":0.5,"side":1,"id":"s3"},{"x":0.4,"y":0.4,"side":-1,"id":"s4"}],
               "all":[0.4,0.5],"now":[0.7,0.3]}}"""

    private val asked = mutableListOf<String>()
    private var now = 1_000_000L
    private val kept = mutableMapOf<BeatsPortal.Stretch, String>()
    private var fails = false
    private var settings = AppSettings(beatsUrl = "http://beats.local:8090", navidromeUser = "max")

    private fun portal() = BeatsPortal(
        get = { path -> asked += path; if (fails) throw ApiException("out of reach"); AppJson.parseToJsonElement(answer) },
        settings = { settings }, zone = { ZoneId.of("Europe/Helsinki") }, now = { now },
        loadKept = { kept[it] }, saveKept = { stretch, text -> kept[stretch] = text },
    )

    private fun makes(portal: Boolean) {
        BeatsSound.restoreMixes(portal)
        BeatsSound.restorePortal(portal)
    }

    @After fun off() = makes(false)

    @Test fun readsSiansaBeatsAnswer() {
        val read = BeatsPortal.parse(AppJson.parseToJsonElement(answer).jsonObject, BeatsPortal.Stretch.DAYS_90, 5L)
        // A side with none of its songs on this server is left out, and the map's dots follow the sides that stayed.
        assertEquals(listOf("side-1", "side-3"), read.sides.map { it.mix.id })
        assertEquals(listOf(0, 1, -1, -1), read.dots.map { it.side })
        assertEquals("62% of your plays · 122 BPM · Weekday nights", BeatsPortal.sideLine(read.sides[0]))
        assertEquals("18% of your plays", BeatsPortal.sideLine(read.sides[1]))
        assertEquals(listOf("122" to "BPM", "40%" to "Energy", "Weekday nights" to "Mostly played"), BeatsPortal.sideFacts(read.sides[0]))
        assertEquals(emptyList<Pair<String, String>>(), BeatsPortal.sideFacts(read.sides[1].copy(energy = null)))
        // The songs of a side as the map has them: the first side's, and the third's, now the second.
        assertEquals(listOf(listOf("s1"), listOf("s2")), read.sides.indices.map(read::songsOf))
        assertEquals("Faster, darker", read.heading?.said)
        assertEquals(118.2 to 127.9, read.heading?.tempo)
        assertEquals(null to 0.3, read.heading?.mood)
        assertEquals(listOf("December 2025", "December 2026"), read.thenNow.map { it.label })
        assertEquals("forgotten", read.forgotten?.id)
        assertEquals(listOf("Weekday nights" to "22:00–05:00"), read.times.map { it.said to it.hours })
        assertEquals(listOf("Deep House" to 0.31), read.charts.map { it.genre to it.share })
        assertEquals(0.4f to 0.5f, read.all)
        assertEquals(0.7f to 0.3f, read.lately)
        assertEquals(7614, read.listens)
        assertEquals(listOf("side-1", "side-3", "next", "then", "now", "forgotten", "time-night-weekdays", "chart-deep-house"), read.mixes.map { it.id })
        assertEquals("2026-12-22-portal-90-side-1", read.sides[0].mix.key)
        assertTrue(read.sides[0].mix.cover != null)
    }

    @Test fun oneMonthAloneComparesNothing() {
        val one = answer.replace(Regex(""",\s*\{"label":"December 2026".*?\}\}\]""", RegexOption.DOT_MATCHES_ALL), "]")
        assertEquals(emptyList<String>(), BeatsPortal.parse(AppJson.parseToJsonElement(one).jsonObject, BeatsPortal.Stretch.ALL, 0L).thenNow.map { it.label })
    }

    @Test fun theWordsItsShownWith() {
        assertEquals("Lately you've moved: faster, darker.", BeatsPortal.headingLine("Faster, darker"))
        assertEquals("Lately you've stayed where you are.", BeatsPortal.headingLine("Steady"))
        assertEquals("Lately they've moved: darker.", BeatsPortal.headingLine("Darker", own = false))
        assertEquals("38% of their plays", BeatsPortal.ofPlays(0.38, own = false))
        assertEquals("118 → 128 BPM", BeatsPortal.moveLine(118.2 to 127.9, bpm = true))
        assertEquals("40% → 62%", BeatsPortal.moveLine(0.4 to 0.62, bpm = false))
        assertNull(BeatsPortal.moveLine(null to 0.3, bpm = false))
        assertEquals("38%", BeatsPortal.percent(0.384))
    }

    @Test fun askedOnlyWhileSiansaBeatsMakesMixesAndTheyreOn() = runBlocking {
        val portal = portal()
        assertNull(portal.refresh(BeatsPortal.Stretch.DAYS_90))  // Siansa Beats hasn't said it makes mixes
        BeatsSound.restoreMixes(true)
        assertNull(portal.refresh(BeatsPortal.Stretch.DAYS_90))  // one from before 1.3: mixes, and no Portal
        makes(true)
        settings = settings.copy(beatsOff = setOf(BeatsUse.MIXES))
        assertNull(portal.refresh(BeatsPortal.Stretch.DAYS_90))  // switched off under its card
        assertEquals(emptyList<String>(), asked)
        settings = settings.copy(beatsOff = emptySet())
        val got = portal.refresh(BeatsPortal.Stretch.YEAR)
        assertEquals(listOf("/api/v1/portal?user=max&tz=Europe%2FHelsinki&range=year&size=40"), asked)
        assertEquals(BeatsPortal.Stretch.YEAR, got?.stretch)
    }

    @Test fun theStretchPickedIsKept() {
        var saved: String? = "year"
        fun made() = BeatsPortal(get = { AppJson.parseToJsonElement(answer) }, settings = { settings }, loadPicked = { saved }, savePicked = { saved = it })
        val portal = made()
        assertEquals(BeatsPortal.Stretch.YEAR, portal.picked.value)  // as it was left
        portal.pick(BeatsPortal.Stretch.ALL)
        assertEquals("all", saved)
        assertEquals(BeatsPortal.Stretch.ALL, made().picked.value)
        saved = "decade"  // one it doesn't know: the usual one
        assertEquals(BeatsPortal.Stretch.DAYS_90, made().picked.value)
    }

    @Test fun aShownUsersIsTheirsAndOnWhileTheUserInUsesIs() = runBlocking {
        var on = false
        val kids = BeatsPortal(get = { path -> asked += path; AppJson.parseToJsonElement(answer) }, settings = { settings.copy(navidromeUser = "kids") },
            zone = { ZoneId.of("Europe/Helsinki") }, whoseIs = { "Kids" }, isOn = { on })
        assertNull(kids.refresh(BeatsPortal.Stretch.DAYS_90))
        on = true
        assertEquals("side-1", kids.refresh(BeatsPortal.Stretch.DAYS_90)?.sides?.first()?.mix?.id)
        assertEquals(listOf("/api/v1/portal?user=kids&tz=Europe%2FHelsinki&range=90&size=40"), asked)
        assertEquals("Kids", kids.whose)
    }

    @Test fun keptForEachStretchAndAskedAgainOnlyWhenOld() = runBlocking {
        makes(true)
        val portal = portal()
        val first = portal.refresh(BeatsPortal.Stretch.DAYS_90)
        assertSame(first, portal.refresh(BeatsPortal.Stretch.DAYS_90))  // still new: not asked again
        assertEquals(1, asked.size)
        portal.refresh(BeatsPortal.Stretch.ALL)
        assertEquals(setOf(BeatsPortal.Stretch.DAYS_90, BeatsPortal.Stretch.ALL), kept.keys)
        now += BeatsPortal.EVERY_MS + 1
        portal.refresh(BeatsPortal.Stretch.DAYS_90)
        assertEquals(3, asked.size)
        // After a restart the kept one shows at once, and Siansa Beats out of reach leaves it there.
        val restarted = portal()
        assertEquals("side-1", restarted.kept(BeatsPortal.Stretch.DAYS_90)?.sides?.first()?.mix?.id)
        fails = true
        now += BeatsPortal.EVERY_MS + 1
        assertEquals("side-1", restarted.refresh(BeatsPortal.Stretch.DAYS_90)?.sides?.first()?.mix?.id)
        // A pinned mix is found by its kind in whatever stretch is had.
        assertEquals("Next steps", restarted.mix("next")?.name)
        assertNull(restarted.mix("side-9"))
        assertEquals("Next steps", portal().mix("next")?.name)  // from what's kept alone, before any was shown
    }

    @Test fun anotherLoginsAnswersAreNeverShown() = runBlocking {
        makes(true)
        val portal = portal()
        portal.refresh(BeatsPortal.Stretch.DAYS_90)
        fails = true
        settings = settings.copy(navidromeUser = "anna")  // the login changed, or the user's place was taken by another
        assertNull(portal.refresh(BeatsPortal.Stretch.DAYS_90))
        assertEquals(emptyMap<BeatsPortal.Stretch, BeatsPortal.Portal>(), portal.state.value)
        assertNull(portal().kept(BeatsPortal.Stretch.DAYS_90))
    }

    @Test fun anAnswerThatComesAfterTheLoginChangedIsDropped() = runBlocking {
        makes(true)
        val portal = BeatsPortal(
            get = { settings = settings.copy(navidromeUser = "anna"); AppJson.parseToJsonElement(answer) },  // the login changes meanwhile
            settings = { settings }, now = { now }, saveKept = { stretch, text -> kept[stretch] = text },
        )
        assertNull(portal.refresh(BeatsPortal.Stretch.DAYS_90))
        assertEquals(emptyMap<BeatsPortal.Stretch, String>(), kept)
        assertEquals(emptyMap<BeatsPortal.Stretch, BeatsPortal.Portal>(), portal.state.value)
    }
}
