package app.siansa.data

import app.siansa.mix.CardRule
import app.siansa.mix.PinnedCard
import app.siansa.mix.RuleField
import app.siansa.mix.RuleOp
import app.siansa.mix.ServerPlays
import app.siansa.mix.pickRuleSongs
import app.siansa.mix.serverPlays
import app.siansa.net.EmbyApi
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneOffset

/**
 * What a server says of a song besides its tags (when it was liked, added and played, how often, and its stars) is
 * kept with the library, as Navidrome, Emby and Jellyfin each say it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SongFactsTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository
    private val settings = AppSettings(navidromeUrl = "http://nd.local:4533", navidromeUser = "max", navidromePassword = "sesame")
    private val one = Album("1", "One")
    private val liked = "2026-03-02T10:00:00Z"
    private val added = "2025-01-05T08:00:00.123456789Z"
    private val played = "2026-12-01T21:30:00Z"

    @Before fun open() {
        SongFactsCache.takeNews()
        library = LibraryRepository(context)
    }

    private fun ms(iso: String) = isoMillis(iso)!!
    private fun song(id: String, facts: SongFacts = SongFacts(), on: String = "1") =
        Song(id, "Song $id", album = "Album $on", albumId = on, starred = facts.likedAt > 0).also { SongFactsCache.heard(id, facts) }

    private fun sync(songs: List<Song>, albums: List<Album> = listOf(one)) = runBlocking {
        library.putAlbumsAndSongs(albums, songs, albums.map { it.id }, emptyList())
        library.showFolders(emptySet())
    }

    /** As the database has a song: liked, added, played, plays, stars, file type. */
    private fun kept(id: String) = libraryRows(context, "SELECT likedAt, addedAt, playedAt, plays, stars, suffix FROM songs WHERE id = '$id'").single()

    private fun answering(json: String) = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(json.toResponseBody("application/json".toMediaType())).build()
    }).build()

    private fun navidrome(vararg songs: String) = answering("""{"subsonic-response":{"status":"ok","version":"1.16.1","searchResult3":{"song":[${songs.joinToString(",")}]}}}""")

    @Test fun navidromesAreKeptWithTheSongs() {
        val all = """{"id":"a","title":"A","albumId":"1","suffix":"FLAC","starred":"$liked","created":"$added","played":"$played","playCount":12,"userRating":4}"""
        val songs = runBlocking { SubsonicApi(navidrome(all, """{"id":"b","title":"B","albumId":"1","created":"$added"}""")) { settings }.songsPage(0, 500) }
        sync(songs)
        assertEquals(listOf("${ms(liked)}", "${ms(added)}", "${ms(played)}", "12", "4", "flac"), kept("a"))
        assertEquals("Never liked, played or rated", listOf("0", "${ms(added)}", "0", "0", "0", null), kept("b"))
        assertEquals("flac", runBlocking { library.song("a") }?.suffix)
        assertEquals(SongFacts(ms(liked), ms(added), ms(played), 12, 4), SongFactsCache["a"])
    }

    @Test fun embysAndJellyfinsAreToo() {
        for (jellyfin in listOf(false, true)) {
            val api = EmbyApi(OkHttpClient(), { settings }, jellyfin = jellyfin)
            val id = "e$jellyfin"
            val json = """{"Id":"$id","Name":"A","Type":"Audio","AlbumId":"1","Container":"m4a","DateCreated":"2025-01-05T08:00:00.0000000Z",
                "UserData":{"PlayCount":3,"LastPlayedDate":"$played","IsFavorite":true}}"""
            sync(listOf(api.parseSong(AppJson.parseToJsonElement(json) as JsonObject)))
            assertEquals(listOf("0", "${ms("2025-01-05T08:00:00Z")}", "${ms(played)}", "3", "0", "m4a"), kept(id))
        }
    }

    /** Emby and Jellyfin only say that a song is liked: the day it was liked on this phone stays, whatever is read after. */
    @Test fun theDayASongWasLikedHereStaysWhenTheServerDoesntSay() = runBlocking {
        val api = EmbyApi(OkHttpClient(), { settings })
        fun said(id: String, liked: Boolean) = api.parseSong(
            AppJson.parseToJsonElement("""{"Id":"$id","Name":"Song $id","Type":"Audio","AlbumId":"1","DateCreated":"$added","UserData":{"IsFavorite":$liked}}""") as JsonObject,
        )
        fun day(id: String) = kept(id)[0]!!.toLong()
        sync(listOf(said("here", false), said("elsewhere", true)))
        library.setStarred("here", true)
        val then = day("here")
        assertTrue("Liked now", then > ms(added))
        // Read again, in a list and in the next sync, and the server's list of liked songs.
        val again = listOf(said("here", true), said("elsewhere", true))
        library.keepFacts()
        assertEquals(then, day("here"))
        sync(again)
        assertEquals(then, day("here"))
        library.replaceAllSongs(again)
        assertEquals(then, day("here"))
        library.setLiked(again.reversed())
        assertEquals(then, day("here"))
        assertEquals("One liked elsewhere has no day", 0, day("elsewhere"))
        assertEquals(listOf("here", "elsewhere"), library.likedSongs().map { it.id })
        assertEquals("Lists sort by it", then, SongFactsCache["here"]?.likedAt)
        // Not liked any more, there: its day goes, and doesn't come back when it's liked there again.
        library.setLiked(emptyList())
        assertEquals(0, day("here"))
        said("here", false)
        library.setLiked(listOf(said("here", true)))
        assertEquals(0, day("here"))
    }

    /** A song without a picture of its own shows its album's; Navidrome names a disc's picture after the album. */
    @Test fun theAlbumsCoverIsFoundForASongsAndADiscs() = runBlocking {
        sync(listOf(song("a")), listOf(one.copy(coverArt = "al-1_f")))
        assertEquals("al-1_f", library.albumCoverOfSongCover("mf-a_6543fe"))
        assertEquals("al-1_f", library.albumCoverOfSongCover("dc-1:2_6543fe"))
        assertNull(library.albumCoverOfSongCover("mf-gone"))
        assertNull(library.albumCoverOfSongCover("not a cover"))
    }

    @Test fun whatIsSaidLaterIsKeptToo() = runBlocking {
        sync(listOf(song("a", SongFacts(addedAt = 5, plays = 1))))
        library.keepFacts()
        var told = 0
        SongFactsCache.onNews = { told++ }
        try {
            SongFactsCache.heard("a", SongFacts(addedAt = 5, plays = 1))
            assertEquals("Nothing new", 0, told)
            SongFactsCache.heard("a", SongFacts(addedAt = 5, playedAt = 9, plays = 2))
            SongFactsCache.heard("not in the library", SongFacts(addedAt = 5))
            assertEquals("Told once, not for each song", 1, told)
            // The song read from the phone meanwhile doesn't undo what the server said.
            library.song("a")
            assertEquals(2L, SongFactsCache["a"]?.plays)
            library.keepFacts()
            assertEquals(listOf("0", "5", "9", "2", "0", null), kept("a"))
            SongFactsCache.heard("a", SongFacts(addedAt = 5, playedAt = 9, plays = 3))
            assertEquals("Told again once it was kept", 2, told)
        } finally {
            SongFactsCache.onNews = {}
        }
    }

    @Test fun anotherUsersLoginDoesntChangeYours() {
        sync(listOf(song("mine", SongFacts(addedAt = 5, plays = 7, stars = 5))))
        val theirs = """{"id":"mine","title":"A","albumId":"1","created":"$added","playCount":99,"userRating":1}"""
        val own = """{"id":"theirs","title":"B","albumId":"9","created":"$added","playCount":3}"""
        val songs = runBlocking { SubsonicApi(navidrome(theirs, own), another = true) { settings }.songsPage(0, 500) }
        assertEquals(SongFacts(addedAt = 5, plays = 7, stars = 5), SongFactsCache["mine"])
        runBlocking { library.putSource(3, GuestMusic(albums = listOf(Album("9", "Theirs")), songs = songs)); library.keepFacts() }
        assertEquals(listOf("0", "5", "0", "7", "5", null), kept("mine"))
        assertEquals("Their own song has theirs", "3", kept("theirs")[3])
    }

    @Test fun likedSongsComeNewestFirstFromThePhone() = runBlocking {
        val two = Album("2", "Two", folderId = "off")
        sync(listOf(song("old", SongFacts(likedAt = 10)), song("new", SongFacts(likedAt = 30)), song("no"), song("hidden", SongFacts(likedAt = 40), on = "2")), listOf(one.copy(folderId = "on"), two))
        library.putFolderNames(listOf(MusicFolder("on", "On"), MusicFolder("off", "Off")))
        library.showFolders(setOf("on"))
        library.putSource(3, GuestMusic(albums = listOf(Album("9", "Theirs")), songs = listOf(song("theirs", SongFacts(likedAt = 50), on = "9"))))
        fun ids() = runBlocking { library.likedSongs().map { it.id } }
        assertEquals("Not another user's, nor one of a library that's off", listOf("new", "old"), ids())
        // Liked and unliked here.
        library.setStarred("no", true)
        library.setStarred("old", false)
        assertEquals(listOf("no", "new"), ids())
        // The server's list, asked again: it only knows of the libraries shown.
        SongFactsCache.heard("old", SongFacts(likedAt = 60))
        library.setLiked(listOf(Song("old", "Song old"), Song("new", "Song new")))
        assertEquals(listOf("old", "new"), ids())
        library.showFolders(emptySet())
        assertEquals("Those in a library that was off stay liked", listOf("old", "hidden", "new"), ids())
        assertEquals("And another user's are theirs", true, library.song("theirs")?.starred)
    }

    @Test fun aPlayAndStarsGivenHereCount() = runBlocking {
        sync(listOf(song("a", SongFacts(addedAt = 5, playedAt = 100, plays = 4))))
        library.played("a", 200)
        library.played("a", 150)
        library.setStars("a", 3)
        assertEquals(listOf("0", "5", "200", "6", "3", null), kept("a"))
        assertEquals("Lists see it at once", SongFacts(addedAt = 5, playedAt = 200, plays = 6, stars = 3), SongFactsCache["a"])
        library.played("not in the library", 200)
        assertNull(library.song("not in the library"))
    }

    @Test fun aCardOfYourOwnPicksTheSameSongsFromTheLightList() = runBlocking {
        val artists = listOf(ArtistRef("x", "Guest"))
        val songs = (1..60).map { i ->
            Song("s$i", "Song $i", artist = if (i % 3 == 0) "Host" else "Other", album = "One", albumId = "1", year = 1960 + i, genre = if (i % 2 == 0) "Jazz" else null,
                durationSec = i * 10, starred = i % 5 == 0, artists = if (i % 7 == 0) artists else emptyList())
        }
        sync(songs)
        fun card(vararg rules: CardRule) = PinnedCard("c", "Card", rules = rules.toList(), size = 20)
        for (card in listOf(
            card(CardRule(RuleField.GENRE, RuleOp.CONTAINS, "jazz")), card(CardRule(RuleField.ARTIST, RuleOp.CONTAINS, "guest")),
            card(CardRule(RuleField.YEAR, RuleOp.AT_LEAST, "1990"), CardRule(RuleField.FAVOURITE, RuleOp.YES)), card(CardRule(RuleField.LENGTH, RuleOp.AT_MOST, "5")),
        )) {
            val full = pickRuleSongs(library.allSongs().sortedBy { it.id }, card, kotlin.random.Random(1)).map { it.id }
            assertEquals(card.detail, full, pickRuleSongs(library.songsForRules(artists = card.rules.any { it.field == RuleField.ARTIST }).sortedBy { it.id }, card, kotlin.random.Random(1)).map { it.id })
        }
    }

    @Test fun playsForARuleAreTheNewerOfWhatIsKnown() {
        val day = 86_400_000L
        sync(listOf(song("a", SongFacts(playedAt = 20 * day, plays = 10)), song("b", SongFacts(plays = 2)), song("never")))
        val rows = runBlocking { library.songPlays() }
        val noted = mapOf("a" to ServerPlays(12, 18), "c" to ServerPlays(1, null))
        assertEquals(
            mapOf("a" to ServerPlays(12, 20), "b" to ServerPlays(2, null), "c" to ServerPlays(1, null)),
            serverPlays(rows, noted, ZoneOffset.UTC),
        )
        assertEquals(mapOf("a" to "1"), runBlocking { library.albumIdsOf(listOf("a", "gone")) })
    }
}
