package app.siansa.data

import android.app.Application
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the database takes, part by part, and packing it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DatabaseCareTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository
    private lateinit var history: PlayHistory
    private lateinit var care: DatabaseCare

    @Before fun open() {
        library = LibraryRepository(context)
        history = PlayHistory(context, 0)
        care = DatabaseCare(library, history)
    }

    @After fun close() = history.close()

    private fun song(n: Int) = Song("song-$n-0123456789abcdef", "A song with a name of its own $n", "Artist ${n % 300}", "artist-${n % 300}", "Album ${n % 900}", "album-${n % 900}", "cover-$n", genre = "Genre ${n % 20}")

    private fun sync(songs: List<Song>) = runBlocking { library.putAlbumsAndSongs(songs.map { Album(it.albumId!!, it.album, it.artist, it.artistId) }.distinctBy { it.id }, songs, emptyList(), emptyList()) }

    private fun size() = runBlocking { care.size() }

    @Test fun thePartsAreTheWholeOfIt() = runBlocking {
        val empty = size()
        assertEquals("Nothing in it yet but the file itself", empty.bytes, empty.parts.values.sum())
        sync((1..6_000).map(::song))
        val music = size()
        assertEquals(music.bytes, music.parts.values.sum())
        assertEquals(music.bytes, care.bytes())
        assertTrue("$music", music.of(DatabasePart.MUSIC) > music.bytes / 3)
        assertTrue("$music", music.of(DatabasePart.LISTS) > music.bytes / 6)
        assertEquals(0L, music.of(DatabasePart.ARTISTS) + music.of(DatabasePart.DOWNLOADS))
        val words = "word ".repeat(400)
        library.putAnswers((1..500).map { KeptAnswers.entity(AnswerKind.ARTIST, "artist-$it", ArtistInfo(words, null, null, emptyList()), ArtistInfo.serializer(), 1) })
        library.putAnswers((1..250).map { KeptAnswers.entity(AnswerKind.LYRICS, "song-$it", words, kotlinx.serialization.serializer<String>(), 1) })
        library.putAnswers(listOf(KeptAnswers.entity(AnswerKind.PLAYLIST, "p", words, kotlinx.serialization.serializer<String>(), 1)))
        history.addAll((1..5_000).map { PlayEvent("song-${it % 700}", "A song $it", "Artist", null, 1_700_000_000_000L + it * 200_000L) })
        val all = size()
        assertEquals(all.bytes, all.parts.values.sum())
        // A million letters of biographies and half as many of lyrics; the playlist is with the music.
        assertTrue("$all", all.of(DatabasePart.ARTISTS) in 800_000..1_800_000)
        assertTrue("$all", all.of(DatabasePart.DOWNLOADS) * 2 in all.of(DatabasePart.ARTISTS) * 9 / 10..all.of(DatabasePart.ARTISTS) * 11 / 10)
        assertEquals(history.bytes(), all.of(DatabasePart.PLAYS))
        assertTrue("$all", all.of(DatabasePart.PLAYS) > empty.of(DatabasePart.PLAYS))
    }

    /** Deleted albums leave half-empty pages behind, which only writing the file anew gets rid of. */
    @Test fun packingItFreesWhatIsNoLongerUsedAndKeepsTheRest() = runBlocking {
        val songs = (1..6_000).map(::song)
        sync(songs)
        history.addAll((1..3_000).map { PlayEvent("song-$it", "A song $it", "Artist", null, 1_700_000_000_000L + it * 200_000L) })
        care.compact()
        val full = care.bytes()
        // Every other album goes: half of every page is empty.
        val gone = songs.mapNotNull { it.albumId }.distinct().filterIndexed { i, _ -> i % 2 == 0 }
        library.putAlbumsAndSongs(emptyList(), emptyList(), emptyList(), gone)
        val before = care.bytes()
        val freed = care.compact()
        assertEquals("As much as the page's number goes down", before - care.bytes(), freed)
        assertTrue("$freed freed of $before", freed > full / 4)
        assertTrue("${care.bytes()} of $full", care.bytes() < full * 3 / 4)
        assertEquals(songs.count { it.albumId !in gone }, library.songCount())
        assertEquals(3_000, history.count())
        assertTrue("Nothing more the second time", care.compact() < 50_000)
        assertEquals("Still found", 1, library.search("own 1002").songs.size)
    }
}
