package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Siansa Beats' API for the app, version 1 (`/api/v1/…`, its beats/openapi.json): each song's loudness, fades, key and
 * beat grid, the genres it hears and their descriptions, and the bad blends marked in Siansa Dev. Asked directly at the
 * address in Settings › Connections, with its API key (or password) as `Authorization: Bearer`.
 *
 * Its paths are the Siansa Beats (dev) plugin's with `/api/v1/` for `/plugins/siansa_beats/api/` ([fromPlugin]), so the
 * rest of the app asks the same way for either and [app.siansa.AppGraph.siansaBeats] picks: Siansa Beats when it's set
 * up, the plugin otherwise.
 *
 * Siansa Beats 0.23 reads several music servers (Navidrome, Emby, Jellyfin, several users of one) and keeps each one's
 * own ids for a song. Every request then names the server this app plays from (`?server=<id>`, [serverFor]: the one
 * of its kind, by its user and address when there are several), so the ids answered are this server's. An older
 * Siansa Beats, or one that doesn't read this server, is asked as before.
 *
 * Users shown together are logins of their own to Siansa Beats: a question about a shown user's songs names that
 * user's server ([whoseSongs]: the settings of the user the songs asked about belong to), not the one in use (a Kids album's similar albums were the main login's).
 */
class BeatsApi(
    private val http: OkHttpClient,
    private val whoseSongs: ((ids: List<String>) -> AppSettings)? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val settings: () -> AppSettings,
) {
    suspend fun get(pathAndQuery: String): JsonElement =
        send(request(forServer(pathAndQuery, songIdsIn(pathAndQuery))).get().build())

    /**
     * A GET for login [login] (a user shown with the one in use): its server named, as for that user's songs (issue
     * #1624: a shown user's own mixes). Siansa Beats' address and key are the one in use's, as for every request.
     */
    suspend fun getAs(login: AppSettings, pathAndQuery: String): JsonElement {
        // Never asked without their server where Siansa Beats has several: it answered from its default one, and a
        // shown user's mixes were made of the user in use's songs, then kept on the phone until the next ask.
        val pick = pick(login)
        val who = login.navidromeUser.ifBlank { "this login" }
        if (pick.id == null && !pick.single) {
            throw ApiException(if (pick.answered) "Siansa Beats doesn't read $who's server" else "Siansa Beats didn't say which of its servers is $who's")
        }
        // Several servers and none with this login: the nearest one (the default) is someone else's.
        if (pick.id != null && !pick.theirs) throw ApiException("None of Siansa Beats' servers has $who's login")
        return send(request(forLogin(pathAndQuery, login)).get().build())
    }

    suspend fun post(path: String, body: String): JsonElement =
        send(request(forServer(path, songIdsIn(path) + songIdsInBody(body))).post(body.toRequestBody(JSON)).build())

    /**
     * A GET with no key at all: the device asking for the key it's being given (Siansa Beats 0.97, issue #1701), which
     * is open, so no key saved earlier goes over the network with it (Gitar's review of #1702).
     */
    suspend fun getOpen(pathAndQuery: String): JsonElement {
        val s = settings()
        if (s.beatsUrl.isBlank()) throw ApiException("Siansa Beats isn't set up yet")
        return send(Request.Builder().url(s.beatsUrl.trimEnd('/') + pathAndQuery).get().build())
    }

    /**
     * A POST with [key] as the key in place of the one saved: a device saying it has the key Siansa Beats just gave it,
     * which only that key can say (Siansa Beats 0.97, issue #1701).
     */
    suspend fun postWithKey(path: String, body: String, key: String): JsonElement =
        send(request(path).header("Authorization", "Bearer $key").post(body.toRequestBody(JSON)).build())

    /**
     * A playlist's plan from Siansa Beats' AI (0.57): [brief] is what the phone's AI was asked (the moment, the guidance,
     * recent plays, the sound words the search knows); the answer is `{"title", "query", "description", "steer"}`.
     */
    suspend fun plan(brief: String): JsonObject =
        post(PLAN, kotlinx.serialization.json.buildJsonObject { put("brief", kotlinx.serialization.json.JsonPrimitive(brief)) }.toString())
            as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected plan")

    /** How the end of one song meets the start of another, by the ends' neural fingerprints (Siansa Beats 0.78). */
    data class Meet(val from: String, val to: String, val score: Double, val outMs: Long, val inMs: Long)

    /**
     * How the end of each of [from] meets the start of each of [to] (issue #1527, `POST /api/v1/meet`): only pairs whose
     * ends both have fingerprints. At most [MEET_MOST] on each side.
     */
    suspend fun meet(from: List<String>, to: List<String>): List<Meet> {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("from", kotlinx.serialization.json.JsonArray(from.take(MEET_MOST).map { kotlinx.serialization.json.JsonPrimitive(it) }))
            put("to", kotlinx.serialization.json.JsonArray(to.take(MEET_MOST).map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }
        val answer = post(MEET, body.toString()) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
        return (answer["pairs"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { e ->
            val p = e as? JsonObject ?: return@mapNotNull null
            Meet(
                p.str("from") ?: return@mapNotNull null, p.str("to") ?: return@mapNotNull null,
                p.dbl("score") ?: return@mapNotNull null,
                p.dbl("out_ms")?.toLong() ?: 0L, p.dbl("in_ms")?.toLong() ?: 0L,
            )
        }
    }

    /**
     * Which of [options] (each `{"id", "technique", "bars", "why"}`) the AI set up on Siansa Beats picks for one blend
     * (0.76, issue #1522), told [facts] about where the two songs meet; null when its answer isn't one of them.
     */
    suspend fun blendPick(options: kotlinx.serialization.json.JsonArray, facts: JsonObject): Int? {
        val body = kotlinx.serialization.json.buildJsonObject { put("options", options); put("facts", facts) }
        val answer = post(BLEND_PICK, body.toString()) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected pick")
        return answer.int("pick")
    }

    /** What this Siansa Beats can do and how far it is ([Capabilities]), for the songs of the server this app plays from. */
    suspend fun capabilities(): Capabilities {
        // What waits to know the server ([pick]) takes it from this answer, or from its failure when nothing is known yet.
        val (all, mine) = asking.withLock {
            try {
                val all = Capabilities.parse(askWhatItCanDo() as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer"))
                all to remember(all).id
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val s = settings()
                if (kept(s) == null) failed(s)
                throw e
            }
        }
        // Its numbers are the default server's: asked again for this app's server when that's another one.
        if (mine == null || mine == all.serverId) return all
        return Capabilities.parse(send(request(withServer(CAPABILITIES, mine)).get().build()) as? JsonObject ?: return all)
    }

    /**
     * The server chosen for one login (null: none to name), when it was looked for, and whether this Siansa Beats
     * takes its own server's name for similar albums and artists too ([SIMILAR_OWN]). [answered]: Siansa Beats said
     * which servers it has (false when it couldn't be asked); [single]: it has one and names none (before 0.23);
     * [theirs]: [id] is surely this login's ([isTheirs]), not only the nearest of several.
     */
    private data class Chosen(val id: String?, val at: Long, val similar: Boolean, val answered: Boolean = true, val single: Boolean = false, val theirs: Boolean = true)

    /** By login ([key]): the user in use and each user shown beside them. */
    private val chosen = java.util.concurrent.ConcurrentHashMap<String, Chosen>()

    /** Held while Siansa Beats is asked which servers it has: as the app opens many requests need that at once, and one answer does for all. */
    private val asking = Mutex()

    /** Siansa Beats couldn't be asked for login [s]: the pick from before stays (looked up again after a while), as without it a request would name no server. */
    private fun failed(s: AppSettings): Chosen =
        (chosen[key(s)]?.takeIf { it.id != null }?.copy(at = now()) ?: Chosen(null, now(), similar = false, answered = false)).also { chosen[key(s)] = it }

    /** Siansa Beats' address is the user in use's; the server is [s]'s. */
    private fun key(s: AppSettings) = listOf(settings().beatsUrl, s.sourceKind.name, s.navidromeUrl, s.navidromeUser).joinToString("|")

    private fun remember(caps: Capabilities, s: AppSettings = settings()): Chosen {
        BeatsSound.heard(caps.sound, caps.soundPaths)
        BeatsSound.traits(caps.traits)
        BeatsSound.mixes(caps.mixes)
        BeatsSound.today(caps.today)
        BeatsSound.portal(caps.portal)
        BeatsSound.onThisDay(caps.onThisDay)
        BeatsSound.plans(caps.plans)
        BeatsSound.blendPicks.value = caps.blendPicks
        BeatsSound.meets.value = caps.meet
        val id = serverFor(caps.servers, s.sourceKind, s.navidromeUrl, s.navidromeUser)
        if (chosen[key(s)]?.id != id || !chosen.containsKey(key(s))) {
            AppLog.i("Beats", if (id != null) "Siansa Beats is asked for its server \"$id\" for ${s.navidromeUser.ifBlank { "this login" }} (${caps.servers.size} there)"
            else if (caps.servers.isEmpty()) "Siansa Beats ${caps.version} has one server: asked without naming it"
            else "Siansa Beats doesn't read this ${s.sourceKind.label} server: asked for its default one")
        }
        return Chosen(id, now(), atLeast(caps.version, SIMILAR_OWN), single = caps.servers.isEmpty(),
            theirs = isTheirs(caps.servers, s.sourceKind, s.navidromeUser)).also { chosen[key(s)] = it }
    }

    /**
     * [path] with the server of the songs [about] (the server this app plays from, or a shown user's); looked up once
     * for a login, and again [AGAIN_MS] after a failure.
     */
    private suspend fun forServer(path: String, about: List<String> = emptyList()): String {
        if (!path.startsWith("/api/v1/")) return path
        // A name already there is AudioMuse-AI's own for a server ("Server name in AudioMuse-AI"): left as it is.
        val similar = path.startsWith(SIMILAR)
        if (similar && Regex("[?&]server=").containsMatchIn(path)) return path
        return forLogin(path, whoseSongs?.invoke(about) ?: settings())
    }

    /** [path] with login [s]'s server. */
    private suspend fun forLogin(path: String, s: AppSettings): String {
        if (!path.startsWith("/api/v1/")) return path
        val similar = path.startsWith(SIMILAR)
        if (similar && Regex("[?&]server=").containsMatchIn(path)) return path
        val pick = pick(s)
        // Before 0.43 Siansa Beats passed similar albums and artists on to AudioMuse-AI, whose server names are its own.
        if (pick.id == null || (similar && !pick.similar)) return path
        return withServer(path, pick.id)
    }

    /** The server chosen for login [s]: looked up once, and again [AGAIN_MS] after a failure or a pick that isn't theirs. */
    private suspend fun pick(s: AppSettings): Chosen = kept(s) ?: asking.withLock { kept(s) ?: ask(s) }

    /** The pick for login [s] while it holds: one that's surely theirs always; none, or another's, for a while, as their server may have been added to Siansa Beats since. */
    private fun kept(s: AppSettings): Chosen? = chosen[key(s)]?.takeIf { (it.id != null && it.theirs) || now() - it.at < AGAIN_MS }

    private suspend fun ask(s: AppSettings): Chosen =
        try {
            remember(Capabilities.parse(askWhatItCanDo() as? JsonObject ?: JsonObject(emptyMap())), s)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Beats", "Siansa Beats didn't say which servers it has: ${e.message}")
            failed(s)
        }

    /** Siansa Beats' id for the server of login [s] (another user's on this phone too); null when it names none. */
    suspend fun serverOf(s: AppSettings): String? = pick(s).id

    /** A backup Siansa Beats keeps (0.102): which device's, when, how big. What's in it only its password opens. */
    data class KeptBackup(val id: String, val device: String, val kind: String, val name: String, val app: String, val atSec: Long, val size: Long)

    /** [user]'s backups on Siansa Beats, the newest first. */
    suspend fun backups(user: String): List<KeptBackup> =
        parseBackups(send(request("/api/v1/backups?user=" + enc(user)).get().build()) as? JsonObject)

    /** Hands over [locked], a backup locked with the backup password ([app.siansa.data.BackupLock]): Siansa Beats takes no other. */
    suspend fun keepBackup(user: String, device: String, kind: String, name: String, appVersion: String, locked: ByteArray): KeptBackup? {
        val path = "/api/v1/backups?user=${enc(user)}&device=${enc(device)}&kind=${enc(kind)}&name=${enc(name)}&app=${enc(appVersion)}"
        val answer = send(request(path).post(locked.toRequestBody("application/octet-stream".toMediaType())).build()) as? JsonObject
        return parseBackup(answer?.get("backup") as? JsonObject)
    }

    /** One of them, as it was sent. */
    suspend fun backupFile(user: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(request("/api/v1/backups/file?user=${enc(user)}&id=${enc(id)}").get().build()).execute().use { response ->
            if (!response.isSuccessful) {
                AppLog.w("Beats", "/api/v1/backups/file failed: HTTP ${response.code}")
                throw ApiException(message(response.code, "the backup isn't there any more"), response.code)
            }
            val body = response.body ?: throw ApiException("Siansa Beats sent an empty backup")
            // Siansa Beats keeps 64 MB at most: more than that isn't a backup, and isn't read into the phone's memory.
            if (body.contentLength() > BACKUP_MOST) throw ApiException("Siansa Beats sent something too big to be a backup")
            val bytes = body.source().let { source -> if (source.request(BACKUP_MOST + 1)) null else source.readByteArray() }
                ?: throw ApiException("Siansa Beats sent something too big to be a backup")
            bytes.takeIf { it.isNotEmpty() } ?: throw ApiException("Siansa Beats sent an empty backup")
        }
    }

    private fun enc(text: String) = java.net.URLEncoder.encode(text, "UTF-8")

    private fun request(path: String): Request.Builder {
        val s = settings()
        if (s.beatsUrl.isBlank()) throw ApiException("Siansa Beats isn't set up yet")
        val builder = Request.Builder().url(s.beatsUrl.trimEnd('/') + path)
        if (s.beatsKey.isNotBlank()) builder.header("Authorization", "Bearer ${s.beatsKey}")
        return builder
    }

    /** The capabilities, asked under [asking]: stopped at once when whoever asked is called off, so the next needn't wait for an answer nobody wants. */
    private suspend fun askWhatItCanDo(): JsonElement = withContext(Dispatchers.IO) {
        val call = http.newCall(request(CAPABILITIES).get().build())
        suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { call.cancel() }
            waiting.resumeWith(runCatching { read(call) })
        }
    }

    private suspend fun send(request: Request): JsonElement = withContext(Dispatchers.IO) { read(http.newCall(request)) }

    private fun read(call: Call): JsonElement {
        val path = call.request().url.encodedPath
        return call.execute().use { response ->
            val body = response.body?.string().orEmpty()
            val element = runCatching { AppJson.parseToJsonElement(body) }.getOrNull()
            if (!response.isSuccessful) {
                val reason = (element as? JsonObject)?.str("error") ?: body.take(120).ifBlank { "no details" }
                AppLog.w("Beats", "$path failed: HTTP ${response.code}: $reason")
                throw ApiException(message(response.code, reason), response.code)
            }
            element ?: throw ApiException("Siansa Beats sent something that isn't JSON. Is the address its port (8090)?")
        }
    }

    /** What this Siansa Beats can answer now, from `GET /api/v1/capabilities`. */
    data class Capabilities(
        val version: String,
        val api: Int,
        /** Songs with a beat grid: a DJ blend needs them. */
        val beatGrids: Int,
        /** Songs measured for loudness and fades. */
        val loudness: Int,
        /** Whether it hears each song's genres (its image has the style model). */
        val genres: Boolean,
        /** AudioMuse-AI's paths it answers from the songs' sound (0.25, [BeatsSound]); empty before, or with none. */
        val sound: Set<String> = emptySet(),
        /** Siansa Beats' own path for each of them (0.44: `/api/similar_tracks` → `/api/v1/sound/similar`); empty before. */
        val soundPaths: Map<String, String> = emptyMap(),
        /** Which kind of music server these numbers are of ("navidrome", "emby", "jellyfin"). */
        val musicServer: String?,
        /** That server's id there (Siansa Beats 0.23), and every server it reads. */
        val serverId: String? = null,
        val servers: List<MusicServer> = emptyList(),
        /** Whether it gives each song's voice, moods and danceability by its trained models (0.51, `traits`). */
        val traits: Boolean = false,
        /** Whether it makes mixes from each listener's listening (0.53, `/api/v1/mixes`). */
        val mixes: Boolean = false,
        /** Whether it makes Today's mix, choosing its sound itself (1.8, `POST /api/v1/mixes/pick` without a query). */
        val today: Boolean = false,
        /** Whether it makes the Portal's Your Sound (1.3, `/api/v1/portal`). */
        val portal: Boolean = false,
        /** Whether it makes On this day's lists (1.5, `/api/v1/on-this-day`). */
        val onThisDay: Boolean = false,
        /** Whether it plans the app's playlists with its own AI (0.57, `POST /api/v1/plan`). */
        val plans: Boolean = false,
        /** Whether its AI picks among DJ blends that fit about as well (0.76, `POST /api/v1/blend-pick`). */
        val blendPicks: Boolean = false,
        /** Whether it tells where two songs' ends meet by their fingerprints (0.78, `POST /api/v1/meet`). */
        val meet: Boolean = false,
        /** Whether it keeps the apps' backups, locked with a backup password (0.102, `/api/v1/backups`). */
        val backups: Boolean = false,
    ) {
        companion object {
            fun parse(body: JsonObject): Capabilities {
                val features = body["features"] as? JsonObject
                fun feature(name: String) = features?.get(name) as? JsonObject
                return Capabilities(
                    version = body.str("version") ?: "?",
                    api = body.int("api") ?: 0,
                    beatGrids = feature("beat_grids")?.int("songs") ?: 0,
                    loudness = feature("loudness")?.int("songs") ?: 0,
                    genres = feature("genres")?.get("available")?.toString() == "true",
                    sound = (feature("sound")?.get("answers") as? kotlinx.serialization.json.JsonArray).orEmpty()
                        .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }.toSet() +
                        // It takes listens (0.29): kept with what it answers, so the switch shows without asking again.
                        setOfNotNull(BeatsListens.PATH.takeIf { feature("scrobbling")?.get("available")?.toString() == "true" }) +
                        // And skips (0.64), with the listens.
                        setOfNotNull(BeatsListens.SKIPS.takeIf { feature("scrobbling")?.get("skips")?.toString() == "true" }) +
                        // And tells of each one (1.4.6), for the phone's own history.
                        setOfNotNull(BeatsListens.SINCE.takeIf { feature("scrobbling")?.get("since")?.toString() == "true" }),
                    soundPaths = (feature("sound")?.get("paths") as? JsonObject).orEmpty()
                        .mapNotNull { (name, path) -> (path as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { name to it } }.toMap(),
                    traits = feature("traits")?.get("available")?.toString() == "true",
                    mixes = feature("mixes")?.get("available")?.toString() == "true",
                    today = feature("mixes")?.get("today")?.toString() == "true",
                    portal = feature("portal")?.get("available")?.toString() == "true",
                    onThisDay = feature("on_this_day")?.get("available")?.toString() == "true",
                    plans = feature("plans")?.get("available")?.toString() == "true",
                    blendPicks = feature("blend_picks")?.get("available")?.toString() == "true",
                    meet = feature("meet")?.get("available")?.toString() == "true",
                    backups = feature("backups")?.get("available")?.toString() == "true",
                    musicServer = (body["music_server"] as? JsonObject)?.str("kind"),
                    serverId = (body["music_server"] as? JsonObject)?.str("id"),
                    servers = (body["servers"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { o ->
                        MusicServer(
                            id = o.str("id") ?: return@mapNotNull null,
                            kind = o.str("kind") ?: return@mapNotNull null,
                            name = o.str("name").orEmpty(),
                            url = o.str("url").orEmpty(),
                            user = o.str("user").orEmpty(),
                            default = o["default"]?.toString() == "true",
                        )
                    },
                )
            }
        }
    }

    /** A music server Siansa Beats reads (0.23): its id there is what `?server=` takes. */
    data class MusicServer(val id: String, val kind: String, val name: String, val url: String, val user: String, val default: Boolean)

    companion object {
        const val CAPABILITIES = "/api/v1/capabilities"
        const val PLAN = "/api/v1/plan"
        const val BLEND_PICK = "/api/v1/blend-pick"
        const val MEET = "/api/v1/meet"
        /** Songs on each side of one meet question, as Siansa Beats allows. */
        const val MEET_MOST = 120
        private const val SIMILAR = "/api/v1/similar/"
        /** How long after Siansa Beats couldn't be asked which servers it reads before it's asked again. */
        const val AGAIN_MS = 60_000L
        /** From this version Siansa Beats finds similar albums and artists itself, among the named server's songs. */
        const val SIMILAR_OWN = "0.43.0"

        /** The biggest backup Siansa Beats keeps (its `backups.MOST`). */
        const val BACKUP_MOST = 64L * 1024 * 1024

        fun parseBackup(o: JsonObject?): KeptBackup? {
            o ?: return null
            fun long(name: String) = (o[name] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull()
            return KeptBackup(
                id = o.str("id")?.takeIf { it.isNotBlank() } ?: return null,
                device = o.str("device").orEmpty(), kind = o.str("kind") ?: "phone", name = o.str("name").orEmpty(),
                app = o.str("app").orEmpty(), atSec = long("at") ?: 0, size = long("size") ?: 0,
            )
        }

        /** The list as `GET /api/v1/backups` answers it; what can't be read is left out. */
        fun parseBackups(o: JsonObject?): List<KeptBackup> =
            (o?.get("backups") as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { parseBackup(it as? JsonObject) }

        /** Whether [version] ("0.44.1") is [wanted] or newer; an unreadable one isn't. */
        fun atLeast(version: String, wanted: String): Boolean {
            fun parts(v: String): List<Int>? = v.trim().split('.', '-').take(3).map { it.toIntOrNull() ?: return null }
            val have = parts(version) ?: return false
            val need = parts(wanted) ?: return false
            for (i in 0 until 3) {
                val a = have.getOrElse(i) { 0 }; val b = need.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            return true
        }

        /** Siansa Beats' name for a kind of server. */
        fun kindName(kind: SourceKind): String = when (kind) {
            SourceKind.EMBY -> "emby"
            SourceKind.JELLYFIN -> "jellyfin"
            else -> "navidrome"
        }

        private fun place(url: String): String = runCatching {
            val u = java.net.URI(url.trim())
            u.host.orEmpty().lowercase() + ":" + (if (u.port > 0) u.port else if (u.scheme == "https") 443 else 80)
        }.getOrDefault("")

        /**
         * Which of Siansa Beats' [servers] this app plays from: one of its [kind]; of several, the one with this [user]
         * and this address ([url]: the phone may know the server by another address than Siansa Beats does, so the
         * user counts for more), then the default one, then the first. Null when it reads none of this kind (or it's
         * an older Siansa Beats, which lists none).
         */
        fun serverFor(servers: List<MusicServer>, kind: SourceKind, url: String, user: String): String? {
            val mine = servers.filter { it.kind == kindName(kind) }
            return mine.maxByOrNull { s ->
                (if (user.isNotBlank() && s.user.equals(user.trim(), ignoreCase = true)) 4 else 0) +
                    (if (place(url).length > 1 && place(s.url) == place(url)) 2 else 0) + (if (s.default) 1 else 0)
            }?.id
        }

        /**
         * Whether the server [serverFor] picks for [user] is surely theirs: its login is theirs, or it's the only one
         * of that kind (one login of Siansa Beats' for a whole server, whoever plays from it), or the login has no
         * name to go by (an API key alone). With several and none of their name, the pick is the default: another's.
         */
        fun isTheirs(servers: List<MusicServer>, kind: SourceKind, user: String): Boolean {
            val mine = servers.filter { it.kind == kindName(kind) }
            return mine.size <= 1 || user.isBlank() || mine.any { it.user.equals(user.trim(), ignoreCase = true) }
        }

        /** [path] naming the server [id]. */
        fun withServer(path: String, id: String): String =
            path + (if ('?' in path) "&" else "?") + "server=" + java.net.URLEncoder.encode(id, "UTF-8")
        /** The API version this app speaks. */
        const val API = 1
        private const val PLUGIN = "/plugins/siansa_beats/api/"
        private val JSON = "application/json".toMediaType()

        /** The plugin's [path] (profiles, genres, genre, genre/about, bad-blends) as Siansa Beats' own. */
        fun fromPlugin(path: String): String = if (path.startsWith(PLUGIN)) "/api/v1/" + path.removePrefix(PLUGIN) else path

        /** A failed answer in plain words. */
        fun message(http: Int, reason: String): String = when (http) {
            401, 403 -> "Siansa Beats wants its API key or password: check it in Settings › Services"
            // Its own reason when it gives one ("The sound of none of those songs is known yet"): only a path it
            // doesn't have at all means it's too old. Not "0.20 or newer": a newer one can lack a newer path too
            // (the reports' numbers need 0.33, and the log said 0.20 to someone on 0.32).
            404 -> if (reason.isBlank() || reason == "no details" || reason.equals("not found", ignoreCase = true) || reason.startsWith("<")) {
                "This Siansa Beats doesn't have this yet: update it to the newest version"
            } else {
                "Siansa Beats: $reason"
            }
            else -> "Siansa Beats answered HTTP $http: $reason"
        }
    }
}
