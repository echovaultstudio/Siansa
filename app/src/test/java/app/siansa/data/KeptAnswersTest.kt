package app.siansa.data

import android.app.Application
import app.siansa.net.AlbumInfo
import app.siansa.net.EmbyApi
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What servers answered about artists and albums, kept with the library. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class KeptAnswersTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository
    private var now = 1_000_000_000_000L
    private val kept get() = KeptAnswers(library) { now }
    private val hour = 3_600_000L
    private val bio = ArtistInfo("From a harbour town.", null, "https://last.fm/a", listOf(SimilarArtist("b", "Another", "ar-b_1", null), SimilarArtist(null, "Not here", null, null)))
    private val nothing = ArtistInfo(null, null, null, emptyList())

    /** A music server that says [info] of every artist, their picture being [photo]; out of reach once [info] is null. */
    private inner class Server(var info: ArtistInfo?, var photo: String? = null) : MusicSource by SubsonicApi(OkHttpClient(), settings = { AppSettings() }) {
        var asked = 0
        override suspend fun artistInfo(id: String, includeNotPresent: Boolean): ArtistInfo {
            asked++
            return info ?: throw java.io.IOException("No route to host")
        }
        override suspend fun artist(id: String) = ArtistDetail(Artist(id, "Someone", coverArt = photo ?: throw java.io.IOException("No route to host")), emptyList())
    }

    @Before fun open() {
        library = LibraryRepository(context)
    }

    @Test fun anArtistIsAskedAboutOnceADay() = runBlocking {
        val server = Server(bio)
        assertNull(kept.artistInfoHere("a"))
        assertEquals(bio, kept.artistInfo("a", server))
        assertEquals("There at once, with everything it had", bio, kept.artistInfoHere("a"))
        now += 23 * hour
        assertEquals(bio, kept.artistInfo("a", server))
        assertEquals("Still new", 1, server.asked)
        now += 2 * hour
        server.info = bio.copy(biography = "A new text.")
        assertEquals("A new text.", kept.artistInfo("a", server).biography)
        assertEquals("A new text.", kept.artistInfoHere("a")?.biography)
    }

    @Test fun whatWasKeptOutlivesAServerThatIsAwayOrHasNothingToSay() = runBlocking {
        val server = Server(bio)
        kept.artistInfo("a", server)
        now += 40 * 24 * hour
        server.info = null
        assertEquals("Out of reach", bio, kept.artistInfo("a", server))
        server.info = nothing
        assertEquals("Its own sources are away", bio, kept.artistInfo("a", server))
        // Nothing kept: what it says, and it's asked again the next time.
        assertEquals(nothing, kept.artistInfo("unknown", server))
        assertNull(kept.artistInfoHere("unknown"))
        server.info = null
        assertEquals("No route to host", runCatching { kept.artistInfo("unknown", server) }.exceptionOrNull()?.message)
    }

    @Test fun aSyncKeepsWhatAnAlbumsPageShows() = runBlocking {
        val navidrome = """{"id":"n","name":"One","artists":[{"id":"x","name":"X"},{"id":"y","name":"Y"}],"originalReleaseDate":{"year":1977},"userRating":4,
            "discTitles":[{"disc":1,"title":"Day"},{"disc":2,"title":""}],"genres":[{"name":"Jazz"},{"name":"Soul"}],"version":"Deluxe"}"""
        val listed = SubsonicApi(OkHttpClient(), settings = { AppSettings() }).parseAlbum(AppJson.parseToJsonElement(navidrome) as JsonObject)
        val emby = EmbyApi(OkHttpClient(), { AppSettings() })
            .parseAlbum(AppJson.parseToJsonElement("""{"Id":"e","Name":"Two","Genres":["House"],"Studios":[{"Name":"Ninja Tune"}],"AlbumArtists":[{"Id":"z","Name":"Z"}]}""") as JsonObject)
        library.putAlbumsAndSongs(listOf(listed, emby, Album("p", "Plain")), emptyList(), emptyList(), emptyList())
        suspend fun extra(id: String) = kept.read(AnswerKind.ALBUM, id, AlbumExtra.serializer())?.value
        assertEquals(AlbumExtra(mapOf(1 to "Day"), AlbumInfo("Deluxe", 1977, genres = listOf("Jazz", "Soul")), listOf(ArtistRef("x", "X"), ArtistRef("y", "Y"))), extra("n"))
        assertEquals(AlbumExtra(info = AlbumInfo(labels = listOf("Ninja Tune"), genres = listOf("House")), artists = listOf(ArtistRef("z", "Z"))), extra("e"))
        assertNull("Nothing said", extra("p"))
        assertEquals("Its stars too", mapOf("n" to 4), library.rated())
        assertEquals(setOf("e", "p"), library.unrated(listOf("n", "e", "p", "gone")))
        library.setStars("n", 0)
        assertEquals(emptyMap<String, Int>(), library.rated())
    }

    /** Another server's list of albums can say less than an album's own answer. */
    @Test fun aSyncTakesNothingAwayFromWhatAnAlbumsOwnAnswerSaid() = runBlocking {
        now = System.currentTimeMillis()
        fun listed(extra: AlbumExtra?) = runBlocking { library.putAlbumsAndSongs(listOf(Album("a", "One", extra = extra)), emptyList(), emptyList(), emptyList()) }
        suspend fun read() = kept.read(AnswerKind.ALBUM, "a", AlbumExtra.serializer())!!
        var asked = 0
        val own = AlbumExtra(mapOf(1 to "Day", 2 to "Night"), AlbumInfo("Deluxe", 1977, listOf("Label"), listOf("Jazz"), listOf("Calm"), true), listOf(ArtistRef("x", "X")))
        suspend fun page() = kept.answer(AnswerKind.ALBUM, "a", AlbumExtra.serializer()) { asked++; own }
        listed(AlbumExtra(info = AlbumInfo(genres = listOf("Soul"))))
        assertEquals("There at once", AlbumInfo(genres = listOf("Soul")), read().value.info)
        assertEquals("The page asks for the rest", own, page())
        assertEquals(1, asked)
        listed(AlbumExtra(info = AlbumInfo(genres = listOf("Funk"))))
        assertEquals("Only what the list says is newer", own.copy(info = own.info.copy(genres = listOf("Funk"))), read().value)
        page()
        assertEquals("Asked within the hour: not again", 1, asked)
        listed(null)
        assertEquals(own.discTitles, read().value.discTitles)
        // An hour later, and one from a list alone, still are kept.
        now += 2 * hour
        listed(AlbumExtra(info = AlbumInfo(genres = listOf("Funk"))))
        page()
        assertEquals(2, asked)
        kept.tidy()
        assertEquals(own, read().value)
    }

    @Test fun anArtistsPhotoIsLookedUpOnceADayOnceItIsThere() = runBlocking {
        val server = Server(bio, photo = "ar-a_0")
        val someone = Artist("a", "Someone")
        // No photo yet: looked up again the next time the app runs.
        ArtistPhotos(server, library, kept).refresh(listOf(someone))
        server.photo = "ar-a_16624aa6"
        ArtistPhotos(server, library, kept).let { photos ->
            photos.refresh(listOf(someone))
            assertEquals(mapOf("a" to "ar-a_16624aa6"), photos.covers.value)
        }
        assertEquals(2, server.asked)
        // The next start: the photo is there before anything asks for it, and the server isn't.
        val again = ArtistPhotos(server, library, kept)
        again.load()
        assertEquals("ar-a_16624aa6", again.covers.value["a"])
        again.refresh(listOf(someone))
        assertEquals(true, again.lookedUp("a"))
        assertEquals(2, server.asked)
        assertEquals("And their page has what was said of them", bio, kept.artistInfoHere("a"))
        now += 25 * hour
        ArtistPhotos(server, library, kept).refresh(listOf(someone))
        assertEquals(3, server.asked)
    }

    @Test fun aListedArtistsPhotoIsInTheList() = runBlocking {
        library.replaceArtists(listOf(Artist("a", "Someone", coverArt = "ar-a")))
        val server = Server(bio, photo = "ar-a_5")
        ArtistPhotos(server, library, kept).refresh(listOf(library.artist("a")!!))
        assertEquals("ar-a_5", library.artist("a")?.coverArt)
        val again = ArtistPhotos(server, library, kept)
        again.load()
        assertEquals("Not kept in memory besides", emptyMap<String, String>(), again.covers.value)
    }

    @Test fun answersNobodyAsksForAgainGo() = runBlocking {
        val server = Server(bio)
        kept.artistInfo("old", server)
        library.putPlaylist(KeptAnswers.entity(AnswerKind.PLAYLIST, "p", Playlist("p", "Kept"), Playlist.serializer(), now), emptyList())
        now += KeptAnswers.MOST_AGE_MS
        kept.artistInfo("new", server)
        now += hour
        kept.tidy()
        assertNull(kept.artistInfoHere("old"))
        assertEquals(bio, kept.artistInfoHere("new"))
        assertEquals("Playlists stay for as long as they're there", "Kept", kept.read(AnswerKind.PLAYLIST, "p", Playlist.serializer())?.value?.name)
    }

    @Test fun anAnswerThatCannotBeReadIsAskedForAgain() = runBlocking {
        library.putAnswers(listOf(app.siansa.data.db.AnswerEntity(AnswerKind.ARTIST.key, "a", "{\"biography\":", now)))
        assertNull(kept.artistInfoHere("a"))
        assertEquals(bio, kept.artistInfo("a", Server(bio)))
    }
}
