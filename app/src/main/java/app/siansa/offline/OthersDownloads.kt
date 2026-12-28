package app.siansa.offline

import app.siansa.data.Song
import app.siansa.net.ApiException
import app.siansa.net.MusicSource

/**
 * Songs downloaded from another login shown next to the one in use ([DownloadList.others]). They're among the downloads
 * of the login in use, and go when that other login is removed, unless a login still here can play them too.
 */
object OthersDownloads {
    /** [list] with whose its songs are, for those [owners] knows and that aren't noted yet. */
    fun noted(list: DownloadList, owners: Map<String, Int>): DownloadList {
        if (owners.isEmpty()) return list
        val here = list.done.map { it.song.id } + list.waiting.map { it.id }
        val new = here.filter { it in owners && it !in list.others }.associateWith { owners.getValue(it) }
        return if (new.isEmpty()) list else list.copy(others = list.others + new)
    }

    /** The songs of [list] that came with a login that isn't on the phone any more ([logins] are). */
    fun left(list: DownloadList, logins: Collection<Int>): List<Song> =
        (list.done.map { it.song } + list.waiting).filter { song -> list.others[song.id]?.let { it !in logins } == true }

    /**
     * [list] without the songs [gone]: out of every album, playlist and artist that had them, one left with no songs
     * too. Not counted as removed by hand, so choosing them again later downloads them. [kept] are songs a login still
     * here has as well: that login's from now on, or null for the one in use's own.
     */
    fun without(list: DownloadList, gone: Set<String>, kept: Map<String, Int?>): DownloadList {
        val others = list.others - kept.keys + kept.mapNotNull { (id, login) -> login?.let { id to it } }
        val items = list.items.map { item -> item.copy(songIds = item.songIds.filterNot { it in gone }) }
            .filterIndexed { i, item -> item.songIds.isNotEmpty() || list.items[i].songIds.isEmpty() }
        return OfflinePlan.remove(list.copy(items = items, others = others), gone)
    }

    /**
     * Which of [songs] the server gives this login, or null when that can't be told now: only a server that answers and
     * says it doesn't have a song counts as not having it. An album is asked for first, as it answers for all its songs at
     * once; a song it doesn't list, or whose album isn't there (its id changes when it's tagged anew), is asked for itself.
     */
    suspend fun has(source: MusicSource, songs: List<Song>): Set<String>? = try {
        source.ping()
        val found = HashSet<String>()
        for ((album, inAlbum) in songs.groupBy { it.albumId }) {
            val listed = album?.let { orNull { source.album(it) } }?.songs?.mapTo(HashSet()) { it.id }.orEmpty()
            inAlbum.filterTo(HashSet()) { it.id in listed || orNull { source.song(it.id) } != null }.mapTo(found) { it.id }
        }
        found
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** What [ask] gives, or null when the server says there's no such thing for this login. */
    private suspend fun <T> orNull(ask: suspend () -> T): T? = try {
        ask()
    } catch (e: ApiException) {
        if (e.code in NOT_FOUND) null else throw e
    }

    /** Subsonic's own code, and Emby's and Jellyfin's HTTP answer. */
    private val NOT_FOUND = setOf(70, 404)
}
