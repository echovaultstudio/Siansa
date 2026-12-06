package app.siansa.playback

import app.siansa.net.BeatsApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a DJ blend is laid by Siansa Beats' fingerprints (the owner, 5 Dec): the places that sound most alike meet. */
class FingerprintBlendTest {
    // 128 BPM both: bars of 1.875 s, 8-bar phrases of 15 s. The old song's phrases start at 180 s, 195 s, … 240 s (its end).
    private val outro = BeatEnd(bpm = 128.0, beatMs = 180_000.0, barMs = 180_000.0, rhythm = 0.9f, steady = 0.9f, phraseMs = 180_000.0, phraseBars = 8)
    // The new song's phrases start at 1 s, 16 s, 31 s…
    private val intro = BeatEnd(bpm = 128.0, beatMs = 1_000.0, barMs = 1_000.0, rhythm = 0.9f, steady = 0.9f, phraseMs = 1_000.0, phraseBars = 8)
    private val end = 240_000L

    @Test fun theTwoPlacesThatSoundMostAlikePlayTogether() {
        // Most alike: the old song at 3:44 and the new one at 0:16.5, snapped to their phrases at 3:45 and 0:16.
        val plan = BeatMatch.plan(outro, intro, end, BeatMatch.maxMsFor(outro, 32), BeatMatch.MeetPoint(224_000, 16_500, 0.71))
        assertNotNull(plan)
        assertTrue(plan!!.fingerprinted)
        // The new song comes in from its first phrase, a phrase before, so 3:45 meets 0:16.
        assertEquals(210_000L, plan.startMs)
        assertEquals(1_000L, plan.incomingStartMs)
        assertEquals(30_000L, plan.overlapMs)
        assertEquals(16_000L, plan.incomingAt(225_000))
        assertTrue(plan.chosen!!, plan.chosen!!.startsWith("fingerprints:"))
        // Without the fingerprints, it's the most whole phrases that fit, as before.
        val before = BeatMatch.plan(outro, intro, end, BeatMatch.maxMsFor(outro, 32))!!
        assertFalse(before.fingerprinted)
        assertEquals(180_000L, before.startMs)
    }

    @Test fun aShortBlendBringsTheNewSongInLaterInItsIntro() {
        // 8 bars: only one phrase fits, so the new song comes in at its second phrase, 0:16, on the old one's 3:45.
        val plan = BeatMatch.plan(outro, intro, end, BeatMatch.maxMsFor(outro, 8), BeatMatch.MeetPoint(224_000, 16_500, 0.6))!!
        assertTrue(plan.fingerprinted)
        assertEquals(225_000L, plan.startMs)
        assertEquals(16_000L, plan.incomingStartMs)
        assertTrue(plan.chosen!!, "into its intro" in plan.chosen!!)
    }

    @Test fun aPlaceTooFarFromTheEndIsLaidAsBefore() {
        // 3:20 is 40 s from the end: an 8-bar blend can't reach it.
        val plan = BeatMatch.plan(outro, intro, end, BeatMatch.maxMsFor(outro, 8), BeatMatch.MeetPoint(200_000, 1_000, 0.8))!!
        assertFalse(plan.fingerprinted)
        assertEquals(BeatMatch.plan(outro, intro, end, BeatMatch.maxMsFor(outro, 8)), plan)
    }

    @Test fun withoutPhrasesThePlacesSnapToBars() {
        val noPhrases = intro.copy(phraseMs = null, phraseBars = null)
        val plan = BeatMatch.plan(outro, noPhrases, end, BeatMatch.maxMsFor(outro, 8), BeatMatch.MeetPoint(230_000, 4_000, 0.5))!!
        assertTrue(plan.fingerprinted)
        assertNull(plan.phraseBars)
        // 3:50 snaps to the old song's bar at 3:50.6 (180 s + 27 bars), 0:04 to the new song's bar at 0:04.75.
        assertEquals(4_750L, plan.incomingAt(230_625))
        // Whole bars: the blend starts on a bar of the old song.
        assertEquals(0.0, ((plan.startMs - 180_000) % 1_875).toDouble(), 1.0)
    }

    @Test fun noGridAtOneEndLeavesTheFingerprintsOut() {
        val noBars = intro.copy(barMs = null, phraseMs = null, phraseBars = null)
        val plan = BeatMatch.plan(outro, noBars, end, BeatMatch.maxMsFor(outro, 8), BeatMatch.MeetPoint(230_000, 4_000, 0.5))
        assertFalse(plan?.fingerprinted ?: false)
    }

    @Test fun meetPointsKeepWhatTheMixesWereToldOnlyWhileOn() {
        var on = true
        val points = MeetPoints(CoroutineScope(Dispatchers.Unconfined), on = { on }, ask = { _, _ -> emptyList() })
        points.remember(listOf(BeatsApi.Meet("a", "b", 0.7, 224_000, 16_500)))
        assertEquals(BeatMatch.MeetPoint(224_000, 16_500, 0.7), points.of("a", "b"))
        assertNull(points.of("b", "a"))
        on = false
        assertNull(points.of("a", "b"))
    }

    @Test fun meetPointsAskAheadForAPairOnce() {
        var asked = 0
        val points = MeetPoints(CoroutineScope(Dispatchers.Unconfined), on = { true }, ask = { from, to ->
            asked++
            listOf(BeatsApi.Meet(from.single(), to.single(), 0.5, 100_000, 2_000))
        })
        points.ahead("a", "b")
        points.ahead("a", "b")
        assertEquals(1, asked)
        assertEquals(BeatMatch.MeetPoint(100_000, 2_000, 0.5), points.of("a", "b"))
    }
}
