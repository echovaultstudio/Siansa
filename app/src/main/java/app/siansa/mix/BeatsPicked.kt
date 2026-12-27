package app.siansa.mix

import app.siansa.net.BeatsPick
import app.siansa.net.ClapHit
import kotlinx.coroutines.CancellationException

/**
 * Siansa Beats' pick for a mix called [name] (issue #2025), as songs of the music shown: [pick] asks it, [resolve]
 * finds its songs in the library. Null when the phone is to pick instead, with [say] told why (true: a problem):
 * Siansa Beats couldn't answer, it had no songs, or fewer than half the [asked] songs are in the music shown
 * ([MixRules.beatsPickIsEnough]). A cancelled ask stays cancelled.
 */
internal suspend fun <S> beatsPickedSongs(
    name: String,
    asked: Int,
    pick: suspend () -> BeatsPick.Picked,
    resolve: suspend (List<ClapHit>) -> List<S>,
    say: (problem: Boolean, words: String) -> Unit,
): Pair<List<S>, BeatsPick.Picked>? {
    val picked = try {
        pick()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        say(true, "$name: Siansa Beats couldn't pick the songs (${e.message}); picking on the phone")
        return null
    }
    val songs = if (picked.songs.isEmpty()) emptyList() else resolve(picked.songs)
    if (!MixRules.beatsPickIsEnough(songs.size, asked)) {
        say(false, "$name: Siansa Beats picked ${picked.songs.size} songs, ${songs.size} of them in the music shown; picking on the phone")
        return null
    }
    return songs to picked
}
