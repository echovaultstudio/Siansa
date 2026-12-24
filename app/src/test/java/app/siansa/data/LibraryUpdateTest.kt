package app.siansa.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A library synced by an earlier version of the app is kept when the database gets something new, and what's new is filled in from it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LibraryUpdateTest {
    private val context = RuntimeEnvironment.getApplication()

    /** The library as version 6 of the database had it (Siansa 1.11), with [songs]: id, artist text, main artist's id, album, credits. */
    private fun version6(songs: List<List<String?>>) {
        val file = context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            VERSION_6.forEach { db.execSQL(it) }
            db.execSQL("INSERT INTO artists VALUES ('host', 'The Host', 1, NULL, NULL, 'the host', NULL)")
            db.execSQL(
                "INSERT INTO albums VALUES ('1', 'One', 'The Host', 'host', NULL, 2, 400, 2020, NULL, NULL, 0, '', 0, 'one', 'the host', 'one|the host', 'x', 1, NULL, 1, '')",
            )
            db.execSQL("INSERT INTO meta VALUES ('syncedAt', '1700000000000')")
            db.execSQL("INSERT INTO meta VALUES ('lastScan', '2026-12-01T10:00:00Z')")
            songs.forEach { (id, artist, artistId, albumId, credits) ->
                db.execSQL(
                    "INSERT INTO songs VALUES (?, ?, ?, ?, 'One', ?, NULL, 200, 1, 1, 2020, NULL, NULL, NULL, NULL, NULL, 0, '', ?)",
                    arrayOf(id, "Song $id", artist, artistId, albumId, credits),
                )
            }
            db.version = 6
        }
    }

    @Test fun whatSongsAreFoundByIsFilledInFromTheSongsOnThePhone() {
        version6(
            listOf(
                listOf("a", "The Host feat. ROSALÍA", "host", "1", """[{"id":"host","name":"The Host"},{"id":"guest","name":"ROSALÍA"}]"""),
                listOf("b", "Someone & Another", "s", "1", ""),
                listOf("loose", "Another", "n", null, ""),
            ),
        )
        val library = LibraryRepository(context)
        runBlocking {
            assertEquals("The library stays, with the date it was synced", "1700000000000", library.meta(LibraryRepository.META_SYNCED_AT))
            assertEquals(setOf("a", "b", "loose"), library.allSongs().map { it.id }.toSet())
            assertEquals(listOf("a"), library.songsCredited(Artist("guest", "ROSALÍA")).map { it.id })
            assertEquals(listOf("a"), library.songsCredited(Artist("by-name", "Rosalía")).map { it.id })
            assertEquals(setOf("b", "loose"), library.songsCredited(Artist("n", "Another")).map { it.id }.toSet())
            assertEquals(Artist("guest", "ROSALÍA"), library.creditedArtist("guest"))
            assertEquals("And what a play finds each song by", listOf("b"), library.songsTitled(listOf("song B")).map { it.id })
            assertNull("The next sync looks again", library.meta(LibraryRepository.META_LAST_SCAN))
            assertEquals("And reads every song, for what the server says of them", setOf(""), library.albumSignatures().values.toSet())
        }
    }

    private companion object {
        /** What Room made for version 6. */
        val VERSION_6 = listOf(
            "CREATE TABLE `songs` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artistId` TEXT, `album` TEXT NOT NULL, `albumId` TEXT, `coverArt` TEXT, `durationSec` INTEGER NOT NULL, `track` INTEGER, `disc` INTEGER, `year` INTEGER, `genre` TEXT, `trackGain` REAL, `albumGain` REAL, `trackPeak` REAL, `albumPeak` REAL, `starred` INTEGER NOT NULL, `searchKey` TEXT NOT NULL, `credits` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))",
            "CREATE INDEX `index_songs_albumId` ON `songs` (`albumId`)",
            "CREATE INDEX `index_songs_artistId` ON `songs` (`artistId`)",
            "CREATE INDEX `index_songs_genre` ON `songs` (`genre`)",
            "CREATE INDEX `index_songs_starred` ON `songs` (`starred`)",
            "CREATE TABLE `albums` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `artist` TEXT NOT NULL, `artistId` TEXT, `coverArt` TEXT, `songCount` INTEGER NOT NULL, `durationSec` INTEGER NOT NULL, `year` INTEGER, `genre` TEXT, `created` TEXT, `playCount` INTEGER NOT NULL, `releaseTypes` TEXT NOT NULL, `isCompilation` INTEGER NOT NULL, `sortKey` TEXT NOT NULL, `artistKey` TEXT NOT NULL, `groupKey` TEXT NOT NULL, `signature` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `folderId` TEXT, `visible` INTEGER NOT NULL DEFAULT 1, `labels` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))",
            "CREATE INDEX `index_albums_groupKey` ON `albums` (`groupKey`)",
            "CREATE INDEX `index_albums_artistId` ON `albums` (`artistId`)",
            "CREATE INDEX `index_albums_artistKey` ON `albums` (`artistKey`)",
            "CREATE INDEX `index_albums_isPrimary` ON `albums` (`isPrimary`)",
            "CREATE TABLE `artists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `albumCount` INTEGER NOT NULL, `coverArt` TEXT, `imageUrl` TEXT, `sortKey` TEXT NOT NULL, `mbid` TEXT, PRIMARY KEY(`id`))",
            "CREATE INDEX `index_artists_sortKey` ON `artists` (`sortKey`)",
            "CREATE TABLE `playlists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `songCount` INTEGER NOT NULL, `durationSec` INTEGER NOT NULL, `coverArt` TEXT, `owner` TEXT, `comment` TEXT, `changed` TEXT, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE `meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))",
            "CREATE TABLE `sources` (`id` TEXT NOT NULL, `source` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX `index_sources_source` ON `sources` (`source`)",
            "CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
            "INSERT INTO room_master_table (id, identity_hash) VALUES (42, '987812da278219346e4bb0e3b6d2e4b9')",
        )
    }
}
