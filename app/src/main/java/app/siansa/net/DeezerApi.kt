package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.normalizeKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/** An artist as Deezer's public catalogue knows it. */
data class DeezerArtist(
    val id: Long,
    val name: String,
    /** A real photo (500 px), or null when Deezer only has its blank placeholder. */
    val photo: String?,
    val albums: Int,
    val fans: Int,
    /** The artist's page on deezer.com. */
    val link: String?,
)

/** An album, EP or single as Deezer's public catalogue knows it (issue #1603). */
data class DeezerAlbum(
    val id: Long,
    val title: String,
    /** The day it came out, "2026-11-28", or "" when Deezer doesn't say. */
    val released: String,
    /** "album", "ep", "single" or "compile", as Deezer tells them apart. */
    val kind: String,
    val cover: String?,
    /** Its page on deezer.com. */
    val link: String?,
)

/** Thirty seconds of a song, to hear before having it (issue #1603): where the sound is, and what it is. */
data class DeezerPreview(val title: String, val url: String)

/**
 * Deezer's public API (no account or key): artist photos and similar artists for artists that aren't in
 * the library. Navidrome uses the same source for its own artist photos. Only artist names are sent.
 */
class DeezerApi(private val http: OkHttpClient) {
    /** The Deezer artist with this name, or null if Deezer has none by that name. */
    suspend fun findArtist(name: String): DeezerArtist? =
        bestMatch(name, parseArtists(get("search/artist?q=${URLEncoder.encode(name, "UTF-8")}&limit=5")))

    /** Artists Deezer lists as similar to [id], most similar first. */
    suspend fun related(id: Long, limit: Int = 20): List<DeezerArtist> = parseArtists(get("artist/$id/related?limit=$limit"))

    /** What [id] has put out, as Deezer lists it (issue #1603). */
    suspend fun albums(id: Long, limit: Int = 100): List<DeezerAlbum> = parseAlbums(get("artist/$id/albums?limit=$limit"))

    /** Thirty seconds of [id]'s most played song that has a preview, or null. */
    suspend fun artistPreview(id: Long): DeezerPreview? = parsePreviews(get("artist/$id/top?limit=5")).firstOrNull()

    /** Thirty seconds of the first song of the album [id] that has a preview, or null. */
    suspend fun albumPreview(id: Long): DeezerPreview? = parsePreviews(get("album/$id/tracks?limit=5")).firstOrNull()

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(BASE + path).build()).execute().use { response ->
            if (!response.isSuccessful) throw ApiException("Deezer answered HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
    }

    companion object {
        const val BASE = "https://api.deezer.com/"

        /** The artists in a Deezer answer (`{"data": [...]}`); throws when Deezer sent an error instead. */
        fun parseArtists(json: String): List<DeezerArtist> {
            val root = runCatching { AppJson.parseToJsonElement(json).jsonObject }.getOrNull()
                ?: throw ApiException("Deezer sent something unreadable")
            root.obj("error")?.let { throw ApiException("Deezer: ${it.str("message") ?: "error"}") }
            return root.arr("data").mapNotNull { a ->
                val id = a.long("id") ?: return@mapNotNull null
                val name = a.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                DeezerArtist(
                    id = id,
                    name = name,
                    photo = (a.str("picture_big") ?: a.str("picture_medium"))?.takeIf(::isRealPhoto),
                    albums = a.int("nb_album") ?: 0,
                    fans = a.int("nb_fan") ?: 0,
                    link = a.str("link"),
                )
            }
        }

        private fun data(json: String): List<kotlinx.serialization.json.JsonObject> {
            val root = runCatching { AppJson.parseToJsonElement(json).jsonObject }.getOrNull()
                ?: throw ApiException("Deezer sent something unreadable")
            root.obj("error")?.let { throw ApiException("Deezer: ${it.str("message") ?: "error"}") }
            return root.arr("data")
        }

        /** The albums in a Deezer answer; throws when Deezer sent an error instead. */
        fun parseAlbums(json: String): List<DeezerAlbum> = data(json).mapNotNull { a ->
            val id = a.long("id") ?: return@mapNotNull null
            val title = a.str("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DeezerAlbum(
                id = id,
                title = title,
                released = a.str("release_date")?.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) && it != "0000-00-00" }.orEmpty(),
                kind = a.str("record_type")?.lowercase().orEmpty().ifBlank { "album" },
                cover = (a.str("cover_medium") ?: a.str("cover"))?.takeIf { it.startsWith("https://") },
                link = a.str("link"),
            )
        }

        /** The songs with a preview in a Deezer answer, in its order: only sound from an https address is played. */
        fun parsePreviews(json: String): List<DeezerPreview> = data(json).mapNotNull { t ->
            val url = t.str("preview")?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            DeezerPreview(t.str("title").orEmpty(), url)
        }

        /** The artist's number in their deezer.com page's address ("https://www.deezer.com/artist/4050205"), or null. */
        fun artistIdOf(link: String?): Long? = link?.let { Regex("/artist/(\\d+)").find(it) }?.groupValues?.get(1)?.toLongOrNull()

        /** Deezer's placeholder for an artist without a photo has no image id: `.../images/artist//500x500-...`. */
        fun isRealPhoto(url: String): Boolean = url.startsWith("https://") && !url.contains("/artist//")

        /** The search result whose name is the one asked for (ignoring case and accents); null if none is. */
        fun bestMatch(name: String, found: List<DeezerArtist>): DeezerArtist? {
            val key = normalizeKey(name)
            return found.firstOrNull { normalizeKey(it.name) == key }
        }
    }
}
