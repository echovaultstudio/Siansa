package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import app.siansa.data.Lyrics
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.offline.DownloadExtras
import kotlinx.coroutines.CancellationException

/**
 * [song]'s lyrics ([DownloadExtras.lyricsOf]): a downloaded song's are on the phone, another's are asked of the server.
 * Loading again as the song changes, so the lyrics button doesn't stay lit for a song without any; null says it has none.
 */
@Composable
fun rememberLyrics(song: Song?): State<Load<Lyrics?>> = lyricsState(LocalGraph.current.downloadExtras, song)

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
internal fun lyricsState(extras: DownloadExtras, song: Song?): State<Load<Lyrics?>> = key(song?.id) {
    produceState<Load<Lyrics?>>(if (song == null) Load.Ok(null) else Load.Loading) {
        try {
            song?.let { extras.lyricsOf(it).collect { lyrics -> value = Load.Ok(lyrics) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Lyrics of ${song?.id} not loaded: ${e.message}")
            if (value !is Load.Ok) value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}
