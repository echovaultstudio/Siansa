package app.siansa.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One mini player, the player started last (beta #45). Each test walks a sequence from the owner's screen
 * recording or report through [activeAfter] and checks what the bar shows after every step.
 */
class ActivePlayerTest {
    private class Bar {
        var active = MiniFor.NONE
        var players = Players(false, false, false, false)
        fun step(musicLoaded: Boolean, musicPlaying: Boolean, bookLoaded: Boolean, bookPlaying: Boolean): MiniFor {
            val now = Players(musicLoaded, musicPlaying, bookLoaded, bookPlaying)
            active = activeAfter(active, players, now)
            players = now
            return miniShown(active, musicLoaded, bookLoaded)
        }
    }

    @Test fun pausingMusicKeepsMusicsMiniPlayerOverAPausedPodcast() {
        // The recording: podcast plays, music starts (podcast pauses), music paused: the bar showed the podcast.
        val bar = Bar()
        assertEquals(MiniFor.BOOK, bar.step(musicLoaded = false, musicPlaying = false, bookLoaded = true, bookPlaying = true))
        assertEquals(MiniFor.BOOK, bar.step(true, false, true, true))
        assertEquals(MiniFor.MUSIC, bar.step(true, true, true, false))
        assertEquals(MiniFor.MUSIC, bar.step(true, false, true, false))
    }

    @Test fun stoppingTheBookShowsNothingBehindIt() {
        // Music plays, a book starts (music pauses), the book is stopped: no music mini player from behind.
        val bar = Bar()
        assertEquals(MiniFor.MUSIC, bar.step(true, true, false, false))
        assertEquals(MiniFor.BOOK, bar.step(true, false, true, true))
        assertEquals(MiniFor.BOOK, bar.step(true, false, true, false))
        assertEquals(MiniFor.NONE, bar.step(true, false, false, false))
    }

    @Test fun stoppingMusicShowsNothingBehindIt() {
        val bar = Bar()
        assertEquals(MiniFor.BOOK, bar.step(false, false, true, true))
        assertEquals(MiniFor.MUSIC, bar.step(true, true, true, false))
        assertEquals(MiniFor.NONE, bar.step(false, false, true, false))
    }

    @Test fun neverTwoAtOnceWhateverTheOrder() {
        val bar = Bar()
        val seen = listOf(
            bar.step(true, true, false, false),
            bar.step(true, true, true, true),
            bar.step(true, false, true, true),
            bar.step(true, true, true, false),
            bar.step(true, false, true, false),
        )
        assertEquals(listOf(MiniFor.MUSIC, MiniFor.BOOK, MiniFor.BOOK, MiniFor.MUSIC, MiniFor.MUSIC), seen)
    }

    @Test fun startingAgainHandsItBack() {
        // Book stopped, music hidden; playing the hidden music again (or from headphones) shows it.
        val bar = Bar()
        bar.step(true, true, false, false); bar.step(true, false, true, true); bar.step(true, false, false, false)
        assertEquals(MiniFor.MUSIC, bar.step(true, true, false, false))
    }

    @Test fun yesterdaysQueueShowsWhenTheAppOpens() {
        val bar = Bar()
        assertEquals(MiniFor.NONE, bar.step(false, false, false, false))
        assertEquals(MiniFor.MUSIC, bar.step(true, false, false, false))
    }

    @Test fun aQueueAlreadyThereDoesntComeBackOnItsOwn() {
        // Only a queue that newly appears shows by itself; one that was hidden behind a stopped book doesn't.
        assertEquals(MiniFor.NONE, activeAfter(MiniFor.NONE, Players(true, false, true, false), Players(true, false, false, false)))
    }

    @Test fun nothingLoadedShowsNothing() {
        assertEquals(MiniFor.NONE, miniShown(MiniFor.MUSIC, musicLoaded = false, bookLoaded = true))
        assertEquals(MiniFor.NONE, miniShown(MiniFor.BOOK, musicLoaded = true, bookLoaded = false))
        assertEquals(MiniFor.NONE, miniShown(MiniFor.NONE, musicLoaded = true, bookLoaded = true))
    }

    // ---- whose notification shows (the lock screen), with one notification for the two players ----

    @Test fun aPlayingSongKeepsTheLockScreenFromAPausedPodcast() {
        // The owner's morning, 2 Dec: a podcast paused at 07:20, songs from 08:31; the lock screen showed the podcast.
        val now = Players(musicLoaded = true, musicPlaying = true, bookLoaded = true, bookPlaying = false)
        assertEquals(MiniFor.MUSIC, notificationFor(MiniFor.MUSIC, now))
        assertEquals(MiniFor.MUSIC, notificationFor(MiniFor.BOOK, now)) // whatever the bar thinks: the sound decides
    }

    @Test fun aSongHeldBackForAMomentStillHasTheLockScreen() {
        // Another app has the audio for a moment (navigation, a notification): the song isn't playing, the podcast neither.
        val now = Players(musicLoaded = true, musicPlaying = false, bookLoaded = true, bookPlaying = false)
        assertEquals(MiniFor.MUSIC, notificationFor(MiniFor.MUSIC, now))
        assertEquals(MiniFor.BOOK, notificationFor(MiniFor.BOOK, now)) // and a paused podcast keeps its own
    }

    @Test fun aPlayingPodcastHasItOverAPausedSong() {
        val now = Players(musicLoaded = true, musicPlaying = false, bookLoaded = true, bookPlaying = true)
        assertEquals(MiniFor.BOOK, notificationFor(MiniFor.MUSIC, now))
    }

    @Test fun withOneLoadedItsThatOnesAndWithNoneNobodys() {
        assertEquals(MiniFor.BOOK, notificationFor(MiniFor.NONE, Players(false, false, true, false)))
        assertEquals(MiniFor.MUSIC, notificationFor(MiniFor.BOOK, Players(true, false, false, false)))
        assertEquals(MiniFor.NONE, notificationFor(MiniFor.MUSIC, Players(false, false, false, false)))
    }

    /** One player in the mini player's place (the owner, 9 Dec): a preview takes it from the song or the book. */
    @Test fun aPreviewTakesTheMiniPlayersPlace() {
        assertEquals(MiniSlot.PREVIEW, miniSlot(MiniFor.MUSIC, previewing = true))
        assertEquals(MiniSlot.PREVIEW, miniSlot(MiniFor.BOOK, previewing = true))
        assertEquals(MiniSlot.PREVIEW, miniSlot(MiniFor.NONE, previewing = true))
        assertEquals(MiniSlot.MUSIC, miniSlot(MiniFor.MUSIC, previewing = false))
        assertEquals(MiniSlot.BOOK, miniSlot(MiniFor.BOOK, previewing = false))
        assertEquals(MiniSlot.NONE, miniSlot(MiniFor.NONE, previewing = false))
    }

    @Test fun aPreviewsProgressRunsFromNoneToAll() {
        assertEquals(0f, app.siansa.ui.previewDone(1_000, 1_000, 30_000), 0f)
        assertEquals(0.5f, app.siansa.ui.previewDone(16_000, 1_000, 30_000), 0.001f)
        assertEquals(1f, app.siansa.ui.previewDone(99_000, 1_000, 30_000), 0f)
        assertEquals(0f, app.siansa.ui.previewDone(5_000, 1_000, 0), 0f)
    }
}
