package app.siansa.mix

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.BeatsUse
import app.siansa.data.LibraryRepository
import app.siansa.data.Mix
import app.siansa.data.Selector
import app.siansa.data.Song
import app.siansa.data.daysLabel
import app.siansa.data.fittingSelector
import app.siansa.log.AppLog
import app.siansa.net.BeatsSound
import app.siansa.net.ClapHit
import app.siansa.net.Steer
import app.siansa.net.soundReady
import app.siansa.net.str
import app.siansa.net.beatsPlansReady
import app.siansa.net.plansReady
import app.siansa.net.wordsReady
import app.siansa.situation.Situation
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.jsonObject

class MixException(message: String) : Exception(message)

/**
 * Whether a song the synced library doesn't have may be fetched from Navidrome, from the libraries the last
 * sync covered: never synced (null) or every library ("*") yes; only some libraries no, because the song is
 * then most likely in a library you left out.
 */
fun mayFetchUnsynced(syncedFolders: String?): Boolean = syncedFolders == null || syncedFolders == "*"

/**
 * Builds a daily mix for a selector on the phone:
 * 1. optionally asks the AI service for a title and a sound description (small prompt, never the library),
 * 2. runs that description through AudioMuse's text-to-audio search,
 * 3. picks a varied set, skipping recent repeats, and resolves the songs in Navidrome.
 * Without AudioMuse, or when its songs aren't in the music shown, the mix comes from the library by genre (beta #25).
 */
class MixGenerator(private val graph: AppGraph) {
    private val mutex = Mutex()

    private data class Plan(
        val title: String,
        val query: String,
        val description: String,
        val ai: Boolean,
        /** Concepts the AI chose to steer the search with (issue #208). */
        val steering: List<Steer> = emptyList(),
    )

    suspend fun currentSelector(): Selector? {
        val now = LocalDateTime.now()
        // The most fitting vibe for the hour and the day (issue #348).
        return fittingSelector(graph.selectors.all(), now.hour, now.dayOfWeek.value)
    }

    /**
     * Home's "Today's mix" (beta testers #37): the one already made today, kept when the hour's vibe moves on
     * ([MixRules.todaysMix]); only the day's first is made here. ↻ makes a new one with [ensureCurrent] (force).
     */
    suspend fun ensureToday(): Mix? {
        val today = LocalDate.now().toString()
        val vibes = graph.selectors.all()
        val current = currentSelector()
        val auto = graph.settings.current.dailyMix.autoUpdate
        MixRules.todaysMixBy(auto, graph.mixes.all(), today, current?.id, vibes.map { it.id }.toSet())?.let { return it }
        // Auto update off (issue #776): the mix is made only when asked, by ↻ (ensureCurrent with force).
        if (!auto) {
            AppLog.i("Mix", "No mix made yet, and Today's mix doesn't update by itself: waiting for ↻")
            return null
        }
        AppLog.i("Mix", "No mix for this hour's vibe yet today: making one for ${current?.name ?: "no vibe"}")
        return current?.let { ensure(todaysTuning(it), force = false, todays = true) }
    }

    /** Today's mix for the selector covering this hour, built if it doesn't exist yet. */
    suspend fun ensureCurrent(force: Boolean = false): Mix? {
        val selector = currentSelector() ?: return null
        return ensure(todaysTuning(selector), force, todays = true)
    }

    /** [vibe] with Today's mix's own tuning over it (issue #776), logged when it changes anything. */
    private fun todaysTuning(vibe: Selector): Selector {
        val daily = graph.settings.current.dailyMix
        if (!daily.tuned) return vibe
        val tuned = daily.applyTo(vibe)
        AppLog.i("Mix", "Today's mix tuned over ${vibe.name}: ${tuned.length} songs, ${tuned.surprise} % surprise, " +
            "leaving out ${tuned.leaveOutTopPlayed} most played, ${tuned.repeatDays} days before a repeat")
        return tuned
    }

    /**
     * [selector]'s mix of today, made if it isn't yet or with [force]. [todays]: it's asked for as Home's Today's mix
     * (the hour's vibe's mix is that anyway, [MixRules.isTodaysMix]); its songs may then be Siansa Beats' pick.
     */
    suspend fun ensure(selector: Selector, force: Boolean, todays: Boolean = false): Mix = mutex.withLock {
        val date = LocalDate.now().toString()
        val id = "$date-${selector.id}"
        if (!force) {
            graph.mixes.get(id)?.let { return@withLock it }
        }
        // The hour's vibe's mix is Today's mix, whichever way it was asked for ("Make a mix now", a vibe's tile).
        val mix = generate(selector, date, id, todays = MixRules.isTodaysMix(todays, selector.id, currentSelector()?.id))
        graph.mixes.save(mix)
        mix
    }

    /**
     * Today's mix [index] of a home carousel (issue #253), made if it isn't yet. Songs already in the carousel's
     * other mixes today stay out and their artists weigh less, so each mix differs. The mix keeps the name set
     * in Vibes.
     */
    suspend fun ensureCarousel(carousel: app.siansa.data.Carousel, index: Int, force: Boolean = false): Mix = mutex.withLock {
        val selector = carousel.selectorFor(index)
        val date = LocalDate.now().toString()
        val id = "$date-${selector.id}"
        if (!force) graph.mixes.get(id)?.let { return@withLock it }
        val others = carousel.usable.indices.filter { it != index }
            .mapNotNull { graph.mixes.get("$date-${carousel.selectorFor(it).id}") }
        val taken = others.flatMapTo(HashSet()) { m -> m.songs.map { it.id } }
        val artists = others.flatMapTo(HashSet()) { m -> m.songs.map { it.artist.lowercase() } }
        val mix = generate(selector, date, id, exclude = taken, otherArtists = artists).copy(title = selector.name)
        AppLog.i("Mix", "Carousel \"${carousel.title}\" mix ${index + 1} \"${selector.name}\": ${mix.songs.size} songs, ${taken.size} left out for the other mixes")
        graph.mixes.save(mix)
        mix
    }

    /** A one-off sound search, used by the Search screen. */
    suspend fun soundSearch(query: String, limit: Int = 50, steering: List<Steer> = emptyList()): List<Song> {
        val hits = graph.audioMuse.textSearch(query, limit, steering)
        // By title and artist where AudioMuse's ids aren't this server's (an Emby user, beta report 810dc85c).
        return resolveHits(hits)
    }

    private suspend fun generate(
        selector: Selector,
        date: String,
        id: String,
        exclude: Set<String> = emptySet(),
        otherArtists: Set<String> = emptySet(),
        todays: Boolean = false,
    ): Mix {
        val settings = graph.settings.current
        if (!settings.navidromeReady) throw MixException("Set up your server in Settings first")

        // The moment the mix is made in, as far as the Vibes panel allows (issue #247): read once, here.
        val situation = graph.situation.read(settings.situation)
        val plan = if (selector.useAi && settings.plansReady) {
            runCatching { aiPlan(selector, situation) }
                .onFailure { AppLog.w("Mix", "AI plan rejected, using the vibe's own search: ${it.message}") }
                .getOrNull() ?: fallbackPlan(selector, situation)
        } else {
            fallbackPlan(selector, situation)
        }
        AppLog.i("Mix", "${selector.name}: \"${plan.title}\" · search \"${plan.query}\" · steer ${plan.steering.joinToString { (if (it.more) "+" else "-") + it.term }.ifEmpty { "none" }} · ai=${plan.ai}")

        // Today's mix with a Siansa Beats that picks (issue #2025): it chooses the songs for the plan's sound and the
        // moment; the vibe, its title and its line stay the phone's. When it can't, the mix is made as before.
        if (todays && graph.beatsPick.ready) pickedBySiansaBeats(selector, plan, date, id, exclude)?.let { return it }

        // Without AudioMuse, the mix is picked from the music shown by genre (beta #25).
        if (!settings.wordsReady) return fromLibrary(selector, plan, date, id, exclude, otherArtists, emptyList())

        val pool = LinkedHashMap<String, ClapHit>()
        graph.audioMuse.textSearch(plan.query, selector.length * 5, plan.steering).forEach { pool.putIfAbsent(it.id, it) }
        val base = selector.baseQuery.ifBlank { selector.guidance }
        if (pool.size < selector.length * 2 && base.isNotBlank() && base != plan.query) {
            graph.audioMuse.textSearch(base, selector.length * 4)
                .forEach { pool.putIfAbsent(it.id, it.copy(similarity = it.similarity * 0.9)) }
        }
        // Songs another mix of the same carousel has today stay out (issue #253).
        pool.keys.removeAll(exclude)
        if (pool.isEmpty()) {
            AppLog.i("Mix", "${selector.name}: ${graph.soundBy(BeatsSound.WORDS).label} found nothing; picking from the library")
            return fromLibrary(selector, plan, date, id, exclude, otherArtists, emptyList())
        }

        val dayMs = 24L * 60 * 60 * 1000
        val taste = taste()
        val recent = graph.history.playedSince(System.currentTimeMillis() - selector.repeatDays * dayMs) +
            graph.mixes.recentSongIds(selector.id, selector.repeatDays, excludeId = id)
        // Less of what you always hear (issue #236): your most played songs stay out, and part of the mix comes
        // from AudioMuse's alchemy, the vibe's sound blended away from your most played.
        val leaveOut = taste?.favouriteSongs.orEmpty().take(selector.leaveOutTopPlayed.coerceAtLeast(0)).toSet()
        val surprise = if (selector.surprise <= 0) emptyList() else runCatching {
            val anchors = pool.values.filter { it.id !in leaveOut }.take(15).shuffled().take(3).map { it.id }
            if (anchors.isEmpty()) emptyList()
            else graph.audioMuse.alchemy(anchors, avoid = leaveOut.take(5).toList(), count = selector.length * 3)
        }.onFailure { AppLog.w("Mix", "Alchemy for the surprise part failed: ${it.message}") }.getOrDefault(emptyList())
        val picker = MixPicker(
            length = selector.length,
            surprisePercent = selector.surprise,
            leaveOut = leaveOut + exclude,
            recent = recent,
            skipped = taste?.skipped.orEmpty(),
            familiar = { artist -> taste?.affinity(artist) ?: 0.0 },
            lastArtists = graph.mixes.lastArtists(selector.id, excludeId = id) + otherArtists,
        )
        val picked = picker.pick(pool.values.toList(), surprise)
        val fresh = picked.count { it.id !in recent }
        AppLog.i("Mix", "${selector.name}: ${pool.size} matches, ${surprise.size} from alchemy, left out ${leaveOut.size} most played, " +
            "picked ${picked.size} (${picked.count { s -> surprise.any { it.id == s.id } }} surprise, $fresh not heard lately)")

        val songs = resolveHits(picked)
        AppLog.i("Mix", "Resolved ${songs.size} of ${picked.size}")
        // The music shown is mostly not what AudioMuse analysed (only kids' library shown, beta #25): the rest
        // comes from the library, by genre.
        if (songs.size < selector.length / 2) {
            AppLog.i("Mix", "${selector.name}: only ${songs.size} of ${graph.soundBy(BeatsSound.WORDS).whose} songs are in the music shown; the rest from the library")
            return fromLibrary(selector, plan, date, id, exclude, otherArtists, songs)
        }
        return Mix(
            id = id,
            selectorId = selector.id,
            date = date,
            title = plan.title,
            description = plan.description,
            query = plan.query,
            songs = spreadArtists(songs),
            createdAt = System.currentTimeMillis(),
            aiNamed = plan.ai,
            scope = graph.mixScope(),
        )
    }

    /**
     * Today's mix with its songs picked by Siansa Beats ([app.siansa.net.BeatsPick]): by the listener's Mix settings
     * there and their listening from every device, in place of this phone's own pick. Null, with the reason in the
     * log, when Siansa Beats can't answer or fewer than half the songs asked for are in the music shown: the mix is
     * then made on the phone. Each ask is another pick (a new seed), so ↻ gives another mix.
     */
    private suspend fun pickedBySiansaBeats(selector: Selector, plan: Plan, date: String, id: String, exclude: Set<String>): Mix? {
        val (songs, picked) = beatsPickedSongs(
            selector.name, selector.length,
            pick = { graph.beatsPick.pick(plan.query, plan.steering, selector.length, exclude, seed = System.currentTimeMillis() / 1000) },
            resolve = { resolveHits(it) },
            say = { problem, words -> if (problem) AppLog.w("Mix", words) else AppLog.i("Mix", words) },
        ) ?: return null
        AppLog.i("Mix", "${selector.name}: picked by Siansa Beats, ${songs.size} songs (${picked.known} you know). ${picked.why}")
        return Mix(
            id = id,
            selectorId = selector.id,
            date = date,
            title = plan.title,
            description = MixRules.pickedBySiansaBeats(plan.description),
            query = plan.query,
            songs = spreadArtists(songs),
            createdAt = System.currentTimeMillis(),
            aiNamed = plan.ai,
            scope = graph.mixScope(),
        )
    }

    /**
     * A mix picked from the music shown, by genre ([LibraryMix]): without AudioMuse, or to fill one whose songs are
     * mostly not shown. [first] (AudioMuse's songs that are shown) stay at the start.
     */
    private suspend fun fromLibrary(
        selector: Selector,
        plan: Plan,
        date: String,
        id: String,
        exclude: Set<String>,
        otherArtists: Set<String>,
        first: List<Song>,
    ): Mix {
        val dayMs = 24L * 60 * 60 * 1000
        val taste = taste()
        val recent = graph.history.playedSince(System.currentTimeMillis() - selector.repeatDays * dayMs) +
            graph.mixes.recentSongIds(selector.id, selector.repeatDays, excludeId = id)
        val leaveOut = taste?.favouriteSongs.orEmpty().take(selector.leaveOutTopPlayed.coerceAtLeast(0)).toSet()
        val candidates = graph.library.randomSongs(LIBRARY_CANDIDATES)
        val text = listOf(plan.query, plan.title, selector.baseQuery, selector.guidance, selector.name).joinToString(" ")
        // Weighing a few thousand songs is real work: off the main thread, which a mix started from a page is on.
        val more = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LibraryMix.pick(
            candidates,
            vibeText = text,
            hourGenres = taste?.hourGenres.orEmpty(),
            length = selector.length - first.size,
            avoid = recent + leaveOut + taste?.skipped.orEmpty(),
            exclude = exclude + first.map { it.id },
            otherArtists = otherArtists + graph.mixes.lastArtists(selector.id, excludeId = id),
        ) }
        val vibe = LibraryMix.words(text)
        AppLog.i(
            "Mix",
            "${selector.name}: ${more.size} songs from the library (${more.count { LibraryMix.fit(it, vibe, emptySet()) == 2 }} " +
                "by the vibe's genres) of ${candidates.size} looked at, after ${first.size} found by sound",
        )
        val songs = first + more
        if (songs.isEmpty()) throw MixException("There's no music to make a mix from. Check the source filter on Home.")
        return Mix(
            id = id,
            selectorId = selector.id,
            date = date,
            title = plan.title,
            description = plan.description,
            query = plan.query,
            songs = spreadArtists(songs),
            createdAt = System.currentTimeMillis(),
            aiNamed = plan.ai,
            scope = graph.mixScope(),
        )
    }

    /**
     * The vibe's own search, without AI. With something read from the moment, its concepts nudge the search
     * (rain towards acoustic and calm, running towards energetic) and the description says why (issue #247).
     */
    private suspend fun fallbackPlan(selector: Selector, situation: Situation = Situation()): Plan {
        val nudges = if (situation.isEmpty) emptyList() else situation.nudges(runCatching { graph.audioMuse.concepts() }.getOrDefault(emptyList()))
        val label = situation.label()
        return Plan(
            title = "${selector.name} mix",
            query = selector.baseQuery.ifBlank { selector.guidance },
            description = if (label.isEmpty()) selector.guidance else "${selector.guidance} · $label",
            ai = false,
            steering = nudges,
        )
    }

    private suspend fun aiPlan(selector: Selector, situation: Situation = Situation()): Plan {
        val now = LocalDateTime.now()
        val concepts = runCatching { graph.audioMuse.concepts() }.getOrDefault(emptyList()).take(80)
        val recent = graph.history.recent(20).map { play ->
            "${play.artist} – ${play.title}" + (play.genre?.let { " ($it)" } ?: "")
        }
        val previousTitles = graph.mixes.recentTitles(8)
        val day = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

        val user = buildString {
            appendLine("Time slot: ${selector.name} (${selector.hoursLabel})")
            // The day, so titles fit it (issue #348); a vibe set for certain days says so.
            if (selector.days.isNotEmpty()) appendLine("This vibe is for: ${daysLabel(selector.days)}. Make the title fit the day.")
            appendLine("Guidance: ${selector.guidance}")
            if (selector.avoid.isNotEmpty()) appendLine("Forbidden words: ${selector.avoid.joinToString(", ")}")
            appendLine("Now: $day %02d:%02d".format(now.hour, now.minute))
            if (graph.settings.current.situation.device) appendLine("Listening on: ${describeOutput(graph.app)}")
            // Weather, movement, light, charging: what the Vibes panel allows (issue #247). Never a location.
            if (!situation.isEmpty) appendLine("Right now: ${situation.describe()}")
            if (recent.isNotEmpty()) appendLine("Recently played: ${recent.joinToString("; ")}")
            // Genres only, no favourite artists: the mix should surprise, not repeat them (issue #236).
            taste()?.let { t ->
                if (t.hourGenres.isNotEmpty()) appendLine("Genres usually played around this time: ${t.hourGenres.joinToString(", ")}")
            }
            if (previousTitles.isNotEmpty()) appendLine("Previous mix titles: ${previousTitles.joinToString("; ")}")
            if (concepts.isNotEmpty()) appendLine("Sound concepts the search understands well: ${concepts.joinToString(", ")}")
        }

        var obj = askPlan(user)
        // A title that says little or echoes an earlier one gets one more try, with the reason (issue #236).
        MixTitles.problem(obj.str("title").orEmpty(), previousTitles)?.let { why ->
            AppLog.i("Mix", "AI title \"${obj.str("title")}\" rejected: $why; asking once more")
            runCatching { askPlan(user + "\nYour title \"${obj.str("title")}\" was rejected: $why. Give a different, more specific title.") }
                .onSuccess { obj = it }
        }
        val title = obj.str("title")?.trim()?.trim('"')?.take(60).orEmpty()
        val query = obj.str("query")?.trim()?.take(300).orEmpty()
        val description = obj.str("description")?.trim()?.take(200).orEmpty()
        if (title.isEmpty() || query.length < 3) throw MixException("The AI's answer was incomplete")

        val text = "$title $query".lowercase()
        val broken = selector.avoid.map { it.trim().lowercase() }.filter { it.isNotEmpty() && text.contains(it) }
        if (broken.isNotEmpty()) throw MixException("The AI used a forbidden word: ${broken.first()}")

        return Plan(title, query, description.ifBlank { selector.guidance }, ai = true, steering = steeringOf(obj, concepts))
    }

    /**
     * A plan for [user] (the brief): from Siansa Beats' AI when it plans them (0.57), so the phone
     * needs no AI of its own; otherwise from the phone's AI. Both answer `{"title", "query", "description", "steer"}`.
     */
    private suspend fun askPlan(user: String): kotlinx.serialization.json.JsonObject {
        if (graph.settings.current.beatsPlansReady) {
            AppLog.d("Mix", "Plan asked of Siansa Beats' AI")
            return graph.beats.plan(user)
        }
        val raw = graph.ai.complete(SYSTEM_PROMPT, user)
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw MixException("The AI didn't answer with JSON")
        return AppJson.parseToJsonElement(raw.substring(start, end + 1)).jsonObject
    }

    private fun steeringOf(obj: kotlinx.serialization.json.JsonObject, concepts: List<String>): List<Steer> =
        parseSteering(obj["steer"], concepts)

    private suspend fun taste(): TasteProfile? =
        runCatching { graph.taste.profile() }.onFailure { AppLog.w("Taste", "Couldn't build the taste profile: ${it.message}") }.getOrNull()

    /** Mixes made from your listening rather than a time of day. */
    enum class Personal(val id: String, val title: String, val needsAudioMuse: Boolean) {
        SOUND("you-sound", "Your sound", true),
        REPEAT("you-repeat", "On repeat", false),
        DISCOVER("you-discover", "Discover for you", true),
        // Issue #1389: the sound of what you play most, ordered by key and tempo.
        SMOOTH("you-smooth", "Smooth run", true),
    }

    /** Today's personal mix of this kind, built if it doesn't exist yet. */
    suspend fun ensurePersonal(kind: Personal, force: Boolean = false): Mix = mutex.withLock {
        val date = LocalDate.now().toString()
        val id = "$date-${kind.id}"
        if (!force) graph.mixes.get(id)?.let { return@withLock it }
        val settings = graph.settings.current
        if (!settings.navidromeReady) throw MixException("Set up your server in Settings first")
        val taste = taste()
        val skipped = taste?.skipped.orEmpty()
        val (songs, description) = when (kind) {
            Personal.SOUND -> soundMix(skipped)
            Personal.REPEAT -> repeatMix(taste, skipped)
            Personal.DISCOVER -> discoverMix(taste, skipped)
            Personal.SMOOTH -> smoothMix(skipped)
        }
        if (songs.isEmpty()) throw MixException("Not enough listening history yet. Play some more and try again later.")
        AppLog.i("Mix", "${kind.title}: ${songs.size} songs")
        val mix = Mix(
            id = id,
            selectorId = kind.id,
            date = date,
            title = kind.title,
            description = description,
            query = "",
            songs = songs,
            createdAt = System.currentTimeMillis(),
            aiNamed = false,
            scope = graph.mixScope(),
        )
        graph.mixes.save(mix)
        mix
    }

    /**
     * Smooth run (issue #1389): the songs nearest the sound of what you play most (AudioMuse-AI), ordered so each flows
     * into the next by key and tempo ([SmoothRun]). The keys and tempos are the songs' profiles (Siansa Beats or the
     * plugin), as for blends; without them there's no run.
     */
    private suspend fun smoothMix(skipped: Set<String>): Pair<List<Song>, String> {
        val s = graph.settings.current
        if (!s.soundReady) throw MixException(graph.noSound())
        if (!graph.profiles.active) throw MixException("Smooth run needs Siansa Beats (or the Siansa plugin) for the songs' keys and tempos")
        val recent = graph.history.playedSince(System.currentTimeMillis() - 2 * DAY_MS)
        val hits = graph.audioMuse.sonicFingerprint(150, s.fingerprintUser, s.fingerprintPassword)
            .filter { it.id !in skipped && it.id !in recent }
        val songs = resolveHits(capPerArtist(hits.map { it to it.similarity }, 3, 120))
        val profiles = graph.profiles.fetch(songs.map { it.id })
        val near = hits.associate { it.id to (1.0 - it.similarity) }
        val steps = songs.map { song ->
            val p = profiles[song.id]
            SmoothRun.Step(song.id, (p?.intro ?: p?.outro)?.bpm, SmoothRun.camelot(p?.key, p?.scale), near[song.id] ?: 1.0)
        }
        val order = SmoothRun.order(steps, SMOOTH_LENGTH)
        AppLog.i("Mix", "Smooth run: ${order.size} of ${songs.size} songs in a run (${steps.count { it.bpm != null && it.key != null }} with a key and tempo)")
        if (order.size < SmoothRun.FEWEST) throw MixException("Not enough songs with a known key and tempo for a smooth run yet")
        val byId = songs.associateBy { it.id }
        return order.mapNotNull { byId[it] } to "The sound of what you play most, each song flowing into the next by key and tempo"
    }

    /** AudioMuse's sonic fingerprint: the songs closest to the sound of what you play most. */
    private suspend fun soundMix(skipped: Set<String>): Pair<List<Song>, String> {
        val s = graph.settings.current
        if (!s.soundReady) throw MixException(graph.noSound())
        val recent = graph.history.playedSince(System.currentTimeMillis() - 2 * DAY_MS)
        val hits = graph.audioMuse.sonicFingerprint(150, s.fingerprintUser, s.fingerprintPassword)
            .filter { it.id !in skipped && it.id !in recent }
        val picked = capPerArtist(hits.map { it to it.similarity * (0.85 + Random.nextDouble() * 0.15) }, 3, 40)
        // Named by who found it (it said AudioMuse-AI with Siansa Beats in use).
        return spreadArtists(resolveHits(picked)) to "The sound of what you play most, found by ${graph.soundBy("/api/sonic_fingerprint/generate").label}"
    }

    /**
     * Your most-played songs of the last 30 days (issue #495): from the server (the songs of the albums played
     * lately, with their play counts), this phone, and Koito / ListenBrainz.
     */
    private suspend fun repeatMix(taste: TasteProfile?, skipped: Set<String>): Pair<List<Song>, String> {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        val server = runCatching { graph.source.recentSongPlays(RECENT_ALBUMS) }
            .onFailure { AppLog.w("Mix", "On repeat: the server's play counts failed: ${it.message}") }
            .getOrDefault(emptyList())
        runCatching { graph.playCounts.record(server, today) }
        val before = graph.playCounts.countsOn(today - OnRepeat.WINDOW_DAYS)
        val fromServer = server.mapNotNull { p -> OnRepeat.serverScore(p, before[p.song.id], now)?.let { p.song.id to it } }.toMap()
        val fromPhone = graph.history.between(now - OnRepeat.WINDOW_DAYS * DAY_MS)
            .filter { !it.skipped }
            .groupingBy { it.id }.eachCount()
        val ids = OnRepeat.rank(fromServer, fromPhone, taste?.favouriteSongs.orEmpty(), skipped)
        AppLog.i(
            "Mix",
            "On repeat: ${fromServer.size} songs from the server (${server.count { before.containsKey(it.song.id) }} with a count from 30 days ago), " +
                "${fromPhone.size} from this phone, ${taste?.favouriteSongs?.size ?: 0} from history services",
        )
        if (ids.size < OnRepeat.MIN_SONGS) return emptyList<Song>() to ""
        val songs = resolve(ids)
        return songs to "Your most-played songs of the last 30 days"
    }

    /**
     * New to you: songs that sound like your favourites, leaning away from what you already play a lot.
     * Mood and duplicates follow AudioMuse's (or the Navidrome plugin's) own settings (issue #208).
     */
    private suspend fun discoverMix(taste: TasteProfile?, skipped: Set<String>): Pair<List<Song>, String> {
        val s = graph.settings.current
        if (!s.soundReady) throw MixException(graph.noSound())
        val heard = graph.history.playedSince()
        var seeds = taste?.favouriteSongs.orEmpty().shuffled().take(8)
        if (seeds.size < 3) {
            seeds = runCatching { graph.audioMuse.sonicFingerprint(20, s.fingerprintUser, s.fingerprintPassword) }
                .getOrDefault(emptyList()).shuffled().take(8).map { it.id }
        }
        if (seeds.isEmpty()) return emptyList<Song>() to ""
        val pool = LinkedHashMap<String, Pair<ClapHit, Double>>()
        coroutineScope {
            seeds.map { seed -> async { runCatching { graph.sonic.similar(seed, 30) }.getOrDefault(emptyList()) } }
                .awaitAll()
        }.flatten().forEach { hit ->
            if (hit.id in heard || hit.id in skipped || hit.id in seeds) return@forEach
            val familiar = taste?.affinity(hit.artist) ?: 0.0
            val score = hit.similarity * (1 - 0.6 * familiar) * (0.8 + Random.nextDouble() * 0.2)
            if ((pool[hit.id]?.second ?: -1.0) < score) pool[hit.id] = hit to score
        }
        val picked = capPerArtist(pool.values.toList(), 2, 40)
        return spreadArtists(resolveHits(picked)) to "New to you, close to the sound of your favourites"
    }

    private fun capPerArtist(scored: List<Pair<ClapHit, Double>>, perArtist: Int, size: Int): List<ClapHit> {
        val counts = HashMap<String, Int>()
        return scored.sortedByDescending { it.second }.map { it.first }.filter { hit ->
            val key = hit.artist.lowercase()
            val n = counts[key] ?: 0
            if (n >= perArtist) false else { counts[key] = n + 1; true }
        }.take(size)
    }

    /** A playlist made on the spot from a description of how the listener feels. */
    data class MoodResult(val title: String, val description: String, val query: String, val songs: List<Song>, val ai: Boolean)

    suspend fun moodPlaylist(mood: String, size: Int = 50): MoodResult {
        val text = mood.trim()
        if (text.length < 3) throw MixException("Describe your mood in a few words")
        if (!graph.settings.current.wordsReady) throw MixException(graph.noSound(BeatsSound.WORDS))
        var plan = Plan(text.replaceFirstChar { it.uppercase() }, text, "From your description", ai = false)
        if (graph.settings.current.plansReady) {
            runCatching { aiMoodPlan(text) }
                .onSuccess { plan = it }
                .onFailure { AppLog.w("Mood", "AI couldn't interpret the mood, searching the words directly: ${it.message}") }
        }
        AppLog.i("Mood", "\"$text\" → \"${plan.title}\" · search \"${plan.query}\" · ai=${plan.ai}")
        val found = searchHere(plan.query, size, plan.steering)
        if (found.hits.isEmpty()) throw MixException(graph.foundNothing(BeatsSound.WORDS, "for that mood"))
        val hits = hitsToPick(found)
        val ranked = hits
            .map { it to it.similarity * (0.85 + Random.nextDouble() * 0.15) }
            .sortedByDescending { it.second }
            .map { it.first }
        val perArtist = HashMap<String, Int>()
        val picked = ranked.filter { hit ->
            val n = perArtist[hit.artist.lowercase()] ?: 0
            if (n >= 3) false else { perArtist[hit.artist.lowercase()] = n + 1; true }
        }.take(size)
        val songs = spreadArtists(songsFor(picked, found)).ifEmpty { throw MixException(notOnThisServer(graph.soundBy(BeatsSound.WORDS))) }
        return MoodResult(plan.title, plan.description, plan.query, songs, plan.ai)
    }

    /** What a vibe on Dscvr searches for: from the AI, or the words themselves (issue #339). */
    data class VibePlan(val title: String, val description: String, val query: String, val steering: List<Steer>, val ai: Boolean)

    /**
     * The plan for a vibe described in words ([text]): the AI's title, sound search and concepts when an AI is
     * set up, otherwise the words searched as they are. With no words, the sliders make the search ([tuning]).
     */
    suspend fun vibePlan(text: String, tuning: VibeTuning): VibePlan {
        if (!graph.settings.current.wordsReady) throw MixException(graph.noSound(BeatsSound.WORDS))
        val words = text.trim()
        if (words.isEmpty()) {
            // With nothing set either, Flow plays the middle: a mix of everything (Play always plays).
            val query = sliderQuery(tuning) ?: "music"
            return VibePlan(FlowMood.title(tuning), "Made in Create a Vibe: " + FlowMood.summary(tuning), query, emptyList(), ai = false)
        }
        if (words.length < 3) throw MixException("Describe your aura in a few words")
        var plan = Plan(words.replaceFirstChar { it.uppercase() }, words, "From your description", ai = false)
        if (graph.settings.current.plansReady) {
            runCatching { aiMoodPlan(words) }
                .onSuccess { plan = it }
                .onFailure { AppLog.w("Vibe", "AI couldn't interpret the vibe, searching the words directly: ${it.message}") }
        }
        AppLog.i("Vibe", "\"$words\" → \"${plan.title}\" · search \"${plan.query}\" · ai=${plan.ai}")
        return VibePlan(plan.title, plan.description, plan.query, plan.steering, plan.ai)
    }

    /**
     * The sounds to pick from on Flow: the words the sound search understands, without its genre words (genres were listed under Sounds too; they have their own list, from the music itself). Empty when it can't say.
     */
    suspend fun soundsToPick(): List<String> = runCatching { soundsOf(graph.audioMuse.conceptCatalogue()) }
        .onFailure { AppLog.w("Vibe", "Couldn't load the sounds to pick from: ${it.message}") }
        .getOrDefault(emptyList())

    /** The ids of the songs of genre [name]: as Siansa Beats hears them, or by the songs' genre tags without it. */
    private suspend fun genreSongIds(name: String): Set<String> {
        val heard = runCatching { graph.beatsGenres.songIds(name, GENRE_SONGS) }.getOrNull().orEmpty()
        return heard.ifEmpty { graph.library.songsOfGenre(name, GENRE_SONGS).map { it.id } }.toSet()
    }

    /** Sound concepts AudioMuse's search understands, for the sound dials; empty when it can't say. */
    suspend fun soundConcepts(): List<String> = runCatching { graph.audioMuse.concepts() }
        .onFailure { AppLog.w("Vibe", "Couldn't load sound concepts: ${it.message}") }
        .getOrDefault(emptyList())

    /**
     * What a vibe's [songs] have to offer for shaping it: the sounds some of them have and others don't (from Siansa
     * Beats' genres; none without it), and where each song sits on the sound pad (its tempo and energy).
     */
    suspend fun mixOffer(songs: List<Song>): MixOffer {
        val ids = songs.map { it.id }.distinct()
        if (ids.isEmpty()) return MixOffer()
        val sounds = mixSounds(graph.beatsGenres.ofSongs(ids).orEmpty())
        val dots = runCatching { graph.audioMuse.features(ids) }
            .onFailure { AppLog.w("Vibe", "Couldn't load the songs' energy and tempo for the sound pad: ${it.message}") }
            .getOrDefault(emptyList())
            .mapNotNull { padPlace(it.tempo, it.energy, it.arousal) }
        AppLog.i("Vibe", "A mix of ${ids.size} songs offers: ${sounds.joinToString { "${it.name} (${it.songs})" }.ifEmpty { "no sounds of its own" }} · ${dots.size} on the pad")
        return MixOffer(sounds, dots)
    }

    /**
     * The songs for a vibe: AudioMuse's sound search for [query] steered by the sound dials (or the AI's
     * concepts while no dial is set), re-ranked by the energy, tempo and familiar sliders (issue #339).
     */
    suspend fun vibeSongs(words: String, aiSteering: List<Steer>, set: VibeTuning, size: Int = 50): List<Song> {
        // The traits the words ask for by name ("female vocals", "instrumental", "sad"), as if picked (Siansa Beats 0.51), unless they're picked already; and the words of the traits picked, added to the search.
        // Typed words ask for moods only while Siansa Beats gives them and they're switched on under its card.
        val tuning = if (BeatsSound.traits.value && graph.settings.current.beatsFor(BeatsUse.MOODS)) withAskedTraits(set, words) else set
        val query = withTraitWords(words, tuning)
        val dials = tuning.steering()
        // The dials start at the AI's concepts, so once any is shown they say everything; before that, the AI's.
        val steering = if (set.sounds.isNotEmpty()) dials else aiSteering
        // A genre picked comes first (on a calm search got a downtempo song,
        // as the genre only re-ordered what the search had found): the mix is drawn from that genre's songs, the ones
        // the search likes best first, and a genre picked as "less" is left out altogether.
        val more = tuning.sounds.filter { it.genre && it.value > 0 }.map { it.term }
        val less = tuning.sounds.filter { it.genre && it.value < 0 }.map { it.term }
        val wanted = if (more.isEmpty()) null else more.flatMap { genreSongIds(it) }.toSet()
        val unwanted = less.flatMap { genreSongIds(it) }.toSet()
        var found = if (wanted == null) searchHere(query, size, steering) else inLibrary(graph.audioMuse.textSearch(query, WIDE_SEARCH, steering))
        if (wanted != null || unwanted.isNotEmpty()) {
            val idHere = { hit: ClapHit -> found.here[hit.id]?.id ?: hit.id }
            val searched = hitsToPick(found)
            val missing = if (wanted == null) emptyList() else {
                val have = searched.mapTo(HashSet()) { idHere(it) }
                graph.library.songs(wanted.filter { it !in have && it !in unwanted }.shuffled().take(size * 3))
            }
            val kept = genreFirst(searched, idHere, wanted, unwanted, missing.map { ClapHit(it.id, it.title, it.artist, it.album, 0.0) }, size * 3)
            AppLog.i(
                "Vibe",
                "Genres: " + (more.map { "+$it" } + less.map { "−$it" }).joinToString(" ") + " · ${wanted?.size ?: 0} songs wanted, ${unwanted.size} left out · " +
                    "${searched.size} searched, ${kept.size} kept (${kept.count { it.similarity == 0.0 }} added from the genre)",
            )
            if (wanted != null && kept.isEmpty()) throw MixException("No songs of ${more.joinToString(" or ")} found")
            found = HereSearch(kept, found.here + missing.associateBy { it.id }, foreign = found.foreign)
        }
        if (found.hits.isEmpty()) throw MixException(graph.foundNothing(BeatsSound.WORDS, "for that vibe"))
        val hits = hitsToPick(found)
        val traitsSet = tuning.sounds.any { it.trait && it.value != 0 }
        val features = if (tuning.energy != 0 || tuning.tempo != 0 || traitsSet) {
            runCatching { graph.audioMuse.features(hits.map { it.id }).associateBy { it.id } }
                .onFailure { AppLog.w("Vibe", "Couldn't load energy and tempo, leaving them out: ${it.message}") }
                .getOrDefault(emptyMap())
        } else emptyMap()
        val familiarity = if (tuning.familiar != 0) {
            graph.history.lately().groupingBy { it.artist.lowercase() }.eachCount()
        } else emptyMap()
        // The genres picked go by each song's genres.
        val genres = if (tuning.sounds.any { it.genre && it.value != 0 }) {
            // As Siansa Beats hears them; without it (or for songs it hasn't heard) by the songs' own genre tags.
            graph.beatsGenres.ofSongs(hits.map { it.id }).orEmpty().ifEmpty {
                hits.mapNotNull { hit -> found.here[hit.id]?.let { hit.id to tagGenres(it.genre) } }.toMap().filterValues { it.isNotEmpty() }
                    .also { AppLog.i("Vibe", "Siansa Beats didn't say the songs' genres: going by the genre tags of ${it.size} songs") }
            }
        } else emptyMap()
        val ranked = rankVibe(hits, features, familiarity, tuning, genres) { Random.nextDouble() * 0.05 }
        val perArtist = HashMap<String, Int>()
        val picked = ranked.filter { hit ->
            val n = perArtist[hit.artist.lowercase()] ?: 0
            if (n >= 3) false else { perArtist[hit.artist.lowercase()] = n + 1; true }
        }.take(size)
        AppLog.i(
            "Vibe",
            "Search \"$query\" · ${tuning.summary().ifEmpty { "no sliders moved" }} · ${hits.size} found, " +
                "${features.size} with energy/tempo, ${genres.size} with genres, " +
                (if (traitsSet) "${features.values.count { it.traits.isNotEmpty() }} with traits, " else "") + "${picked.size} picked",
        )
        return spreadArtists(songsFor(picked, found)).ifEmpty { throw MixException(notOnThisServer(graph.soundBy(BeatsSound.WORDS))) }
    }

    /**
     * AudioMuse's sound search for a vibe or mood, with which of its songs are here (beta testers #41). When its
     * songs are another server's (AudioMuse reads Navidrome, the app is on Emby) and only some of that music is
     * on this one, picking first and looking them up after left 1 or 2 of 50. So when fewer than [size] are in
     * the library, AudioMuse is asked for many more ([WIDE_SEARCH]) and the vibe is picked from those that are.
     */
    private suspend fun searchHere(query: String, size: Int, steering: List<Steer>): HereSearch {
        val hits = graph.audioMuse.textSearch(query, size * 3, steering)
        if (hits.isEmpty()) return HereSearch(hits, emptyMap(), foreign = false)
        val first = inLibrary(hits)
        if (!first.foreign || first.here.size >= size || !graph.library.isSynced) return first
        val more = runCatching { graph.audioMuse.textSearch(query, WIDE_SEARCH, steering) }
            .onFailure { AppLog.w("Mix", "Couldn't ask for more songs by sound: ${it.message}") }
            .getOrDefault(emptyList())
        if (more.size <= hits.size) return first
        val wide = inLibrary(more)
        AppLog.i("Mix", "${graph.soundBy(BeatsSound.WORDS).whose} songs are another server's: ${first.here.size} of ${hits.size} here, so asked for ${more.size}: ${wide.here.size} here")
        return if (wide.here.size > first.here.size) wide else first
    }

    /** Which of [hits] are songs in the synced library, by id or by title and artist, without asking the server. */
    private suspend fun inLibrary(hits: List<ClapHit>): HereSearch {
        val byId = graph.library.songs(hits.map { it.id }).associateBy { it.id }
        val missing = hits.filter { it.id !in byId }
        val byName = matchInLibrary(missing)
        val named = graph.library.songs(byName.values.toList()).associateBy { it.id }
        val here = hits.mapNotNull { h -> (byId[h.id] ?: byName[h.id]?.let { named[it] })?.let { h.id to it } }.toMap()
        return HereSearch(hits, here, foreign = byId.isEmpty())
    }

    /** The songs for [picked]: those already found here, or looked up as before ([resolveHits]). */
    private suspend fun songsFor(picked: List<ClapHit>, found: HereSearch): List<Song> =
        if (found.foreign && found.here.isNotEmpty()) picked.mapNotNull { found.here[it.id] }.distinctBy { it.id }
        else resolveHits(picked)

    private suspend fun aiMoodPlan(mood: String): Plan {
        val now = LocalDateTime.now()
        val concepts = runCatching { graph.audioMuse.concepts() }.getOrDefault(emptyList()).take(80)
        val recent = graph.history.recent(15).map { "${it.artist} – ${it.title}" }
        val day = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        // The same moment the daily vibes use (issue #339): weather, movement, light and charging, as set there.
        val options = graph.settings.current.situation
        val situation = runCatching { graph.situation.read(options) }
            .onFailure { AppLog.w("Mood", "Couldn't read the moment: ${it.message}") }
            .getOrDefault(Situation())
        val user = buildString {
            appendLine("The listener describes their mood or wish: \"$mood\"")
            appendLine("Make a playlist that fits it. Title it from their words.")
            appendLine("Now: $day %02d:%02d".format(now.hour, now.minute))
            if (options.device) appendLine("Listening on: ${describeOutput(graph.app)}")
            if (!situation.isEmpty) appendLine("Right now: ${situation.describe()}")
            if (recent.isNotEmpty()) appendLine("Recently played: ${recent.joinToString("; ")}")
            if (concepts.isNotEmpty()) appendLine("Sound concepts the search understands well: ${concepts.joinToString(", ")}")
        }
        val obj = askPlan(user)
        val title = obj.str("title")?.trim()?.trim('"')?.take(60).orEmpty()
        val query = obj.str("query")?.trim()?.take(300).orEmpty()
        val description = obj.str("description")?.trim()?.take(200).orEmpty()
        if (title.isEmpty() || query.length < 3) throw MixException("The AI's answer was incomplete")
        return Plan(title, query, description.ifBlank { "Made from your mood" }, ai = true, steering = steeringOf(obj, concepts))
    }

    /** How many of AudioMuse's [hits] are in the synced library, by id or by title and artist (beta testers #32). */
    suspend fun libraryMatch(hits: List<ClapHit>): LibraryMatch {
        val byId = graph.library.songs(hits.map { it.id }).map { it.id }.toSet()
        val byName = matchInLibrary(hits.filter { it.id !in byId })
        return LibraryMatch(hits.size, hits.count { it.id in byId }, byName.size, graph.library.songCount())
    }

    /** Songs for AudioMuse ids, from the synced library where possible. */
    suspend fun resolveSongs(ids: List<String>): List<Song> = resolve(ids)

    /** AudioMuse's [hits] by their id → the id of the song shown with the same title and artist (issue #416). */
    private suspend fun matchInLibrary(hits: List<ClapHit>): Map<String, String> =
        if (hits.isEmpty()) emptyMap() else matchByName(hits, SongIndex.of(graph.library.songsTitled(hits.map { it.title })))

    /**
     * AudioMuse's tracks as songs of the connected server (issue #416). Its ids only fit the server it analysed;
     * when the app is on another one (AudioMuse on Navidrome, the app on Emby), a track is matched by its
     * title and artist in the synced library instead. Ids that match are used as they are.
     */
    suspend fun resolveHits(hits: List<ClapHit>): List<Song> {
        val local = graph.library.songs(hits.map { it.id }).associateBy { it.id }
        val missing = hits.filter { it.id !in local }
        val byName = matchInLibrary(missing)
        if (byName.isNotEmpty()) AppLog.i("Mix", "Matched ${byName.size} of ${missing.size} tracks by title and artist")
        val matched = graph.library.songs(byName.values.toList()).associateBy { it.id }
        val rest = missing.filter { it.id !in byName }.map { it.id }
        val fetched = if (rest.isEmpty()) emptyMap() else resolve(rest).associateBy { it.id }
        // None of AudioMuse's ids are this server's, and the phone's library didn't have them by name (not
        // synced yet, or synced only in part): the server is asked by title and artist (beta testers #40).
        val unresolved = missing.filter { it.id !in byName && it.id !in fetched }
        val onServer = if (local.isEmpty() && fetched.isEmpty() && unresolved.isNotEmpty()) searchServer(unresolved) else emptyMap()
        if (missing.isNotEmpty()) {
            AppLog.i(
                "Mix",
                "Found by sound, ${hits.size} songs: ${local.size} by id, ${byName.size} by name in the library " +
                    "(${graph.library.songCount()} songs on the phone), ${fetched.size} fetched, ${onServer.size} found on the server by name, " +
                    "${unresolved.size - onServer.size} not found",
            )
        }
        return hits.mapNotNull { hit ->
            local[hit.id] ?: byName[hit.id]?.let { matched[it] } ?: fetched[hit.id] ?: onServer[hit.id]
        }.distinctBy { it.id }
    }

    /**
     * AudioMuse's [hits] looked up on the server by title and artist (beta testers #40): a search for each title,
     * the song by the same artist kept. At most [SERVER_SEARCH_MAX], a few at a time, and only what the libraries
     * you sync show. By AudioMuse's id.
     */
    private suspend fun searchServer(hits: List<ClapHit>): Map<String, Song> = coroutineScope {
        val permits = Semaphore(4)
        val found = hits.take(SERVER_SEARCH_MAX).map { hit ->
            async {
                permits.withPermit {
                    val results = runCatching { graph.source.search(hit.title).songs }
                        .onFailure { AppLog.d("Mix", "Search for \"${hit.title}\" failed: ${it.message}") }
                        .getOrDefault(emptyList())
                    serverMatch(hit, results)?.let { hit.id to it }
                }
            }
        }.awaitAll().filterNotNull()
        val kept = graph.library.keepSyncedSongs(found.map { it.second }, "Found by sound").map { it.id }.toSet()
        found.filter { it.second.id in kept }.toMap()
    }

    /**
     * Songs from the synced library where possible, otherwise fetched from Navidrome. AudioMuse knows every
     * library on the server, so when only some libraries are synced, songs outside them are left out.
     */
    private suspend fun resolve(ids: List<String>): List<Song> {
        val local = graph.library.songs(ids).associateBy { it.id }
        val fetchMissing = mayFetchUnsynced(graph.library.meta(LibraryRepository.META_FOLDERS))
        if (!fetchMissing) {
            val skipped = ids.distinct().count { it !in local }
            if (skipped > 0) AppLog.i("Mix", "Left out $skipped songs that aren't in the libraries you sync")
        }
        val missing = ids.filter { it !in local }
        val fetched = if (fetchMissing && missing.isNotEmpty()) {
            val result = fetchUnlessForeign(missing) { id -> runCatching { graph.source.song(id) }.getOrNull() }
            if (result.foreign) {
                AppLog.w(
                    "Mix",
                    "The server knows none of the songs found by sound (${missing.size} asked about): whoever found them may have " +
                        "analysed another server; not asking for the rest",
                )
            }
            result.songs.associateBy { it.id }
        } else emptyMap()
        return ids.mapNotNull { local[it] ?: fetched[it] }.distinctBy { it.id }
    }

    private fun spreadArtists(songs: List<Song>): List<Song> = app.siansa.mix.spreadArtists(songs)

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        /** AudioMuse's songs looked up on the server by name at most, for one mix or vibe (beta testers #40). */
        const val SERVER_SEARCH_MAX = 60
        /** AudioMuse's songs asked for when its songs are another server's and few are here (beta testers #41). */
        const val WIDE_SEARCH = 800
        /** The most songs of a genre a vibe is drawn from. */
        const val GENRE_SONGS = 2_000
        /** Albums played lately whose songs On repeat looks at (issue #495). */
        const val RECENT_ALBUMS = 40
        /** The phone's Smooth run: up to this many songs, shorter rather than a jolt. */
        const val SMOOTH_LENGTH = 40
        /** Songs of the music shown looked at for a mix from the library. */
        const val LIBRARY_CANDIDATES = 3000
        val SYSTEM_PROMPT = """
            You plan one playlist for a personal music player. A text-to-audio search model (CLAP) will find tracks
            in the listener's own library from your search text, so describe how the music should SOUND.
            Reply with only a JSON object: {"title": string, "query": string, "description": string, "steer": [...]}.
            - title: 2 to 5 words, specific and a little unexpected: a concrete image, place or moment, like
              "Neon puddles after midnight" or "Coffee before the storm". Never generic words such as unwind, chill,
              vibes, beats, mellow, relax, groove, journey or playlist. No emoji.
            - query: 6 to 16 words for the audio search: genres, mood, energy, tempo, instruments, vocals.
              No artist or song names. Prefer the listed sound concepts where they fit.
            - description: one short friendly sentence for the listener.
            - steer: optional, up to 3 of the listed sound concepts to push the search towards or away from, as
              {"term": concept, "direction": "more" or "less"}. Only concepts from the list; leave it empty if none fit.
            Follow the time slot's guidance strictly and never use any forbidden word in the title or query.
            Use the listening device as context (a car's Bluetooth suggests driving), and "Right now" when given:
            the weather, whether the listener is moving, the light and the phone's state should shape the sound
            (rain and dark rooms softer, sun and running brighter) and may inspire the title.
            Fit the time slot, but surprise the listener: don't just describe what they played recently, take the
            sound somewhere a little new each day. Never repeat or echo a previous mix title.
        """.trimIndent()

        fun describeOutput(context: Context): String {
            val audio = context.getSystemService(AudioManager::class.java) ?: return "unknown"
            val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.let {
                return "Bluetooth audio device \"${it.productName}\""
            }
            val wired = setOf(
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
            )
            if (outputs.any { it.type in wired }) return "wired headphones"
            return "phone speaker"
        }
    }
}

/**
 * The AI's "steer" list as concepts to steer the search with: only terms AudioMuse listed (so the search never
 * refuses one), at most 3, each once (issue #208).
 */
fun parseSteering(element: kotlinx.serialization.json.JsonElement?, concepts: List<String>): List<Steer> {
    val known = concepts.associateBy { it.lowercase() }
    val list = element as? kotlinx.serialization.json.JsonArray ?: return emptyList()
    return list.mapNotNull { e ->
        val o = e as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val term = o.str("term")?.trim()?.lowercase()?.let { known[it] } ?: return@mapNotNull null
        Steer(term, o.str("direction")?.lowercase() != "less")
    }.distinctBy { it.term }.take(3)
}

/**
 * What a vibe or mood playlist says when none of the songs found by sound could be found on this server, instead of an
 * empty list (beta testers #40): whoever found them ([by]) knows them from another server; AudioMuse-AI's test in
 * Settings says which case it is.
 */
fun notOnThisServer(by: app.siansa.net.SoundBy): String = when (by) {
    // Only AudioMuse-AI's test matches its songs with this server's.
    app.siansa.net.SoundBy.AUDIOMUSE -> "None of the songs AudioMuse-AI found are on this server. Test AudioMuse-AI in Settings › Services to see why."
    app.siansa.net.SoundBy.BEATS -> "None of the songs Siansa Beats found are on this server: it may read another music server than this one."
    app.siansa.net.SoundBy.NOBODY -> "None of the songs found by sound are on this server."
}

/**
 * A sound search's [hits], and which of them are songs here ([here], by AudioMuse's id); [foreign] when none of
 * its ids is this server's, so AudioMuse reads another server (beta testers #41).
 */
internal data class HereSearch(val hits: List<ClapHit>, val here: Map<String, Song>, val foreign: Boolean)

/**
 * The songs a vibe is picked from (beta testers #41): with another server's songs, only those that are here, so
 * none of the 50 picks is lost; otherwise all, as before (songs outside the synced libraries are fetched then).
 */
internal fun hitsToPick(found: HereSearch): List<ClapHit> =
    if (found.foreign && found.here.isNotEmpty()) found.hits.filter { it.id in found.here } else found.hits

/**
 * The songs a vibe with genres picked is drawn from: of [hits] (the search's, best first; [idOf] is each one's id in
 * the library) only those in [wanted] (the genres picked as "more"; null when none is) and none in [unwanted] (the
 * genres picked as "less"), then, while there are fewer than [most], songs of the wanted genres the search didn't
 * find ([fill]).
 */
internal fun genreFirst(hits: List<ClapHit>, idOf: (ClapHit) -> String, wanted: Set<String>?, unwanted: Set<String>, fill: List<ClapHit>, most: Int): List<ClapHit> {
    val kept = hits.filter { hit -> idOf(hit).let { it !in unwanted && (wanted == null || it in wanted) } }
    if (wanted == null) return kept
    if (kept.size >= most) return kept.take(most)
    val have = kept.mapTo(HashSet()) { idOf(it) }
    return kept + fill.filter { it.id in wanted && it.id !in unwanted && have.add(it.id) }.take(most - kept.size)
}

/** The sounds in AudioMuse's [catalogue] without its genre words, each group's best-understood first. */
internal fun soundsOf(catalogue: app.siansa.net.ConceptCatalogue): List<String> =
    catalogue.categories.filterNot { it.id.contains("genre", ignoreCase = true) }.flatMap { it.terms }.distinctBy { it.lowercase() }

/** The song in a server search's [results] with [hit]'s title and artist (beta testers #40), or null. */
internal fun serverMatch(hit: ClapHit, results: List<Song>): Song? {
    val id = SongIndex(results.map { SongIndex.Entry(it.id, it.title, it.artist) }).find(hit.artist, hit.title) ?: return null
    return results.firstOrNull { it.id == id }
}

/** AudioMuse's tracks by their id → the id of the song with the same title and artist in the library (issue #416). */
internal fun matchByName(hits: List<ClapHit>, index: SongIndex): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (hit in hits) index.find(hit.artist, hit.title)?.let { out[hit.id] = it }
    return out
}

/** Keeps the same artist from playing twice in a row where possible. */
fun spreadArtists(songs: List<Song>): List<Song> {
    val left = songs.toMutableList()
    val out = ArrayList<Song>(songs.size)
    while (left.isNotEmpty()) {
        val last = out.lastOrNull()?.artist
        val index = left.indexOfFirst { it.artist != last }.takeIf { it >= 0 } ?: 0
        out += left.removeAt(index)
    }
    return out
}
