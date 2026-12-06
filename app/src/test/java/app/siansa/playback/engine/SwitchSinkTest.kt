package app.siansa.playback.engine

import androidx.media3.exoplayer.audio.AudioSink
import app.siansa.data.AppSettings
import app.siansa.playback.CrossfadeMode
import app.siansa.ui.crossfadeFoldSummary
import app.siansa.ui.equaliserSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer

/**
 * Untouched playback (the owner, 22 Nov: "Normal playback of any song gets played in its original quality, frequency
 * and bit depth… no quiet, stuttering or stops" in a DJ mix): a player's sink with two ways out, changed only when the
 * player lets go of it.
 */
class SwitchSinkTest {
    /** A sink that only writes down what it was told. */
    private fun sink(calls: MutableList<String>): AudioSink = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, _ ->
        calls += method.name
        when (method.returnType) {
            java.lang.Boolean.TYPE -> true
            java.lang.Integer.TYPE -> 0
            java.lang.Long.TYPE -> 0L
            else -> null
        }
    } as AudioSink

    @Test fun whatPlaysGoesOneWayAndWhatIsSetUpGoesToBoth() {
        val mixed = mutableListOf<String>()
        val direct = mutableListOf<String>()
        var untouched = false
        val sink = SwitchSink(sink(mixed), sink(direct)) { untouched }
        assertFalse(sink.isDirect)
        sink.setVolume(0.5f)
        sink.setAudioSessionId(7)
        sink.play()
        sink.handleBuffer(ByteBuffer.allocate(8), 0, 1)
        sink.pause()
        sink.flush()
        assertEquals(listOf("setVolume", "setAudioSessionId", "play", "handleBuffer", "pause", "flush"), mixed)
        assertEquals(listOf("setVolume", "setAudioSessionId"), direct)  // ready for its turn, and silent
    }

    @Test fun theWayOutChangesOnlyWhenThePlayerLetsGoOfItsSink() {
        val mixed = mutableListOf<String>()
        val direct = mutableListOf<String>()
        var untouched = false
        val sink = SwitchSink(sink(mixed), sink(direct)) { untouched }
        untouched = true  // switched in Settings while a song plays
        sink.handleBuffer(ByteBuffer.allocate(8), 0, 1)
        sink.flush()  // a seek: still the same way out, so nothing changes mid-song
        assertFalse(sink.isDirect)
        assertEquals(listOf("handleBuffer", "flush"), mixed)
        assertTrue(direct.isEmpty())
        sink.reset()  // the player stopped
        assertTrue(sink.isDirect)
        assertEquals("reset", mixed.last())
        assertEquals(listOf("reset"), direct)
        sink.play()
        sink.handleBuffer(ByteBuffer.allocate(8), 0, 1)
        assertEquals(listOf("reset", "play", "handleBuffer"), direct)
        assertEquals("reset", mixed.last())  // nothing more through the mixer
        untouched = false
        sink.reset()
        assertFalse(sink.isDirect)
        // A sink made while it's on starts on the phone's own output.
        assertTrue(SwitchSink(sink(mutableListOf()), sink(mutableListOf())) { true }.isDirect)
    }

    /** The owner, 23 Nov: Untouched playback on "still allows starting DJ mix from now playing screen". */
    @Test fun aDjMixAsksFirstWhileUntouchedPlaybackIsOn() {
        var started = 0
        app.siansa.ui.DjNeedsBlends.then(untouched = false) { started++ }
        assertEquals(1, started)  // off: straight away, nothing asked
        assertEquals(null, app.siansa.ui.DjNeedsBlends.waiting.value)
        app.siansa.ui.DjNeedsBlends.then(untouched = true) { started++ }
        assertEquals(1, started)  // on: it waits on the answer
        val waiting = app.siansa.ui.DjNeedsBlends.waiting.value
        assertTrue(waiting != null)
        waiting!!()  // "Pause it and start"
        assertEquals(2, started)
        app.siansa.ui.DjNeedsBlends.waiting.value = null
    }

    /** Issue #1345 (the owner, 23 Nov: "temporary… goes back off if new session without those is started"). */
    @Test fun untouchedPlaybackIsOnlySetAsideForADjMix() {
        val on = AppSettings(untouchedPlayback = true)
        assertTrue(on.untouchedNow)
        val paused = on.copy(untouchedPaused = true)
        assertTrue(paused.untouchedPlayback)  // the switch stays on
        assertFalse(paused.untouchedNow)      // but songs go through the mixer, so they can be blended
        assertFalse(AppSettings(untouchedPaused = true).untouchedNow)
        assertEquals(app.siansa.ui.DjNeedsBlends.PAUSED, app.siansa.ui.untouchedHint(paused))
        assertEquals(app.siansa.ui.UNTOUCHED_HINT, app.siansa.ui.untouchedHint(on))
        assertEquals(app.siansa.ui.UNTOUCHED_HINT, app.siansa.ui.untouchedHint(AppSettings(untouchedPaused = true)))
    }

    @Test fun itComesBackWhenWhatPlaysIsNoDjMix() {
        val wait = app.siansa.playback.UNTOUCHED_DJ_WAIT_MS
        // While the mix plays, never.
        assertFalse(app.siansa.playback.untouchedResumes(dj = true, djSeen = true, sinceMs = 10 * wait))
        // The mix was playing and now something else is: back on.
        assertTrue(app.siansa.playback.untouchedResumes(dj = false, djSeen = true, sinceMs = 5_000))
        // The mix is still being made (a song changed meanwhile): not yet.
        assertFalse(app.siansa.playback.untouchedResumes(dj = false, djSeen = false, sinceMs = 5_000))
        // It never got going: back on after the wait, not paused for good.
        assertTrue(app.siansa.playback.untouchedResumes(dj = false, djSeen = false, sinceMs = wait))
    }

    @Test fun thePlaybackPageSaysWhatItSwitchesOff() {
        assertFalse(AppSettings().untouchedPlayback)  // off as it comes: crossfades and DJ blends work as before
        val on = AppSettings(untouchedPlayback = true, crossfade = CrossfadeMode.SMART)
        // Crossfade & DJ blends can still be set: a DJ mix pauses Untouched playback and blends with them (the owner, 5 Dec).
        assertEquals("Smart · DJ mixes only, while Untouched playback is on", crossfadeFoldSummary(on))
        assertEquals("Smart", crossfadeFoldSummary(on.copy(untouchedPaused = true)))
        assertEquals("Off", crossfadeFoldSummary(on.copy(crossfade = CrossfadeMode.OFF)))
        assertEquals("Smart", crossfadeFoldSummary(on.copy(untouchedPlayback = false)))
        assertNull(app.siansa.ui.untouchedBlendsHint(on.copy(untouchedPlayback = false)))
        assertTrue(app.siansa.ui.untouchedBlendsHint(on)!!.contains("used in DJ mixes"))
        assertTrue(app.siansa.ui.untouchedBlendsHint(on.copy(untouchedPaused = true))!!.contains("in use now"))
        assertTrue(app.siansa.ui.untouchedBlendsHint(on.copy(crossfade = CrossfadeMode.OFF))!!.contains("pick Smart or Fixed"))
        assertEquals("Off while Untouched playback is on", equaliserSummary(on, on = true, preset = "Rock"))
        assertEquals("On · Rock", equaliserSummary(AppSettings(), on = true, preset = "Rock"))
        assertEquals("Off", equaliserSummary(AppSettings(), on = false, preset = "Rock"))
    }
}
