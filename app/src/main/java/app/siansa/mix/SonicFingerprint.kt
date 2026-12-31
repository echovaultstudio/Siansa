package app.siansa.mix

import app.siansa.net.soundReady
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.net.SoundBy
import app.siansa.net.TrackFeatures
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.File
import java.time.LocalDate

/**
 * Your sonic fingerprint (issue #216): what the music you play most sounds like, from AudioMuse's analysis of
 * the songs its sonic fingerprint picks (the songs closest to the sound of your most-played ones).
 */
@Serializable
data class FingerprintProfile(
    val date: String,
    /** AudioMuse's six moods, 0..1, in a fixed order. */
    val moods: List<Pair<String, Double>>,
    /** The strongest genres, strongest first. */
    val genres: List<String>,
    /** The typical tempo, in BPM, or null when unknown. */
    val bpm: Int?,
    /** "major" or "minor" when one clearly leads, else null. */
    val scale: String?,
    /** The songs, to play. */
    val songIds: List<String>,
    /** Who found it: Siansa Beats or AudioMuse-AI. Null for one kept from before this was. */
    val by: SoundBy? = null,
) {
    /** Whether anything of the songs' sound is known: without their analysis there are only the songs. */
    val known: Boolean get() = bpm != null || scale != null || genres.isNotEmpty() || moods.any { it.second > 0 }

    companion object {
        val MOODS = listOf("danceable", "happy", "party", "relaxed", "sad", "aggressive")

        /** The profile of [tracks]: average moods and genres, the median tempo and the leading scale. */
        fun of(date: String, tracks: List<TrackFeatures>, songIds: List<String>): FingerprintProfile {
            fun mean(values: List<Double>) = if (values.isEmpty()) 0.0 else values.sum() / values.size
            val moods = MOODS.map { m -> m to mean(tracks.mapNotNull { it.moods[m] }).coerceIn(0.0, 1.0) }
            val genres = tracks.flatMap { it.genres.entries }
                .groupBy({ it.key }, { it.value })
                .mapValues { (_, v) -> v.sum() / tracks.size.coerceAtLeast(1) }
                .entries.sortedByDescending { it.value }
                .take(5).map { it.key }
            val tempos = tracks.mapNotNull { it.tempo }.filter { it > 0 }.sorted()
            val bpm = if (tempos.isEmpty()) null else tempos[tempos.size / 2].let { kotlin.math.round(it).toInt() }
            val scales = tracks.mapNotNull { it.scale?.lowercase() }.groupingBy { it }.eachCount()
            val total = scales.values.sum()
            val scale = scales.maxByOrNull { it.value }?.takeIf { total > 0 && it.value * 3 >= total * 2 }?.key
            return FingerprintProfile(date, moods, genres, bpm, scale, songIds)
        }
    }
}

/** Today's fingerprint, made once a day and kept on the phone. */
class SonicFingerprint(private val graph: AppGraph) {
    private val file get() = File(graph.app.filesDir, Users.scoped("fingerprint.json"))

    fun saved(): FingerprintProfile? = runCatching { AppJson.decodeFromString(FingerprintProfile.serializer(), file.readText()) }.getOrNull()

    /**
     * Today's, from the phone when it's made already, or made again with [force]. When the songs' analysis can't be read,
     * an earlier one with it is given instead, else the songs alone; with [force] that's thrown, and what's kept stays.
     */
    suspend fun today(force: Boolean = false): FingerprintProfile {
        val date = LocalDate.now().toString()
        val kept = saved()
        if (!force && kept?.date == date) return kept
        val s = graph.settings.current
        if (!s.soundReady) throw MixException(graph.noSound())
        val hits = graph.audioMuse.sonicFingerprint(FINGERPRINT_SONGS, s.fingerprintUser, s.fingerprintPassword)
        if (hits.isEmpty()) throw MixException(graph.bySound("/api/sonic_fingerprint/generate") { "$it couldn't make Your Sound yet. Play some more and try again later." })
        val ids = hits.map { it.id }
        val features = try {
            graph.audioMuse.features(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Fingerprint", "No analysis for the fingerprint songs: ${e.message}")
            if (force) throw e
            emptyList()
        }
        val profile = FingerprintProfile.of(date, features, ids).copy(by = graph.soundBy("/api/sonic_fingerprint/generate"))
        // Not read, or none of the songs analysed (any more): said when made again, and an earlier one that's known isn't lost.
        if (!profile.known && force) throw MixException("The sound of these songs isn't known right now. Try again later.")
        if (!profile.known && kept?.known == true) return kept
        AppLog.i(
            "Fingerprint",
            "${ids.size} songs, ${features.size} analysed · moods ${profile.moods.joinToString { "${it.first} ${"%.2f".format(it.second)}" }} · " +
                "genres ${profile.genres.joinToString()} · ${profile.bpm ?: "?"} BPM · ${profile.scale ?: "mixed keys"}",
        )
        runCatching { file.writeText(AppJson.encodeToString(FingerprintProfile.serializer(), profile)) }
        return profile
    }

    private companion object {
        const val FINGERPRINT_SONGS = 50
    }
}
