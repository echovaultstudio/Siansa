package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Who answers about how songs sound is named as it is (issue #2020): Siansa Beats when it's set up and has the answer,
 * AudioMuse-AI otherwise when it's set up, and nobody, with the reason, when neither can.
 */
class SoundByTest {
    private val both = AppSettings(audioMuseUrl = "http://am.local:8000", audioMuseToken = "t", beatsUrl = "http://beats.local:8090")
    private val beatsOnly = AppSettings(beatsUrl = "http://beats.local:8090")
    private val audioMuseOnly = AppSettings(audioMuseUrl = "http://am.local:8000", audioMuseToken = "t")
    private val neither = AppSettings()
    private val audioMuseOff = audioMuseOnly.copy(servicesOff = setOf(app.siansa.data.Service.AUDIOMUSE.id))
    private val beatsOff = beatsOnly.copy(servicesOff = setOf(app.siansa.data.Service.BEATS.id))
    private val words = BeatsSound.WORDS

    /** What AudioMuse-AI's stand-in answers: a status and a body. */
    private var audioMuseAnswers = 200 to """{"results":[]}"""
    private val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val (code, body) = audioMuseAnswers
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }).build()

    /** What Siansa Beats' stand-in answers, or with null fails. */
    private var beatsAnswers: String? = """{"results":[]}"""
    private fun api(settings: AppSettings) = AudioMuseApi(
        http,
        beats = { _, _ ->
            val answer: JsonElement = AppJson.parseToJsonElement(beatsAnswers ?: throw ApiException("Siansa Beats isn't answering at beats.local", 503))
            answer
        },
    ) { settings }

    private fun saidBy(ask: suspend () -> Unit): String = runBlocking {
        try { ask(); fail("it answered"); "" } catch (e: ApiException) { e.message.orEmpty() }
    }

    @After fun forget() = BeatsSound.heard(emptySet())

    @Test fun siansaBeatsIsNamedWhenItAnswers() {
        BeatsSound.heard(setOf(words, "/api/alchemy"))
        assertEquals(SoundBy.BEATS, SoundBy.of(both, words))
        assertEquals(SoundBy.BEATS, SoundBy.of(beatsOnly, words))
        assertEquals(SoundBy.BEATS, SoundBy.of(both))
        assertEquals("Siansa Beats found nothing for that mood", SoundBy.said(both, SoundBy.of(both, words), words) { "$it found nothing for that mood" })
        assertEquals("Siansa Beats'", SoundBy.BEATS.whose)
        // What it doesn't answer is still AudioMuse-AI's, when that's set up.
        assertEquals(SoundBy.AUDIOMUSE, SoundBy.of(both, "/api/find_path"))
        // An answer that isn't what was asked for is Siansa Beats' too.
        beatsAnswers = "[]"
        assertEquals("Siansa Beats sent an unexpected answer", saidBy { api(both).textSearch("rain", 5) })
        assertEquals("Siansa Beats sent an unexpected answer", saidBy { api(both).alchemy(listOf("a")) })
    }

    @Test fun audioMuseIsNamedWhenItAnswers() {
        assertEquals(SoundBy.AUDIOMUSE, SoundBy.of(audioMuseOnly, words))
        assertEquals(SoundBy.AUDIOMUSE, SoundBy.of(audioMuseOnly))
        // Siansa Beats is set up but hasn't the songs' sound: AudioMuse-AI answers.
        assertEquals(SoundBy.AUDIOMUSE, SoundBy.of(both, words))
        assertEquals("AudioMuse-AI found nothing for that mood", SoundBy.said(audioMuseOnly, SoundBy.AUDIOMUSE, words) { "$it found nothing for that mood" })
        audioMuseAnswers = 200 to "[]"
        assertEquals("AudioMuse-AI sent an unexpected answer", saidBy { api(audioMuseOnly).textSearch("rain", 5) })
    }

    /** What's said of an answer names the one that gave it, also when Siansa Beats failed and AudioMuse-AI stood in. */
    @Test fun theOneThatAnsweredIsRemembered() {
        BeatsSound.heard(setOf(words))
        val api = api(both)
        assertEquals("before anything is asked, the one that would be", SoundBy.BEATS, api.answeredBy(words))
        runBlocking { api.textSearch("rain", 5) }
        assertEquals(SoundBy.BEATS, api.answeredBy(words))
        beatsAnswers = null
        runBlocking { api.textSearch("rain", 5) }
        assertEquals("Siansa Beats failed and AudioMuse-AI answered", SoundBy.AUDIOMUSE, api.answeredBy(words))
        // A client that hasn't asked yet names the one that would be.
        assertEquals(SoundBy.BEATS, api(both).answeredBy(words))
        // The one that answered isn't named once it's gone: AudioMuse-AI switched off since, or its address removed.
        val settings = arrayOf(both)
        val changing = AudioMuseApi(http, beats = { _, _ -> throw ApiException("Siansa Beats isn't answering at beats.local", 503) }) { settings[0] }
        runBlocking { changing.textSearch("rain", 5) }
        assertEquals(SoundBy.AUDIOMUSE, changing.answeredBy(words))
        settings[0] = both.copy(servicesOff = setOf(app.siansa.data.Service.AUDIOMUSE.id))
        assertEquals(SoundBy.BEATS, changing.answeredBy(words))
        settings[0] = beatsOnly
        assertEquals(SoundBy.BEATS, changing.answeredBy(words))
    }

    @Test fun nobodyIsSaidPlainlyWithWhy() {
        val soundUseOff = setOf(app.siansa.data.BeatsUse.SOUND)
        val audioMuseIsOff = setOf(app.siansa.data.Service.AUDIOMUSE.id)
        assertEquals(SoundBy.NOBODY, SoundBy.of(neither, words))
        assertEquals(SoundBy.NOBODY, SoundBy.of(beatsOnly, words))  // set up, but without the songs' sound
        assertEquals(SoundBy.NOBODY, SoundBy.of(audioMuseOff, words))
        assertEquals("Neither Siansa Beats nor AudioMuse-AI is set up (Settings › Services)", SoundBy.nobody(neither, words))
        // While Siansa Beats is on it's the one meant, and AudioMuse-AI isn't listed in Settings › Services: only
        // its reason is said, and nobody is told to set up what they have.
        assertEquals("Siansa Beats doesn't have the songs' sound yet", SoundBy.nobody(beatsOnly, words))
        assertEquals("Siansa Beats doesn't have the songs' sound yet", SoundBy.nobody(beatsOnly))
        assertEquals("Siansa Beats doesn't have the songs' sound yet", SoundBy.nobody(both.copy(servicesOff = audioMuseIsOff), words))
        // Without the sound, its switch for it can't be turned on: the sound is what's said.
        assertEquals("Siansa Beats doesn't have the songs' sound yet", SoundBy.nobody(beatsOnly.copy(beatsOff = soundUseOff), words))
        // It has the sound, but not this answer: the search by words by its version, anything else as newer.
        BeatsSound.heard(setOf("/api/alchemy"))
        assertEquals("Siansa Beats doesn't search by words yet (that needs 0.26 or newer)", SoundBy.nobody(beatsOnly, words))
        assertEquals("Siansa Beats doesn't answer this yet (it needs a newer version)", SoundBy.nobody(beatsOnly, "/api/find_path"))
        // Its use for sound switched off, by the switch's own name and where it is.
        assertEquals(
            "Similar music and sound search is switched off for Siansa Beats (Settings › Services › Siansa Beats)",
            SoundBy.nobody(both.copy(beatsOff = soundUseOff, servicesOff = audioMuseIsOff), words),
        )
        BeatsSound.heard(emptySet())
        // Siansa Beats off or not set up: both are listed in Settings › Services, and both are said.
        assertEquals("AudioMuse-AI is switched off, and Siansa Beats isn't set up (Settings › Services)", SoundBy.nobody(audioMuseOff, words))
        assertEquals("Siansa Beats is switched off, and AudioMuse-AI isn't set up (Settings › Services)", SoundBy.nobody(beatsOff, words))
        assertEquals(
            "Siansa Beats and AudioMuse-AI are both switched off (Settings › Services)",
            SoundBy.nobody(both.copy(servicesOff = audioMuseIsOff + app.siansa.data.Service.BEATS.id), words),
        )
        // A sentence about nobody says why, and never "No sound service found…".
        assertEquals(SoundBy.nobody(neither, words), SoundBy.said(neither, SoundBy.NOBODY, words) { "$it found nothing for that mood" })
        // And the same when it's asked anyway: not "AudioMuse-AI isn't set up yet" for someone who has Siansa Beats.
        assertEquals(SoundBy.nobody(neither, words), saidBy { api(neither).textSearch("rain", 5) })
        assertEquals(SoundBy.nobody(beatsOnly, words), saidBy { api(beatsOnly).textSearch("rain", 5) })
        assertEquals(SoundBy.nobody(beatsOnly, "/api/sonic_fingerprint/generate"), saidBy { api(beatsOnly).sonicFingerprint(10, "", "") })
        // A switched-off AudioMuse-AI isn't asked: the words and what's done agree.
        assertEquals(SoundBy.nobody(audioMuseOff, words), saidBy { api(audioMuseOff).textSearch("rain", 5) })
        assertEquals(SoundBy.nobody(audioMuseOff, "/api/sonic_fingerprint/generate"), saidBy { api(audioMuseOff).sonicFingerprint(10, "", "") })
    }

    /** What only Siansa Beats may answer (a DJ mix's tempos) says why it can't, as it is. */
    @Test fun whatOnlySiansaBeatsAnswersSaysWhyItCant() {
        val soundUseOff = setOf(app.siansa.data.BeatsUse.SOUND)
        assertEquals("Siansa Beats isn't set up", SoundBy.beatsWhy(neither))
        assertEquals(null, SoundBy.beatsWhy(neither, setUp = false))
        assertEquals("Siansa Beats isn't set up", saidBy { api(audioMuseOnly).features(listOf("a"), beatsOnly = true) })
        assertEquals("Siansa Beats is switched off", saidBy { api(beatsOff).features(listOf("a"), beatsOnly = true) })
        assertEquals("Siansa Beats doesn't have the songs' sound yet", saidBy { api(beatsOnly).features(listOf("a"), beatsOnly = true) })
        // It has the sound: the switch that's off, or an answer it's too old for.
        BeatsSound.heard(setOf("/api/alchemy"))
        assertEquals(
            "Similar music and sound search is switched off for Siansa Beats (Settings › Services › Siansa Beats)",
            saidBy { api(beatsOnly.copy(beatsOff = soundUseOff)).features(listOf("a"), beatsOnly = true) },
        )
        assertEquals("Siansa Beats doesn't answer this yet (it needs a newer version)", saidBy { api(beatsOnly).features(listOf("a"), beatsOnly = true) })
    }

    /**
     * AudioMuse-AI's own Test asks with a client that has no Siansa Beats: it tests a switched-off AudioMuse-AI all
     * the same (the page may be testing it before it's switched on), and with no address keeps AudioMuse-AI's own words.
     */
    @Test fun audioMusesOwnTestIsStillItsOwn() {
        fun own(settings: AppSettings) = AudioMuseApi(http) { settings }
        assertEquals(emptyList<ClapHit>(), runBlocking { own(audioMuseOff).textSearch("rain", 5) })
        assertEquals("AudioMuse-AI isn't set up yet", saidBy { own(neither).textSearch("rain", 5) })
        assertEquals("AudioMuse-AI isn't set up yet", saidBy { own(beatsOnly).textSearch("rain", 5) })
        assertEquals("AudioMuse-AI isn't set up yet", saidBy { own(beatsOnly).sonicFingerprint(10, "", "") })
    }

    @Test fun bothAskedAndBothFailedSaysBoth() {
        BeatsSound.heard(setOf(words, "/api/sonic_fingerprint/generate"))
        beatsAnswers = null
        audioMuseAnswers = 500 to """{"error":"its index is broken"}"""
        val said = saidBy { api(both).textSearch("rain", 5) }
        // Each one's reason, its name said once.
        assertTrue(said, said.startsWith("Siansa Beats and AudioMuse-AI both failed. Siansa Beats isn't answering at beats.local. AudioMuse-AI"))
        // Your sound asks AudioMuse-AI in a request of its own: the same words there.
        assertTrue(saidBy { api(both).sonicFingerprint(10, "", "") }.startsWith("Siansa Beats and AudioMuse-AI both failed."))
        assertEquals("Siansa Beats and AudioMuse-AI both failed. Siansa Beats: timeout. AudioMuse-AI: no answer.", SoundBy.neitherAnswered("timeout.", null))
        // A reason that ends as a question keeps its ending: no "?.".
        assertEquals(
            "Siansa Beats and AudioMuse-AI both failed. Siansa Beats: is the address its port (8090)? AudioMuse-AI sent something that isn't JSON. Is the address its API port?",
            SoundBy.neitherAnswered("is the address its port (8090)?", "AudioMuse-AI sent something that isn't JSON. Is the address its API port?"),
        )
        // A reason that names its service a word or two in ("This Siansa Beats …") isn't named again.
        assertEquals(
            "Siansa Beats and AudioMuse-AI both failed. This Siansa Beats doesn't have this yet: update it to the newest version. AudioMuse-AI answered HTTP 500: broken.",
            SoundBy.neitherAnswered("This Siansa Beats doesn't have this yet: update it to the newest version.", "AudioMuse-AI answered HTTP 500: broken"),
        )
        // Siansa Beats alone failing, with AudioMuse-AI answering, isn't said: the answer is AudioMuse-AI's.
        audioMuseAnswers = 200 to """{"results":[]}"""
        assertEquals(emptyList<ClapHit>(), runBlocking { api(both).textSearch("rain", 5) })
        // Without AudioMuse-AI, Siansa Beats' own reason is the answer.
        assertEquals("Siansa Beats isn't answering at beats.local", saidBy { api(beatsOnly).textSearch("rain", 5) })
    }

    /** No connection to either is still "no connection" to what catches it, with both named in its words. */
    @Test fun aLostConnectionToBothKeepsItsKind() {
        BeatsSound.heard(setOf(words))
        beatsAnswers = null
        val offline = AudioMuseApi(
            OkHttpClient.Builder().addInterceptor(Interceptor { throw java.io.IOException("Unable to resolve host am.local") }).build(),
            beats = { _, _ -> throw java.io.IOException("Unable to resolve host beats.local") },
        ) { both }
        try {
            runBlocking { offline.textSearch("rain", 5) }
            fail("it answered")
        } catch (e: java.io.IOException) {
            assertEquals("Siansa Beats and AudioMuse-AI both failed. Siansa Beats: Unable to resolve host beats.local. AudioMuse-AI: Unable to resolve host am.local.", e.message)
        }
    }
}
