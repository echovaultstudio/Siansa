package app.siansa.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import app.siansa.data.Credits
import app.siansa.data.SearchKey
import app.siansa.data.creditedAs
import app.siansa.mix.SongIndex

/** Songs whose library is shown (issue #376): no album, or an album in a chosen library. */
const val VISIBLE_SONG = " AND (albumId IS NULL OR albumId IN (SELECT id FROM albums WHERE visible = 1))"

/**
 * [VISIBLE_SONG] for songs a query finds by something else. The plus before albumId keeps SQLite from finding them
 * through the albums shown instead: that would read every song in the library.
 */
const val FOUND_VISIBLE_SONG = " AND (+albumId IS NULL OR +albumId IN (SELECT id FROM albums WHERE visible = 1))"

/** The songs an artist may be on ([LibraryDao.songsCrediting]). */
const val SONGS_CREDITING = "SELECT * FROM songs WHERE (artistId = :artistId OR albumId IS NULL OR " +
    "albumId IN (SELECT albumId FROM album_credits WHERE who IN (:who)))" + FOUND_VISIBLE_SONG

/** The songs a play's title may mean ([LibraryDao.songsTitled], [LibraryDao.ownSongsTitled]). */
const val SONGS_TITLED = "SELECT rowid AS place, id, title, artist FROM songs WHERE id IN (SELECT songId FROM song_titles WHERE title IN (:titles))"

/**
 * Artists with something in a shown library, or another user's (issue #376). Those with no album shown are looked up among
 * the songs one by one, by [SongEntity.artistId]: a list of every song's artist reads every song.
 */
const val VISIBLE_ARTIST = "(id IN (SELECT artistId FROM albums WHERE visible = 1 AND artistId IS NOT NULL) OR id IN (SELECT id FROM sources) " +
    "OR EXISTS (SELECT 1 FROM songs WHERE songs.artistId = artists.id" + FOUND_VISIBLE_SONG + "))"

/** Songs with a genre in a shown library; from the index on both alone, without reading a song. */
const val WITH_GENRE = "FROM songs WHERE genre > ''" + FOUND_VISIBLE_SONG

/**
 * The songs with [LibraryDao.songsFound]'s term in what they're searched by, from the index on it alone. When a letter or
 * two are typed that's thousands, and only so many of them are read: every song called just what was typed is, then those
 * whose title starts with it. INSTR, as LIKE takes Android several times as long: it folds the case of every letter, and
 * these are all small already.
 */
const val SONGS_WITH = "SELECT rowid FROM songs WHERE searchKey >= :title || '${SearchKey.MARK}' AND searchKey < :title || '${SearchKey.AFTER_MARK}'" + FOUND_VISIBLE_SONG + " " +
    "UNION SELECT rowid FROM (SELECT rowid FROM songs WHERE searchKey >= :term AND searchKey < :term || char(1114111)" + FOUND_VISIBLE_SONG + " LIMIT :limit) " +
    "UNION SELECT rowid FROM (SELECT rowid FROM songs WHERE INSTR(searchKey, :term) > 0" + FOUND_VISIBLE_SONG + " LIMIT :limit)"

/** A song as stored on the phone. [searchKey] is what search finds it by ([app.siansa.data.SearchKey]). */

@Entity(
    tableName = "songs",
    indices = [
        Index("albumId"), Index("artistId"), Index("starred"), Index("stars"),
        // With the album beside them, what's shown of a search and of the genres is worked out from the index, without the songs.
        Index("genre", "albumId"), Index("searchKey", "albumId"),
    ],
)
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val durationSec: Int,
    val track: Int?,
    val disc: Int?,
    val year: Int?,
    val genre: String?,
    val trackGain: Float?,
    val albumGain: Float?,
    val trackPeak: Float?,
    val albumPeak: Float?,
    val starred: Boolean,
    val searchKey: String,
    /**
     * Every artist credited on the song (Navidrome's OpenSubsonic "artists", Emby's ArtistItems) as JSON, so a
     * featured or compilation artist is found and their page knows the song (beta testers #34).
     */
    @androidx.room.ColumnInfo(defaultValue = "") val credits: String = "",
    /** The type of its file ("flac"), when the server says. */
    val suffix: String? = null,
    /** What the server says of it besides the tags: [app.siansa.data.SongFacts]. */
    @androidx.room.ColumnInfo(defaultValue = "0") val likedAt: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val addedAt: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val playedAt: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val plays: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val stars: Int = 0,
)

/**
 * An album as Navidrome lists it. Albums with the same [groupKey] (name + album artist) in different
 * libraries are one album on screen; [isPrimary] marks the copy that represents the group in lists.
 */
@Entity(
    tableName = "albums",
    indices = [Index("groupKey"), Index("artistId"), Index("artistKey"), Index("isPrimary")],
)
data class AlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val coverArt: String?,
    val songCount: Int,
    val durationSec: Int,
    val year: Int?,
    val genre: String?,
    val created: String?,
    val playCount: Long,
    val releaseTypes: String,
    val isCompilation: Boolean,
    val sortKey: String,
    val artistKey: String,
    val groupKey: String,
    val signature: String,
    val isPrimary: Boolean = true,
    /** Which Navidrome library it's in, when the server has several (issue #376). */
    val folderId: String? = null,
    /** Whether its library is chosen to show; every library is kept, so switching one is instant (issue #376). */
    @androidx.room.ColumnInfo(defaultValue = "1") val visible: Boolean = true,
    /** Its record labels, each between two [LABEL_MARK]s ("‹A›‹B›"), so one can be matched whole (#558). */
    @androidx.room.ColumnInfo(defaultValue = "''") val labels: String = "",
    /** Its stars (issue #1334), as the server said with the last sync; 0 for none. */
    @androidx.room.ColumnInfo(defaultValue = "0") val stars: Int = 0,
)

/**
 * Who the songs on album [albumId] credit: [who] is an artist's id, or a name in a song's artist text, normalised
 * ([app.siansa.data.creditedAs]). The songs an artist is on are found through it: without it, every song in the library
 * had to be read for each artist's page (issue #1839). Written and deleted with the songs, so it's never behind them.
 */
@Entity(tableName = "album_credits", primaryKeys = ["who", "albumId"])
data class AlbumCreditEntity(val who: String, val albumId: String)

/**
 * What a song is found by when a play names it by its title: [title] is one of the keys of its title
 * ([app.siansa.mix.SongIndex.keysOf]). Without it, every song in the library had to be read to match the plays of a
 * listening report or a time machine page. Written and deleted with the songs, so it's never behind them.
 */
@Entity(tableName = "song_titles", primaryKeys = ["title", "songId"])
data class SongTitleEntity(val title: String, val songId: String)

/**
 * What a server answered about something in the library ([app.siansa.data.KeptAnswers]): [kind] is what was asked
 * ([app.siansa.data.AnswerKind]), [id] what about, [value] the answer as JSON, and [at] when it was asked (ms).
 */
@Entity(tableName = "answers", primaryKeys = ["kind", "id"])
data class AnswerEntity(val kind: String, val id: String, val value: String, val at: Long)

/** The song at [place] of a server's playlist; [outside] is the song itself as JSON when the library doesn't have it. */
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "place"])
data class PlaylistSongEntity(val playlistId: String, val place: Int, val songId: String, val outside: String?)

/** What brackets each label in [AlbumEntity.labels]; a character no label has. */
const val LABEL_MARK = "\u001F"

@Entity(tableName = "artists", indices = [Index("sortKey")])
data class ArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val albumCount: Int,
    val coverArt: String?,
    val imageUrl: String?,
    val sortKey: String,
    /** MusicBrainz ID, when Navidrome has one (issue #359). */
    val mbid: String? = null,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val songCount: Int,
    val durationSec: Int,
    val coverArt: String?,
    val owner: String?,
    val comment: String?,
    val changed: String?,
    val position: Int,
)

/**
 * Songs, albums, artists, playlists and covers that come from another user shown alongside the one in use
 * (issue #141), with that user's id. Everything not listed here is the user in use's own.
 */
@Entity(tableName = "sources", indices = [Index("source")])
data class SourceEntity(@PrimaryKey val id: String, val source: Int)

@Entity(tableName = "meta")
data class MetaEntity(@PrimaryKey val key: String, val value: String)

data class AlbumSignature(val id: String, val signature: String)
data class AlbumCoverRow(val id: String, val coverArt: String?)
data class AlbumGroupRow(val id: String, val groupKey: String, val songCount: Int, val visible: Boolean = true)
data class AlbumTypeRow(val releaseTypes: String, val isCompilation: Boolean)
data class GenreRow(val name: String, val songCount: Int, val most: Int)
/** A row of a list of every song, with where it is in the library ([place]). */
interface Placed { val place: Long }
data class PlacedSong(override val place: Long, @androidx.room.Embedded val song: SongEntity) : Placed
/** A song in a list of all of them: what its row shows and is sorted by. */
data class SongRow(
    override val place: Long, val id: String, val title: String, val artist: String, val albumId: String?, val coverArt: String?,
    val addedAt: Long, val playedAt: Long, val plays: Long,
) : Placed
/** A song a search found: what says how well it answers it. */
data class SongFoundRow(val id: String, val title: String, val artist: String, val album: String, val artistId: String?, val searchKey: String)
/** Just what matching songs by title and artist needs (issue #186's time machine), with where it is in the library. */
data class SongTitleRow(val place: Long, val id: String, val title: String, val artist: String)
/** A song's or an album's stars, when a song was liked, and how often and when last the server says it was played. */
data class StarsRow(val id: String, val stars: Int)
data class LikedAtRow(val id: String, val likedAt: Long)
data class SongPlaysRow(val id: String, val plays: Long, val playedAt: Long)
data class SongByRow(val id: String, val albumId: String?, val artistId: String?, val artist: String)
data class SongGenreRow(val id: String, val genre: String)
data class SongAlbumRow(val id: String, val albumId: String)
/** What the rules of a card go by (issue #663): one can be about any song, so they're read light. */
data class SongRuleRow(
    override val place: Long, val id: String, val title: String, val artist: String, val album: String, val albumId: String?, val genre: String?, val year: Int?,
    val durationSec: Int, val starred: Boolean, val credits: String, val suffix: String?,
) : Placed
/** A type of file ([suffix]) an album's songs have. */
data class AlbumSuffixRow(val albumId: String, val suffix: String)

@Dao
interface LibraryDao {
    // Songs
    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun song(id: String): SongEntity?

    @Query("SELECT * FROM songs WHERE id IN (:ids)" + VISIBLE_SONG)
    suspend fun songs(ids: List<String>): List<SongEntity>

    /** The songs one of [titles] ([SongTitleEntity.title]) may mean; which it is, is for [app.siansa.mix.SongIndex] to say. */
    @Query(SONGS_TITLED + FOUND_VISIBLE_SONG)
    suspend fun songsTitled(titles: List<String>): List<SongTitleRow>

    /** The same of the user in use's own songs (not another user's), shown or not: what their history is matched against (issue #1788). */
    @Query(SONGS_TITLED + " AND +id NOT IN (SELECT id FROM sources)")
    suspend fun ownSongsTitled(titles: List<String>): List<SongTitleRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun putSongTitles(titles: List<SongTitleEntity>)

    @Query("DELETE FROM song_titles WHERE songId IN (SELECT id FROM songs WHERE albumId IN (:albumIds))")
    suspend fun deleteTitlesOfAlbums(albumIds: List<String>)

    /** The titles of songs that aren't there any more. */
    @Query("DELETE FROM song_titles WHERE songId NOT IN (SELECT id FROM songs)")
    suspend fun deleteUnusedTitles()

    @Query("SELECT * FROM songs WHERE id IN (:ids) AND id NOT IN (SELECT id FROM sources)")
    suspend fun ownSongs(ids: List<String>): List<SongEntity>

    /** The next [count] of every song shown, after the one at [after]. */
    @Query("SELECT rowid AS place, * FROM songs WHERE rowid > :after" + FOUND_VISIBLE_SONG + " ORDER BY rowid LIMIT :count")
    suspend fun allSongs(after: Long, count: Int): List<PlacedSong>

    /** The same with just what a list of them shows. */
    @Query("SELECT rowid AS place, id, title, artist, albumId, coverArt, addedAt, playedAt, plays FROM songs WHERE rowid > :after" + FOUND_VISIBLE_SONG + " ORDER BY rowid LIMIT :count")
    suspend fun songRows(after: Long, count: Int): List<SongRow>

    /** The cover id of the album that [id] is a song on, or is itself: a song's picture is named after the song, a disc's after its album. */
    @Query("SELECT coverArt FROM albums WHERE id = COALESCE((SELECT albumId FROM songs WHERE id = :id), :id)")
    suspend fun albumCoverOf(id: String): String?

    /** Every cover id Navidrome gives songs (`dc-…` for a disc, `mf-…` for a song with its own picture). */
    @Query("SELECT DISTINCT coverArt FROM songs WHERE coverArt IS NOT NULL")
    suspend fun songCoverIds(): List<String>

    @Query("SELECT * FROM songs WHERE albumId IN (:albumIds)")
    suspend fun songsOfAlbums(albumIds: List<String>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE (artistId = :artistId OR (artistId IS NULL AND artist = :name COLLATE NOCASE))" + VISIBLE_SONG)
    suspend fun songsOfArtist(artistId: String, name: String): List<SongEntity>

    /**
     * The songs that may credit an artist: those they're the main artist of ([artistId]), every song on the albums that
     * credit them ([who]: their id, and their name normalised) and the songs on no album. Which of them do is for
     * [app.siansa.data.isCredited] to say.
     */
    @Query(SONGS_CREDITING)
    suspend fun songsCrediting(artistId: String, who: List<String>): List<SongEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun putAlbumCredits(credits: List<AlbumCreditEntity>)

    @Query("DELETE FROM album_credits WHERE albumId IN (:albumIds)")
    suspend fun deleteCreditsOfAlbums(albumIds: List<String>)

    /** The credits of albums no song is on any more. */
    @Query("DELETE FROM album_credits WHERE albumId NOT IN (SELECT albumId FROM songs WHERE albumId IS NOT NULL)")
    suspend fun deleteUnusedCredits()

    @Query("SELECT * FROM songs WHERE rowid IN (SELECT rowid " + WITH_GENRE + " AND genre = :genre COLLATE NOCASE ORDER BY RANDOM() LIMIT :limit) ORDER BY RANDOM()")
    suspend fun songsOfGenre(genre: String, limit: Int): List<SongEntity>

    @Query("SELECT id, albumId, artistId, artist FROM songs WHERE id IN (:ids)" + FOUND_VISIBLE_SONG)
    suspend fun songsBy(ids: List<String>): List<SongByRow>

    @Query("SELECT id, genre FROM songs WHERE id IN (:ids) AND genre IS NOT NULL AND genre != ''")
    suspend fun genresOf(ids: List<String>): List<SongGenreRow>

    /** Random songs of the libraries and users shown (beta report 37b60d15). */
    @Query("SELECT * FROM songs WHERE rowid IN (SELECT rowid FROM songs WHERE 1 = 1" + VISIBLE_SONG + " ORDER BY RANDOM() LIMIT :limit) ORDER BY RANDOM()")
    suspend fun randomSongs(limit: Int): List<SongEntity>

    /** The songs called [title], and those with [term] in what they're searched by, with what says how well each answers the search. */
    @Query("SELECT id, title, artist, album, artistId, searchKey FROM songs WHERE rowid IN (" + SONGS_WITH + ")")
    suspend fun songsFound(title: String, term: String, limit: Int): List<SongFoundRow>

    @Query("SELECT * FROM songs WHERE starred = 1" + FOUND_VISIBLE_SONG)
    suspend fun starredSongs(): List<SongEntity>

    /** The songs shown that the user in use likes (not what another user shown with them does), the newest first. */
    @Query("SELECT * FROM songs WHERE starred = 1" + FOUND_VISIBLE_SONG + " AND id NOT IN (SELECT id FROM sources) ORDER BY likedAt DESC, title COLLATE NOCASE")
    suspend fun likedSongs(): List<SongEntity>

    @Query("UPDATE songs SET starred = :starred, likedAt = :at WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean, at: Long)

    /** None of the songs shown is liked by the user in use; another shown user's likes stay, and those in libraries that are off. */
    @Query("UPDATE songs SET starred = 0, likedAt = 0 WHERE starred = 1" + FOUND_VISIBLE_SONG + " AND id NOT IN (SELECT id FROM sources)")
    suspend fun clearStarred()

    /** When the songs liked were, of those it's known of. */
    @Query("SELECT id, likedAt FROM songs WHERE starred = 1 AND likedAt > 0")
    suspend fun likedDates(): List<LikedAtRow>

    /** No [likedAt] leaves the date of a song that is liked: not every server says when that was. */
    @Query("UPDATE songs SET likedAt = CASE WHEN :likedAt = 0 AND starred = 1 THEN likedAt ELSE :likedAt END, addedAt = :addedAt, playedAt = :playedAt, plays = :plays, stars = :stars WHERE id = :id")
    suspend fun setFacts(id: String, likedAt: Long, addedAt: Long, playedAt: Long, plays: Long, stars: Int)

    @Query("UPDATE songs SET plays = plays + 1, playedAt = MAX(playedAt, :at) WHERE id = :id")
    suspend fun addPlay(id: String, at: Long)

    @Query("UPDATE songs SET stars = :stars WHERE id = :id")
    suspend fun setStars(id: String, stars: Int)

    @Query("UPDATE albums SET stars = :stars WHERE id = :id")
    suspend fun setAlbumStars(id: String, stars: Int)

    @Query("SELECT id, stars FROM songs WHERE stars > 0 UNION ALL SELECT id, stars FROM albums WHERE stars > 0")
    suspend fun rated(): List<StarsRow>

    /** Of [ids], the songs and albums with no stars; songs only once the server has said something of them (they all have a date added then). */
    @Query("SELECT id FROM songs WHERE id IN (:ids) AND stars = 0 AND addedAt > 0 UNION ALL SELECT id FROM albums WHERE id IN (:ids) AND stars = 0")
    suspend fun unrated(ids: List<String>): List<String>

    @Query("SELECT id, albumId FROM songs WHERE albumId IS NOT NULL AND id IN (:ids)")
    suspend fun albumIdsOf(ids: List<String>): List<SongAlbumRow>

    @Query("SELECT id, plays, playedAt FROM songs WHERE plays > 0")
    suspend fun songPlays(): List<SongPlaysRow>

    @Query(
        "SELECT rowid AS place, id, title, artist, album, albumId, genre, year, durationSec, starred, credits, suffix FROM songs WHERE rowid > :after" +
            FOUND_VISIBLE_SONG + " ORDER BY rowid LIMIT :count",
    )
    suspend fun songsForRules(after: Long, count: Int): List<SongRuleRow>

    @Query("SELECT DISTINCT albumId, suffix FROM songs WHERE albumId IS NOT NULL AND suffix IS NOT NULL AND suffix != ''")
    suspend fun albumSuffixes(): List<AlbumSuffixRow>

    /** Each album that's another library's copy ([SongAlbumRow.id]), and the one that stands for it in lists. */
    @Query("SELECT copy.id AS id, shown.id AS albumId FROM albums copy JOIN albums shown ON shown.groupKey = copy.groupKey AND shown.isPrimary = 1 WHERE copy.isPrimary = 0")
    suspend fun albumCopies(): List<SongAlbumRow>

    /** The genres with the most songs; one spelled in several ways ("Hip-Hop", "hip-hop") is one, as most of its songs spell it ([GenreRow.most]). */
    @Query(
        "SELECT genre AS name, SUM(n) AS songCount, MAX(n) AS most FROM (SELECT genre, COUNT(*) AS n " + WITH_GENRE + " GROUP BY genre) " +
            "GROUP BY genre COLLATE NOCASE ORDER BY songCount DESC, name LIMIT :limit",
    )
    suspend fun genres(limit: Int): List<GenreRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSongs(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE albumId IN (:albumIds)")
    suspend fun deleteSongsOfAlbums(albumIds: List<String>)

    /** Every own song (other users' songs stay). */
    @Query("DELETE FROM songs WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllSongs()

    @Query("SELECT COUNT(*) FROM songs WHERE 1 = 1" + VISIBLE_SONG)
    suspend fun songCount(): Int

    // Albums
    @Query("SELECT * FROM albums WHERE id = :id")
    suspend fun album(id: String): AlbumEntity?

    @Query("SELECT id FROM albums WHERE id IN (:ids)")
    suspend fun knownAlbumIds(ids: List<String>): List<String>

    @Query("SELECT id FROM albums WHERE visible = 1 AND id IN (:ids)")
    suspend fun shownAlbumIds(ids: List<String>): List<String>

    @Query("SELECT * FROM albums WHERE groupKey = :groupKey ORDER BY isPrimary DESC")
    suspend fun albumGroup(groupKey: String): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 ORDER BY sortKey")
    suspend fun albumsByName(): List<AlbumEntity>

    /** The albums with one of these names, normalised. */
    @Query("SELECT * FROM albums WHERE isPrimary = 1 AND sortKey IN (:names) ORDER BY sortKey")
    suspend fun albumsNamed(names: List<String>): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 ORDER BY created DESC")
    suspend fun albumsByNewest(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 ORDER BY year DESC, sortKey")
    suspend fun albumsByYear(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 ORDER BY playCount DESC")
    suspend fun albumsByPlays(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 ORDER BY RANDOM() LIMIT :limit")
    suspend fun albumsRandom(limit: Int): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 AND (artistId = :artistId OR artistKey = :artistKey) ORDER BY year DESC")
    suspend fun albumsOfArtist(artistId: String, artistKey: String): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1 AND (INSTR(REPLACE(sortKey, ' ', ''), :term) > 0 OR INSTR(REPLACE(artistKey, ' ', ''), :term) > 0) ORDER BY sortKey LIMIT :limit")
    suspend fun searchAlbums(term: String, limit: Int): List<AlbumEntity>

    /** Albums tagged with [genre] (#558): the album's own genre, or any of its songs'; newest first. */
    @Query(
        "SELECT * FROM albums WHERE isPrimary = 1 AND (genre = :genre COLLATE NOCASE OR id IN " +
            "(SELECT albumId FROM songs WHERE genre = :genre COLLATE NOCASE AND albumId IS NOT NULL)) ORDER BY year DESC, sortKey"
    )
    suspend fun albumsWithGenre(genre: String): List<AlbumEntity>

    /** Albums on the record label [marked] (the label between two [LABEL_MARK]s) (#558); newest first. */
    @Query("SELECT * FROM albums WHERE isPrimary = 1 AND labels LIKE '%' || :marked || '%' ESCAPE '\\' ORDER BY year DESC, sortKey")
    suspend fun albumsWithLabel(marked: String): List<AlbumEntity>

    @Query("SELECT releaseTypes, isCompilation FROM albums WHERE isPrimary = 1")
    suspend fun albumTypes(): List<AlbumTypeRow>

    /** Every album's cover id, for caching song and disc covers per album cover version (issue #639). */
    @Query("SELECT id, coverArt FROM albums")
    suspend fun albumCovers(): List<AlbumCoverRow>

    /** Own albums only: other users' albums are kept up to date on their own. */
    @Query("SELECT id, signature FROM albums WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun albumSignatures(): List<AlbumSignature>

    @Query("SELECT id, groupKey, songCount, visible FROM albums")
    suspend fun albumGroups(): List<AlbumGroupRow>

    /** Every library shows (issue #376). */
    @Query("UPDATE albums SET visible = 1")
    suspend fun showAllFolders()

    /** The user in use's own albums (everything that isn't another user's) are hidden (issue #427). */
    @Query("UPDATE albums SET visible = 0 WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun hideOwnAlbums()

    /** Only albums in [folderIds] show, and albums without a library (another user's music). */
    @Query("UPDATE albums SET visible = CASE WHEN folderId IS NULL OR folderId IN (:folderIds) THEN 1 ELSE 0 END")
    suspend fun showFolders(folderIds: List<String>)

    @Query("UPDATE albums SET isPrimary = 0")
    suspend fun clearPrimary()

    @Query("UPDATE albums SET isPrimary = 1 WHERE id IN (:ids)")
    suspend fun markPrimary(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAlbums(albums: List<AlbumEntity>)

    @Query("DELETE FROM albums WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllAlbums()

    @Query("DELETE FROM albums WHERE id IN (:ids)")
    suspend fun deleteAlbums(ids: List<String>)

    @Query("SELECT COUNT(*) FROM albums WHERE isPrimary = 1")
    suspend fun albumCount(): Int

    // Artists
    @Query("SELECT * FROM artists WHERE " + VISIBLE_ARTIST + " ORDER BY sortKey")
    suspend fun artists(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE id = :id")
    suspend fun artist(id: String): ArtistEntity?

    /** An artist's picture id, as the server gives it now (beta report 95a30366). */
    @Query("UPDATE artists SET coverArt = :coverArt WHERE id = :id")
    suspend fun setArtistCover(id: String, coverArt: String)

    @Query("SELECT * FROM artists WHERE sortKey = :key LIMIT 1")
    suspend fun artistByKey(key: String): ArtistEntity?

    @Query("SELECT * FROM artists WHERE INSTR(REPLACE(sortKey, ' ', ''), :term) > 0 AND " + VISIBLE_ARTIST + " ORDER BY sortKey LIMIT :limit")
    suspend fun searchArtists(term: String, limit: Int): List<ArtistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putArtists(artists: List<ArtistEntity>)

    @Query("DELETE FROM artists WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllArtists()

    @Query("SELECT COUNT(*) FROM artists WHERE " + VISIBLE_ARTIST)
    suspend fun artistCount(): Int

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY position")
    suspend fun playlists(): List<PlaylistEntity>

    @Query("DELETE FROM playlists WHERE id NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllPlaylists()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlaylists(playlists: List<PlaylistEntity>)

    // Other users' items
    /** The other user an item came from, or null when it's the user in use's own (issue #356). */
    @Query("SELECT source FROM sources WHERE id = :id LIMIT 1")
    suspend fun sourceOf(id: String): Int?

    @Query("SELECT * FROM sources")
    suspend fun sources(): List<SourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSources(sources: List<SourceEntity>)

    /** Ids that turned out to be the user in use's own (they gained access to them). */
    @Query("DELETE FROM sources WHERE id IN (:ids)")
    suspend fun forgetSources(ids: List<String>)

    @Query("DELETE FROM songs WHERE id IN (SELECT id FROM sources WHERE source = :user)")
    suspend fun deleteSongsOfSource(user: Int)

    @Query("DELETE FROM albums WHERE id IN (SELECT id FROM sources WHERE source = :user)")
    suspend fun deleteAlbumsOfSource(user: Int)

    @Query("DELETE FROM artists WHERE id IN (SELECT id FROM sources WHERE source = :user)")
    suspend fun deleteArtistsOfSource(user: Int)

    @Query("DELETE FROM playlists WHERE id IN (SELECT id FROM sources WHERE source = :user)")
    suspend fun deletePlaylistsOfSource(user: Int)

    @Query("DELETE FROM sources WHERE source = :user")
    suspend fun deleteSource(user: Int)

    @Query("SELECT DISTINCT source FROM sources")
    suspend fun sourceUsers(): List<Int>

    @Query("SELECT id FROM songs WHERE id IN (:ids)")
    suspend fun knownSongIds(ids: List<String>): List<String>

    @Query("SELECT id FROM artists WHERE id IN (:ids)")
    suspend fun knownArtistIds(ids: List<String>): List<String>

    @Query("SELECT id FROM playlists WHERE id IN (:ids)")
    suspend fun knownPlaylistIds(ids: List<String>): List<String>

    /** Every album id sharing a name and album artist with one of [ids] (its copies in other libraries). */
    @Query("SELECT id FROM albums WHERE groupKey IN (SELECT groupKey FROM albums WHERE id IN (:ids))")
    suspend fun albumGroupIds(ids: List<String>): List<String>

    /** The albums [ids] and their copies in the same library, of those that show. */
    @Query("SELECT * FROM albums WHERE visible = 1 AND groupKey IN (SELECT groupKey FROM albums WHERE id IN (:ids))")
    suspend fun shownCopies(ids: List<String>): List<AlbumEntity>

    @Query("SELECT * FROM songs WHERE id IN (:ids) AND genre IS NOT NULL AND genre != ''")
    suspend fun songsWithGenre(ids: List<String>): List<SongEntity>

    @Query("SELECT * FROM albums WHERE isPrimary = 1")
    suspend fun primaryAlbums(): List<AlbumEntity>

    @Query("SELECT * FROM albums")
    suspend fun allAlbums(): List<AlbumEntity>

    // What servers answered
    @Query("SELECT * FROM answers WHERE kind = :kind AND id = :id")
    suspend fun answer(kind: String, id: String): AnswerEntity?

    @Query("SELECT * FROM answers WHERE kind = :kind")
    suspend fun answers(kind: String): List<AnswerEntity>

    @Query("SELECT * FROM answers WHERE kind = :kind AND id IN (:ids)")
    suspend fun answersAbout(kind: String, ids: List<String>): List<AnswerEntity>

    @Query("SELECT id FROM answers WHERE kind = :kind AND at >= :since")
    suspend fun answerIds(kind: String, since: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAnswers(answers: List<AnswerEntity>)

    @Query("DELETE FROM answers WHERE kind = :kind AND id IN (:ids)")
    suspend fun deleteAnswersAbout(kind: String, ids: List<String>)

    @Query("DELETE FROM answers WHERE kind = :kind")
    suspend fun deleteAnswers(kind: String)

    /** Every answer goes but those of [kinds], and those about other users' music. */
    @Query("DELETE FROM answers WHERE kind NOT IN (:kinds) AND id NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllAnswersBut(kinds: List<String>)

    @Query("DELETE FROM answers WHERE kind = :kind AND id = :id")
    suspend fun deleteAnswer(kind: String, id: String)

    @Query("DELETE FROM answers WHERE kind IN (:kinds) AND at < :before")
    suspend fun deleteOldAnswers(kinds: List<String>, before: Long)

    // Playlists' songs
    @Query("SELECT * FROM playlist_songs WHERE playlistId = :id ORDER BY place")
    suspend fun playlistSongs(id: String): List<PlaylistSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlaylistSongs(songs: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId NOT IN (SELECT id FROM sources)")
    suspend fun deleteAllPlaylistSongs()

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    suspend fun deletePlaylistSongs(id: String)

    /** Every song of [ids], in a library that's off too: what's on a playlist is the server's to say. */
    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun anySongs(ids: List<String>): List<SongEntity>

    // Meta
    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(meta: MetaEntity)
}

@Database(
    entities = [
        SongEntity::class, AlbumEntity::class, ArtistEntity::class, PlaylistEntity::class, MetaEntity::class, SourceEntity::class,
        AlbumCreditEntity::class, SongTitleEntity::class, AnswerEntity::class, PlaylistSongEntity::class,
    ],
    version = 11,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        /** Version 2 adds the list of other users' items, keeping the synced library. */
        val ADD_SOURCES = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sources` (`id` TEXT NOT NULL, `source` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sources_source` ON `sources` (`source`)")
            }
        }

        /** Version 3 keeps each artist's MusicBrainz ID (issue #359); it fills in on the next sync. */
        val ADD_ARTIST_MBID = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `artists` ADD COLUMN `mbid` TEXT")
            }
        }

        /**
         * Version 4 keeps every Navidrome library and which one each album is in, showing only the chosen ones
         * (issue #376); the next sync fetches the libraries not on the phone yet.
         */
        val ADD_ALBUM_FOLDERS = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `albums` ADD COLUMN `folderId` TEXT")
                db.execSQL("ALTER TABLE `albums` ADD COLUMN `visible` INTEGER NOT NULL DEFAULT 1")
            }
        }

        /**
         * Version 5 keeps every artist credited on a song (beta testers #34). Forgetting the albums' signatures makes
         * the next sync fetch every song again, so the credits fill in without starting over.
         */
        val ADD_SONG_CREDITS = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `credits` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `albums` SET `signature` = ''")
            }
        }

        /**
         * Version 6 keeps each album's record labels (#558). Forgetting the last scan makes the next sync read the album
         * list again (which carries the labels) without fetching any songs.
         */
        val ADD_ALBUM_LABELS = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `albums` ADD COLUMN `labels` TEXT NOT NULL DEFAULT ''")
                db.execSQL("DELETE FROM `meta` WHERE `key` = 'lastScan'")
            }
        }

        /**
         * Version 7 keeps who is on which album ([AlbumCreditEntity]). It's made here from the songs on the phone, so it's
         * there at once and nothing has to be synced again.
         */
        val ADD_ALBUM_CREDITS = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `album_credits` (`who` TEXT NOT NULL, `albumId` TEXT NOT NULL, PRIMARY KEY(`who`, `albumId`))")
                db.compileStatement("INSERT OR IGNORE INTO `album_credits` (`who`, `albumId`) VALUES (?, ?)").use { add ->
                    db.query("SELECT DISTINCT `albumId`, `artist`, `credits` FROM `songs` WHERE `albumId` IS NOT NULL").use { songs ->
                        while (songs.moveToNext()) {
                            add.bindString(2, songs.getString(0))
                            for (who in creditedAs(songs.getString(1), Credits.decode(songs.getString(2)))) {
                                add.bindString(1, who)
                                add.executeInsert()
                            }
                        }
                    }
                }
            }
        }

        /** Version 8 keeps what each song is found by from a play's title ([SongTitleEntity]), made here like version 7's. */
        val ADD_SONG_TITLES = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `song_titles` (`title` TEXT NOT NULL, `songId` TEXT NOT NULL, PRIMARY KEY(`title`, `songId`))")
                db.compileStatement("INSERT OR IGNORE INTO `song_titles` (`title`, `songId`) VALUES (?, ?)").use { add ->
                    db.query("SELECT `id`, `title` FROM `songs`").use { songs ->
                        while (songs.moveToNext()) {
                            add.bindString(2, songs.getString(0))
                            for (title in SongIndex.keysOf(songs.getString(1))) {
                                add.bindString(1, title)
                                add.executeInsert()
                            }
                        }
                    }
                }
            }
        }

        /**
         * Version 9 keeps what the server says of each song besides its tags, and its file type. Forgetting the albums'
         * signatures and the last scans makes the next sync fetch every song again, so they fill in without starting over.
         */
        val ADD_SONG_FACTS = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `suffix` TEXT")
                for (fact in listOf("likedAt", "addedAt", "playedAt", "plays", "stars")) {
                    db.execSQL("ALTER TABLE `songs` ADD COLUMN `$fact` INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_stars` ON `songs` (`stars`)")
                db.execSQL("UPDATE `albums` SET `signature` = ''")
                db.execSQL("DELETE FROM `meta` WHERE `key` = 'lastScan' OR `key` LIKE 'guest.%.lastScan'")
            }
        }

        /**
         * Version 10 keeps what servers answered, playlists' songs and albums' stars. Forgetting the last scan makes the
         * next sync read the album list again, which carries the stars and most of what an album's page shows.
         */
        val ADD_ANSWERS = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `answers` (`kind` TEXT NOT NULL, `id` TEXT NOT NULL, `value` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`kind`, `id`))")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlist_songs` (`playlistId` TEXT NOT NULL, `place` INTEGER NOT NULL, `songId` TEXT NOT NULL, " +
                        "`outside` TEXT, PRIMARY KEY(`playlistId`, `place`))",
                )
                db.execSQL("ALTER TABLE `albums` ADD COLUMN `stars` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("DELETE FROM `meta` WHERE `key` = 'lastScan'")
            }
        }

        /**
         * Version 11 finds songs and counts genres from an index of just that. What each song is searched by is made anew
         * from the song ([SearchKey]); nothing has to be synced again.
         */
        val ADD_SEARCH_INDEX = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.compileStatement("UPDATE `songs` SET `searchKey` = ? WHERE rowid = ?").use { set ->
                    var after = Long.MIN_VALUE
                    do {
                        val before = after
                        db.query("SELECT rowid, `title`, `artist`, `album`, `credits` FROM `songs` WHERE rowid > $after ORDER BY rowid LIMIT 4000").use { songs ->
                            while (songs.moveToNext()) {
                                after = songs.getLong(0)
                                set.bindString(1, SearchKey.of(songs.getString(1), songs.getString(2), songs.getString(3), Credits.decode(songs.getString(4))))
                                set.bindLong(2, after)
                                set.executeUpdateDelete()
                            }
                        }
                    } while (after != before)
                }
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_searchKey_albumId` ON `songs` (`searchKey`, `albumId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_genre_albumId` ON `songs` (`genre`, `albumId`)")
                db.execSQL("DROP INDEX IF EXISTS `index_songs_genre`")
            }
        }

        fun open(context: Context): LibraryDatabase =
            Room.databaseBuilder(context, LibraryDatabase::class.java, app.siansa.data.Users.scoped(app.siansa.data.UserFiles.DATABASE))
                .addMigrations(ADD_SOURCES, ADD_ARTIST_MBID, ADD_ALBUM_FOLDERS, ADD_SONG_CREDITS, ADD_ALBUM_LABELS, ADD_ALBUM_CREDITS, ADD_SONG_TITLES, ADD_SONG_FACTS, ADD_ANSWERS, ADD_SEARCH_INDEX)
                // The library can always be synced again, so any other schema change simply starts fresh.
                .fallbackToDestructiveMigration()
                .build()
    }
}
