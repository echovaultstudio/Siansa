package app.siansa.mix

import app.siansa.playback.BeatEnd
import app.siansa.playback.TrackProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjEndsTest {
    private fun profile(introBpm: Double? = null, outroBpm: Double? = null, introDb: Double? = null, outroDb: Double? = null,
                        introKey: String? = null, outroKey: String? = null) = TrackProfile(
        trackId = "t", refLufs = null, startRamp = emptyList(), endRamp = emptyList(),
        intro = introBpm?.let { BeatEnd(it, 0.0, null, 1f, 1f, energyDb = introDb) },
        outro = outroBpm?.let { BeatEnd(it, 0.0, null, 1f, 1f, energyDb = outroDb) },
        introKey = introKey, introScale = introKey?.let { "minor" },
        outroKey = outroKey, outroScale = outroKey?.let { "minor" },
    )

    @Test
    fun theEndsComeFromTheProfileInTheSongsOctave() {
        val ends = DjEnds.of(profile(introBpm = 87.0, outroBpm = 128.0, introDb = -4.0, outroDb = -1.0, introKey = "A", outroKey = "E"), 174.0)!!
        assertEquals(174.0, ends.introTempo!!, 1e-9) // read at half time, counted as the song is
        assertEquals(128.0, ends.outroTempo!!, 1e-9)
        assertEquals(-4.0, ends.introEnergyDb!!, 1e-9)
        assertEquals(camelot("A", "minor"), ends.introKey)
        assertEquals(camelot("E", "minor"), ends.outroKey)
        assertNull(DjEnds.of(null, 120.0))
        assertNull("a profile that measured nothing of the ends", DjEnds.of(profile(), 120.0))
    }

    @Test
    fun aSongIsJoinedByItsEndAndTheNextOnesStart() {
        // A song that slows down into its outro: its end matches a slow start, though the whole songs are far apart.
        val a = DjTrack("a", tempo = 128.0, key = "A", scale = "minor", ends = DjEnds(outroTempo = 100.0, outroKey = camelot("C", "major")))
        val slowStart = DjTrack("b", tempo = 128.0, key = "D", scale = "minor", ends = DjEnds(introTempo = 100.0, introKey = camelot("C", "major")))
        val fastStart = DjTrack("c", tempo = 128.0, key = "D", scale = "minor", ends = DjEnds(introTempo = 128.0, introKey = camelot("F#", "major")))
        assertEquals(100.0, a.outTempo!!, 1e-9)
        assertEquals(128.0, DjTrack("d", tempo = 128.0).inTempo!!, 1e-9) // unmeasured: the whole song's
        assertTrue(transition(a, slowStart) > transition(a, fastStart))
    }

    @Test
    fun aFullEndingIntoAQuietStartCosts() {
        val full = DjTrack("a", ends = DjEnds(outroEnergyDb = 0.0))
        val fading = DjTrack("a", ends = DjEnds(outroEnergyDb = -8.0))
        val quiet = DjTrack("b", ends = DjEnds(introEnergyDb = -8.0))
        val loud = DjTrack("b", ends = DjEnds(introEnergyDb = 0.0))
        assertEquals(DjEnds.DROP_WEIGHT, DjEnds.drop(full, quiet), 1e-9)
        assertEquals(0.0, DjEnds.drop(fading, quiet), 1e-9)
        assertEquals(0.0, DjEnds.drop(full, loud), 1e-9)
        assertEquals(0.0, DjEnds.drop(DjTrack("x"), quiet), 1e-9)
        assertTrue(transition(full, loud) > transition(full, quiet))
    }

    @Test
    fun endsThatSoundAlikeFlowBetter() {
        val dark = listOf(3.0, 1.0, -1.0, -3.0)
        val alsoDark = listOf(2.5, 1.5, -1.5, -2.5)
        val bright = listOf(-3.0, -1.0, 1.0, 3.0)
        val a = DjTrack("a", ends = DjEnds(outroSound = dark))
        val near = DjTrack("b", ends = DjEnds(introSound = alsoDark))
        val far = DjTrack("c", ends = DjEnds(introSound = bright))
        assertTrue(DjEnds.flow(a, near) > 0.9)
        assertEquals(0.0, DjEnds.flow(a, far), 1e-9) // pointing apart counts as not alike at all
        assertEquals(0.5, DjEnds.flow(a, DjTrack("d")), 1e-9) // not measured: neither for nor against
        assertTrue(transition(a, near) > transition(a, far))
    }

    @Test
    fun theFingerprintsSayWhichStartAnEndMeetsBest() {
        // Two different songs' fingerprints are never alike in themselves: each end's are spread over the starts asked.
        val found = listOf(
            app.siansa.net.BeatsApi.Meet("a", "b", 0.31, 200_000, 4_000),
            app.siansa.net.BeatsApi.Meet("a", "c", 0.11, 201_000, 0),
            app.siansa.net.BeatsApi.Meet("a", "d", 0.21, 199_000, 2_000),
            app.siansa.net.BeatsApi.Meet("b", "a", 0.4, 180_000, 1_000),
        )
        val meets = DjEnds.meets(found)
        assertEquals(1.0, meets["a"]!!["b"]!!, 1e-9)
        assertEquals(0.0, meets["a"]!!["c"]!!, 1e-9)
        assertEquals(0.5, meets["a"]!!["d"]!!, 1e-9)
        assertEquals(0.5, meets["b"]!!["a"]!!, 1e-9) // one start asked
        // They outweigh the spectral shapes, and a song without measured ends still gets them.
        val a = DjTrack("a", tempo = 120.0, ends = DjEnds.joined(DjEnds(outroSound = listOf(1.0, -1.0)), meets["a"]))
        val b = DjTrack("b", tempo = 120.0, ends = DjEnds(introSound = listOf(-1.0, 1.0)))
        val c = DjTrack("c", tempo = 120.0, ends = DjEnds(introSound = listOf(1.0, -1.0)))
        assertTrue(transition(a, b) > transition(a, c))
        assertEquals(DjEnds.MEET_WEIGHT * 0.5, DjEnds.sound(a, b), 1e-9)
        assertEquals(mapOf("x" to 1.0), DjEnds.joined(null, mapOf("x" to 1.0))!!.meets)
        assertNull(DjEnds.joined(null, null))
    }

    @Test
    fun theProfileCarriesEachEndsKeyAndSound() {
        val p = app.siansa.playback.PluginProfiles.parse(
            """{"schema_version":1,"profiles":[{"track_id":"t","ref_lufs":-9,"start_ramp":"","end_ramp":"",
            "intro_key":"C","intro_scale":"major","outro_key":"F#","outro_scale":"minor",
            "intro_sound":[1.5,-1.5],"outro_sound":[-0.5,"x"]}]}"""
        ).single()
        assertEquals(listOf("C", "major", "F#", "minor"), listOf(p.introKey, p.introScale, p.outroKey, p.outroScale))
        assertEquals(listOf(1.5, -1.5), p.introSound)
        assertNull("a list with something that isn't a number", p.outroSound)
        assertEquals(camelot("F#", "minor"), DjEnds.of(p, null)!!.outroKey)
    }

    @Test
    fun aBlendIsInKeyWhereTheSongsMeet() {
        // Both songs in A minor, but the first ends in F# major: the blend's keys are the end's and the start's.
        val out = profile(outroKey = "F#").copy(key = "A", scale = "minor", outroScale = "major")
        val into = profile().copy(key = "A", scale = "minor")
        assertEquals(keyMatch(camelot("F#", "major"), camelot("A", "minor")), app.siansa.playback.TechniquePicker.keys(out, into)!!, 1e-9)
        assertEquals(1.0, app.siansa.playback.TechniquePicker.keys(into, into)!!, 1e-9)
    }

    @Test
    fun polishingMendsTheWeakestChangeAndKeepsTheFirstTwo() {
        // Numbers that flow by steps of one; a greedy pick from 0 leaves 9 stranded at the end.
        fun join(a: Int, b: Int) = -kotlin.math.abs(a - b).toDouble()
        val order = listOf(1, 2, 3, 4, 9, 5, 6, 7, 8)
        val polished = polishOrder(0, order, ::join)
        assertEquals(order.sorted(), polished.sorted())
        fun total(o: List<Int>) = (listOf(0) + o).zipWithNext { a, b -> join(a, b) }.sum()
        assertTrue(total(polished) > total(order))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9), polished)
    }

    @Test
    fun polishingLeavesAGoodOrderAndShortOnesAlone() {
        fun join(a: Int, b: Int) = -kotlin.math.abs(a - b).toDouble()
        assertEquals(listOf(1, 2, 3, 4, 5), polishOrder(0, listOf(1, 2, 3, 4, 5), ::join))
        assertEquals(listOf(5, 1, 9), polishOrder(0, listOf(5, 1, 9), ::join))
        // The song after the first stays next, the change heard soonest.
        assertEquals(9, polishOrder(0, listOf(9, 1, 2, 3, 4), ::join).first())
    }
}
