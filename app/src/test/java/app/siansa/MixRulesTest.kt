package app.siansa

import app.siansa.data.Mix
import app.siansa.mix.MixGenerator
import app.siansa.mix.MixRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Daily mixes stay as they were made, and AI mixes need AudioMuse (issue #486). */
class MixRulesTest {
    private fun mix(id: String, selector: String, date: String, scope: String = "") =
        Mix(id, selector, date, "t", "d", "q", emptyList(), 0L, false, scope)

    @Test fun mixesMadeForOtherMusicStillCountAsToday() {
        val today = "2026-10-25"
        val mixes = listOf(
            mix("a", "evening", today, scope = ""),
            // Made while kids' music was shown too: still today's mix, not made again.
            mix("b", "you-sound", today, scope = "own=true;users=4;libs="),
            mix("c", "morning", today),
            mix("d", "evening", "2026-10-24"),
        )
        val shown = MixRules.todays(mixes, today, personalIds = setOf("you-sound"), applicableIds = setOf("evening"))
        assertEquals(listOf("a", "b"), shown.map { it.id })
    }

    @Test fun withoutAudioMuseOnlyMixesFromYourPlaysShow() {
        assertFalse(MixRules.showsAiMixes(audioMuseReady = false))
        assertTrue(MixRules.showsAiMixes(audioMuseReady = true))
        val withoutAudioMuse = MixGenerator.Personal.entries.filter { MixRules.showsPersonal(it, false) }
        assertTrue(withoutAudioMuse.none { it.needsAudioMuse })
        assertTrue(MixGenerator.Personal.REPEAT in withoutAudioMuse)
        assertEquals(MixGenerator.Personal.entries, MixGenerator.Personal.entries.filter { MixRules.showsPersonal(it, true) })
    }

    private fun made(id: String, selector: String, date: String, at: Long) = Mix(id, selector, date, "t", "d", "q", emptyList(), at, false)

    @Test fun todaysMixStaysWhenTheHoursVibeMovesOn() {
        val today = "2026-10-26"
        val vibes = setOf("morning", "daytime", "evening")
        val morning = made("m", "morning", today, at = 1)
        // 11:49: the vibe is now Daytime, but this morning's mix is the one you have (beta testers #37).
        assertEquals(morning, MixRules.todaysMix(listOf(morning), today, currentId = "daytime", vibeIds = vibes))
        // Once Daytime's is made (you tapped ↻), that's it.
        val daytime = made("d", "daytime", today, at = 2)
        assertEquals(daytime, MixRules.todaysMix(listOf(morning, daytime), today, "daytime", vibes))
        // The vibe for the hour first, even if another was made later (a vibe tile you tapped).
        assertEquals(daytime, MixRules.todaysMix(listOf(daytime, made("e", "evening", today, at = 3)), today, "daytime", vibes))
        // Yesterday's, carousel and personal mixes don't count: the day's first is made.
        val others = listOf(made("y", "morning", "2026-10-25", 1), made("c", "carousel-day-v0-0", today, 1), made("p", "you-sound", today, 1))
        assertEquals(null, MixRules.todaysMix(others, today, "morning", vibes))
    }

    @Test fun autoUpdateFollowsTheTimeOfDayAndOffKeepsTheLastMade() {
        // Issue #776. Auto update on: the mix of this hour's vibe, made today; otherwise none, so one is made.
        val today = "2026-10-31"
        val vibes = setOf("morning", "daytime", "evening")
        val morning = made("m", "morning", today, at = 1)
        assertEquals(morning, MixRules.todaysMixBy(true, listOf(morning), today, "morning", vibes))
        assertEquals(null, MixRules.todaysMixBy(true, listOf(morning), today, "daytime", vibes))  // the hour moved on: a new one
        assertEquals(null, MixRules.todaysMixBy(true, listOf(made("y", "daytime", "2026-10-30", 9)), today, "daytime", vibes))  // yesterday's doesn't count
        // Off: whatever was made last stays, across the hour and the day, until ↻.
        val yesterday = made("y", "evening", "2026-10-30", at = 9)
        assertEquals(yesterday, MixRules.todaysMixBy(false, listOf(morning, yesterday), today, "daytime", vibes))
        assertEquals(morning, MixRules.todaysMixBy(false, listOf(morning), today, "daytime", vibes))
        // Off, with nothing ever made: null, and Home offers to make one.
        assertEquals(null, MixRules.todaysMixBy(false, listOf(made("p", "you-sound", today, 1)), today, "morning", vibes))
    }

    /**
     * Issue #1353: the phone's own mixes stand in the rows Beats' do.
     */
    @Test fun thePhonesMixesAreGroupedAsSiansaBeatsGroupsItsOwn() {
        val made = MixRules.personalIn(app.siansa.data.HomeSection.MADE_FOR_YOU)
        val more = MixRules.personalIn(app.siansa.data.HomeSection.MORE_OF_YOU)
        // Made for you: the kinds of music you play most. More of you: On repeat and what's new for you.
        assertEquals(listOf("Your sound"), made.map { it.title })
        assertEquals(listOf("On repeat", "Discover for you", "Smooth run"), more.map { it.title })
        // Every mix from your listening is in exactly one of the two rows, and in no other.
        assertEquals(MixGenerator.Personal.entries.toSet(), (made + more).toSet())
        assertEquals(MixGenerator.Personal.entries.size, made.size + more.size)
        for (row in app.siansa.data.HomeSection.entries - app.siansa.data.HomeSection.MADE_FOR_YOU - app.siansa.data.HomeSection.MORE_OF_YOU) {
            assertTrue("$row", MixRules.personalIn(row).isEmpty())
        }
        // The part of the day's row is named For now whoever makes its mixes.
        assertEquals("For now", app.siansa.ui.FOR_NOW)
    }

    /** Issue #1389: the phone's Smooth run needs AudioMuse-AI and its switch. */
    @Test fun thePhonesSmoothRunHasItsOwnSwitch() {
        val smooth = MixGenerator.Personal.SMOOTH
        assertTrue(MixRules.showsPersonal(smooth, audioMuseReady = true))
        assertFalse(MixRules.showsPersonal(smooth, audioMuseReady = true, smoothOn = false))
        assertFalse(MixRules.showsPersonal(smooth, audioMuseReady = false))
        // The switch is the Smooth run's alone.
        assertTrue(MixRules.showsPersonal(MixGenerator.Personal.REPEAT, audioMuseReady = true, smoothOn = false))
    }

    /** A mix whose songs Siansa Beats picked says so after its own line (issue #2025). */
    @Test fun aMixPickedBySiansaBeatsSaysSo() {
        assertEquals("Slow soul for a rainy evening. Picked by Siansa Beats.", MixRules.pickedBySiansaBeats("Slow soul for a rainy evening."))
        assertEquals("Slow soul for a rainy evening. Picked by Siansa Beats.", MixRules.pickedBySiansaBeats(" Slow soul for a rainy evening "))
        assertEquals("Ready to run? Picked by Siansa Beats.", MixRules.pickedBySiansaBeats("Ready to run?"))
        assertEquals("Picked by Siansa Beats.", MixRules.pickedBySiansaBeats(""))
    }

    /** Siansa Beats' pick makes the mix when at least half the songs asked for are in the music shown. */
    @Test fun aPickWithTooFewSongsShownIsLeftToThePhone() {
        assertEquals(true, MixRules.beatsPickIsEnough(resolved = 40, asked = 40))
        assertEquals(true, MixRules.beatsPickIsEnough(resolved = 20, asked = 40))
        assertEquals(false, MixRules.beatsPickIsEnough(resolved = 19, asked = 40))
        assertEquals(false, MixRules.beatsPickIsEnough(resolved = 0, asked = 1))
        assertEquals(true, MixRules.beatsPickIsEnough(resolved = 1, asked = 1))
        // An odd number asked for: half of it, not half rounded down.
        assertEquals(false, MixRules.beatsPickIsEnough(resolved = 2, asked = 5))
        assertEquals(true, MixRules.beatsPickIsEnough(resolved = 3, asked = 5))
    }

    /** The hour's vibe's mix is Today's mix however it was asked for; another vibe's isn't (issue #2025). */
    @Test fun theHoursVibesMixIsTodaysMix() {
        assertEquals(true, MixRules.isTodaysMix(asTodays = true, vibe = "evening", hoursVibe = "evening"))
        assertEquals(true, MixRules.isTodaysMix(asTodays = false, vibe = "evening", hoursVibe = "evening"))  // "Make a mix now"
        assertEquals(false, MixRules.isTodaysMix(asTodays = false, vibe = "morning", hoursVibe = "evening"))
        assertEquals(false, MixRules.isTodaysMix(asTodays = false, vibe = "morning", hoursVibe = null))
        assertEquals(true, MixRules.isTodaysMix(asTodays = true, vibe = "morning", hoursVibe = null))
    }
}
