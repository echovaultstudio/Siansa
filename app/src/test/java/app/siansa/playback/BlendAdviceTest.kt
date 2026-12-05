package app.siansa.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The AI's pick for close DJ blends (issue #1522), asked ahead of the blend, its answer kept for the pair. */
class BlendAdviceTest {
    // 128 into 127 BPM, sure of their beat, with room without bass: a long blend, a bass swap and a filter fade all fit.
    private val outro = BeatEnd(bpm = 128.0, beatMs = 300_000.0, barMs = 300_000.0, rhythm = 0.98f, steady = 0.9f, lockMs = 300_000.0, bassBars = 8, energyDb = 0.0)
    private val intro = BeatEnd(bpm = 127.5, beatMs = 1_000.0, barMs = 1_000.0, rhythm = 0.98f, steady = 0.9f, lockMs = 1_000.0, energyDb = -1.0)
    private val speed = BeatMatch.speed(outro, intro)!!

    private fun pick(advisor: BlendAdvice.Advisor?, keys: Double? = 1.0, noRoom: Boolean = false) =
        TechniquePicker.pick(outro, intro, speed, keys, noRoom = noRoom, advisor = advisor)

    @Test fun theAisPickIsTakenAmongTheWaysThatFit() {
        var offered: List<TechniqueChoice> = emptyList()
        var told: Map<String, Double?> = emptyMap()
        val choice = pick(BlendAdvice.Advisor { ways, facts -> offered = ways; told = facts; Technique.FILTER_FADE })
        assertEquals(Technique.FILTER_FADE, choice.technique)
        assertTrue(choice.why.endsWith("(picked by AI)"))
        assertTrue(offered.size >= 2)
        assertEquals(offered.map { it.technique }.distinct(), offered.map { it.technique }) // each way once
        assertEquals(128.0, told["tempo_out_bpm"]!!, 1e-9)
        assertEquals(1.0, told["keys_mix_0_to_1"]!!, 1e-9)
        assertTrue("no names", told.keys.none { "title" in it || "artist" in it })
    }

    @Test fun withoutAnAnswerOrAWayThatFitsTheFirstPlays() {
        val usual = pick(null)
        assertEquals(usual, pick(BlendAdvice.Advisor { _, _ -> null }))
        assertEquals(usual, pick(BlendAdvice.Advisor { _, _ -> Technique.ECHO_OUT })) // not one of the ways that fit
    }

    @Test fun aForcedBlendIsNeverAskedAbout() {
        var asked = false
        val choice = pick(BlendAdvice.Advisor { _, _ -> asked = true; Technique.LONG_BLEND }, noRoom = true)
        assertEquals(Technique.QUICK_SWAP, choice.technique)
        assertTrue(!asked)
    }

    @Test fun askedOnceAheadAndTheAnswerKeptForThePair() {
        var on = true
        var calls = 0
        var sent: JsonArray? = null
        val advice = BlendAdvice(CoroutineScope(Dispatchers.Unconfined), { on }) { options: JsonArray, _: JsonObject ->
            calls++
            sent = options
            1 // the second way offered
        }
        val ahead = advice.ahead("a", "b")!!
        assertNull("only once ahead for a pair", advice.ahead("a", "b"))
        val first = pick(ahead) // asks; the answer comes in at once here
        assertEquals(1, calls)
        val second = sent!![1].let { (it as JsonObject)["technique"].toString().trim('"') }
        val later = pick(advice.advisor("a", "b"))
        assertEquals(second, later.technique.label)
        assertEquals(1, calls) // kept, not asked again
        assertTrue("the answer wasn't in yet when first asked", !first.why.endsWith("(picked by AI)"))
        on = false
        assertNull(advice.ahead("c", "d"))
        assertNull(advice.advisor("a", "b"))
    }
}
