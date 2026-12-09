package app.siansa.mix

import app.siansa.data.BackupRules
import app.siansa.log.AppLog
import app.siansa.net.ApiException
import app.siansa.net.TicketmasterApi
import app.siansa.net.TicketmasterEvent
import app.siansa.situation.FoundPlace
import app.siansa.situation.OpenMeteoPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Concerts on Discover (issue #1607): what's asked of Ticketmaster, what's read from its answer, and what's shown. */
class ConcertsTest {
    private val today = LocalDate.of(2026, 12, 8)

    private fun event(id: String, vararg artists: String, date: String = "2027-03-14", name: String = artists.first()) =
        TicketmasterEvent(id, name, artists.toList(), date, "20:00", "3Arena", "Dublin", "IE", "https://www.ticketmaster.ie/event/$id")

    private val answer = """
        {"_embedded":{"events":[
          {"id":"A1","name":"Hozier: Unreal Unearth Tour","url":"https://www.ticketmaster.ie/event/A1",
           "dates":{"start":{"localDate":"2027-03-14","localTime":"19:30:00"},"status":{"code":"onsale"}},
           "_embedded":{"venues":[{"name":"3Arena","city":{"name":"Dublin"},"country":{"name":"Ireland","countryCode":"IE"}}],
                        "attractions":[{"name":"Hozier"},{"name":"Allison Russell"}]}},
          {"id":"A2","name":"Called off","url":"https://www.ticketmaster.ie/event/A2",
           "dates":{"start":{"localDate":"2027-04-01"},"status":{"code":"cancelled"}}},
          {"id":"A3","name":"No day yet","dates":{"start":{"dateTBD":true}}},
          {"id":"A4","name":"Bare","url":"http://not-safe.example/A4","dates":{"start":{"localDate":"2027-05-02","noSpecificTime":true}}}
        ]},"page":{"totalElements":4}}
    """.trimIndent()

    @Test fun readsTheConcertsInAnAnswer() {
        val events = TicketmasterApi.parse(answer)
        assertEquals(listOf("A1", "A4"), events.map { it.id })
        val first = events.first()
        assertEquals(listOf("Hozier", "Allison Russell"), first.artists)
        assertEquals("2027-03-14", first.date)
        assertEquals("19:30", first.time)
        assertEquals(listOf("3Arena", "Dublin", "IE"), listOf(first.venue, first.city, first.country))
        assertEquals("https://www.ticketmaster.ie/event/A1", first.link)
        // No time, no place, and a page that isn't https isn't opened.
        assertEquals(listOf("", "", null), listOf(events[1].time, events[1].venue, events[1].link))
    }

    @Test fun nothingFoundIsAnEmptyListAndRubbishIsAnError() {
        assertTrue(TicketmasterApi.parse("""{"page":{"totalElements":0}}""").isEmpty())
        assertThrows(ApiException::class.java) { TicketmasterApi.parse("<html>") }
    }

    @Test fun asksForMusicNearATownAndTheLogHidesTheKey() {
        val url = TicketmasterApi.url(" SECRETKEY123 ", "Chase & Status", 53.3498, -6.2603, 100)
        assertTrue(url.startsWith("https://app.ticketmaster.com/discovery/v2/events.json?apikey=SECRETKEY123&keyword=Chase+%26+Status&"))
        assertTrue(url.contains("classificationName=music") && url.contains("radius=100&unit=km") && url.contains("sort=date,asc"))
        // The town, to about 5 km: five letters of a geohash, never the exact numbers.
        assertTrue(url.contains("geoPoint=gc7x9&"))
        assertFalse(url.contains("53.3"))
        assertFalse(AppLog.redact(url).contains("SECRETKEY123"))
    }

    @Test fun aPlaceAsAGeohash() {
        // The geohash everyone checks theirs against.
        assertEquals("u4pruydqqvj", TicketmasterApi.geohash(57.64911, 10.40744, 11))
        assertEquals("u4pru", TicketmasterApi.geohash(57.64911, 10.40744))
        assertEquals("9q8yy", TicketmasterApi.geohash(37.7749, -122.4194))
    }

    @Test fun theKeyIsNeverInABackup() {
        assertTrue(BackupRules.isSecret("settings", "tm_key"))
        val text = BackupRules.pack(mapOf("settings" to mapOf<String, Any?>("tm_key" to "sealed-key", "concert_town" to "Dublin")), emptyMap(), 42L, "")
        assertFalse(text.contains("sealed-key"))
        assertTrue(text.contains("Dublin"))
    }

    @Test fun findsATownByItsName() {
        val url = OpenMeteoPlaces.url(" Baile Átha Cliath ")
        assertTrue(url.startsWith("https://geocoding-api.open-meteo.com/v1/search?name=Baile+%C3%81tha+Cliath&count=1"))
        val place = OpenMeteoPlaces.parse("""{"results":[{"id":2964574,"name":"Dublin","latitude":53.33306,"longitude":-6.24889,"country":"Ireland"}]}""")
        assertEquals(FoundPlace("Dublin", "Ireland", 53.33306, -6.24889), place)
        assertEquals("Dublin, Ireland", ConcertRules.placeName(place!!))
        assertNull(OpenMeteoPlaces.parse("""{"generationtime_ms":0.5}"""))
        assertNull(OpenMeteoPlaces.parse("nothing"))
    }

    @Test fun looksForYourArtistsFirstThenTheOnesSuggestedEachOnce() {
        val suggested = listOf(
            SuggestedArtist("Dermot Kennedy", "photo", albums = 0, fans = 0, because = listOf("Hozier")),
            SuggestedArtist("hozier", "photo", albums = 0, fans = 0, because = listOf("Other")),
            SuggestedArtist("Nobody's", "photo", albums = 0, fans = 0, because = emptyList()),
        )
        val artists = ConcertRules.artists(listOf("Hozier", "Fontaines D.C.", "HOZIER"), suggested, 10)
        assertEquals(listOf("Hozier", "Fontaines D.C.", "Dermot Kennedy", "Nobody's"), artists.map { it.name })
        assertEquals(listOf("", "", "Hozier", "your artists"), artists.map { it.like })
        assertEquals(2, ConcertRules.artists(listOf("A", "B", "C"), suggested, 2).size)
    }

    @Test fun keepsOnlyTheArtistsOwnConcertsStillToCome() {
        val air = ConcertArtist("Air")
        val events = listOf(
            event("1", "Air"),
            event("2", "Air Supply"),
            event("3", "AIR", "Someone Else", name = "A Night Out"),
            event("4", "Air", date = "2026-12-07"),
            event("5", "Air", date = "2026-12-08"),
        )
        val kept = ConcertRules.of(air, events, today)
        assertEquals(listOf("1", "3", "5"), kept.map { it.id })
        // The evening's name shows only when it's more than the artist's.
        assertEquals(listOf("", "A Night Out", ""), kept.map { it.name })
        assertEquals("Like Hozier", ConcertRules.why(ConcertRules.of(ConcertArtist("Air", "Hozier"), events, today).first()))
        assertEquals("You play them", ConcertRules.why(kept.first()))
    }

    @Test fun listsEachConcertOnceTheSoonestFirst() {
        val a = Concert("1", "Air", "", "2027-03-14", "20:00")
        val b = Concert("2", "Hozier", "", "2027-01-02", "19:00")
        val c = Concert("3", "Hozier", "", "2027-01-02", "18:00")
        assertEquals(listOf("3", "2", "1"), ConcertRules.listed(listOf(a, b, a.copy(artist = "Other"), c), 10).map { it.id })
        assertEquals(listOf("3"), ConcertRules.listed(listOf(a, b, c), 1).map { it.id })
    }

    @Test fun saysWhenAndWhere() {
        val c = Concert("1", "Air", "", "2027-03-14", "20:00", "3Arena", "Dublin")
        assertEquals("MAR" to "14", ConcertRules.tile(c.date))
        assertEquals("" to "", ConcertRules.tile("soon"))
        // Next year's says its year; this year's doesn't.
        assertEquals("Sun · 2027 · 20:00 · 3Arena, Dublin", ConcertRules.line(c, today))
        assertEquals("Sat · Dublin", ConcertRules.line(c.copy(date = "2026-12-19", time = "", venue = ""), today))
        assertEquals("", ConcertRules.line(Concert("1", "Air", "", "soon"), today))
    }

    @Test fun needsAKeyAndATownAndAKnownDistance() {
        assertTrue(ConcertRules.ready("key", "Dublin"))
        assertFalse(ConcertRules.ready(" ", "Dublin"))
        assertFalse(ConcertRules.ready("key", ""))
        assertEquals(250, ConcertRules.km(250))
        assertEquals(100, ConcertRules.km(7))
    }
}

/** Siansa Beats' concerts (0.93): its answer read as the app's own concerts. */
class BeatsConcertsTest {
    @Test fun siansaBeatsAnswerIsReadAsConcerts() {
        val answer = app.siansa.data.AppJson.decodeFromString(BeatsConcertsAnswer.serializer(), """{"schema_version":1,"on":true,"town":"Helsinki","source":"google","error":null,"checked":8,
            "concerts":[{"id":"sleep token|2027-03-14|tavastia","artist":"Sleep Token","name":"Sleep Token – Tour","date":"2027-03-14","time":"20:00","venue":"Tavastia","city":"Helsinki","country":"Finland","link":"https://tickets.example/1","like":""}]}""")
        org.junit.Assert.assertTrue(answer.on)
        org.junit.Assert.assertEquals("Helsinki", answer.town)
        val c = answer.concerts.single()
        org.junit.Assert.assertEquals(listOf("Sleep Token", "2027-03-14", "20:00", "Tavastia", "https://tickets.example/1"), listOf(c.artist, c.date, c.time, c.venue, c.link))
        org.junit.Assert.assertEquals("You play them", ConcertRules.why(c))
        // Off there: nothing, so Ticketmaster is asked if its key is here.
        org.junit.Assert.assertFalse(app.siansa.data.AppJson.decodeFromString(BeatsConcertsAnswer.serializer(), """{"on":false}""").on)
        // Across a continent (0.93.1): the town's first, as Siansa Beats gives them, and a far one says its country.
        val town = Concert("a", "Band", "", "2027-03-14", "", "Tavastia", "Helsinki", "Finland")
        val far = Concert("b", "Band", "", "2027-02-02", "", "Columbiahalle", "Berlin", "Germany", near = false, like = "Sleep Token")
        org.junit.Assert.assertEquals(listOf("a", "b"), ConcertRules.asGiven(listOf(town, far, town), 10).map { it.id })
        org.junit.Assert.assertTrue(ConcertRules.line(far, LocalDate.of(2026, 12, 9)).endsWith("Columbiahalle, Berlin, Germany"))
        org.junit.Assert.assertTrue(ConcertRules.line(town, LocalDate.of(2026, 12, 9)).endsWith("Tavastia, Helsinki"))
        org.junit.Assert.assertEquals("Like Sleep Token", ConcertRules.why(far))
        // Not read: why, not "set it up" again (Gitar, #1627).
        org.junit.Assert.assertTrue(ConcertRules.beatsProblem(app.siansa.net.BeatsApi.message(404, "not found")).contains("0.93"))
        org.junit.Assert.assertTrue(ConcertRules.beatsProblem("timeout").startsWith("Couldn't reach Siansa Beats"))
    }

    /** One group an artist (the owner, 9 Dec): soonest first inside, the ones in your town first and marked. */
    @Test fun groupsEachArtistsConcertsWithYourTownFirst() {
        fun c(id: String, artist: String, date: String, near: Boolean = true, photo: String? = null) =
            Concert(id, artist, "", date, "20:00", "Hall", if (near) "Helsinki" else "Berlin", near = near, photo = photo)
        val concerts = listOf(
            c("1", "Karnivool", "2027-01-05", near = false),
            c("2", "Sleep Token", "2027-04-01", near = false),
            c("3", "Sleep Token", "2027-03-01", photo = "https://cdn.example/st.jpg"),
            c("4", "Northlane", "2027-02-01", near = false, photo = null),
        )
        val groups = ConcertRules.groups(concerts, marksHome = true)
        org.junit.Assert.assertEquals(listOf("Sleep Token", "Karnivool", "Northlane"), groups.map { it.artist })
        org.junit.Assert.assertEquals(listOf(true, false, false), groups.map { it.home })
        org.junit.Assert.assertEquals(listOf("3", "2"), groups[0].concerts.map { it.id })
        org.junit.Assert.assertEquals("https://cdn.example/st.jpg", groups[0].photo)
        org.junit.Assert.assertNull(groups[2].photo)
        org.junit.Assert.assertEquals("2 concerts · next Mon 1 Mar, Helsinki", ConcertRules.groupLine(groups[0]))
        org.junit.Assert.assertEquals("1 concert · next Tue 5 Jan, Berlin", ConcertRules.groupLine(groups[1]))
        // Ticketmaster's are all near by distance, so nothing is marked and the soonest comes first.
        val unmarked = ConcertRules.groups(concerts, marksHome = false)
        org.junit.Assert.assertEquals(listOf("Karnivool", "Northlane", "Sleep Token"), unmarked.map { it.artist })
        org.junit.Assert.assertTrue(unmarked.none { it.home })
    }

    @Test fun siansaBeatsGivesTheArtistsPicture() {
        val answer = app.siansa.data.AppJson.decodeFromString(BeatsConcertsAnswer.serializer(), """{"on":true,"town":"Helsinki","concerts":[
            {"id":"a","artist":"Sleep Token","name":"","date":"2027-03-01","time":"","venue":"","city":"Helsinki","near":true,"photo":"https://cdn.example/st.jpg"},
            {"id":"b","artist":"Northlane","name":"","date":"2027-03-02","time":"","venue":"","city":"Oslo","near":false,"photo":null}]}""")
        org.junit.Assert.assertEquals(listOf("https://cdn.example/st.jpg", null), answer.concerts.map { it.photo })
    }
}
