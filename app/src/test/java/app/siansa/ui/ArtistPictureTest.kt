package app.siansa.ui

import android.app.Application
import coil3.network.HttpException
import coil3.network.NetworkResponse
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What an artist's page shows at its top: their photo, else a release's cover, else the theme's colour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArtistPictureTest {
    private fun pick(photo: String?, releases: List<String>, vararg known: Pair<String, CoverIs>) =
        pickArtistPicture(photo, releases) { known.toMap()[it] ?: CoverIs.UNKNOWN }

    @Test fun theirPhotoFirst() = assertEquals(ArtistPicture.Photo, pick("ar-1", listOf("al-1"), "ar-1" to CoverIs.REAL))

    @Test fun nothingUntilThePhotoIsKnown() = assertNull(pick("ar-1", listOf("al-1"), "al-1" to CoverIs.REAL))

    @Test fun theNewestReleaseWithACoverWithoutAPhoto() {
        val known = arrayOf("ar-1" to CoverIs.MISSING, "al-1" to CoverIs.MISSING, "al-2" to CoverIs.REAL)
        assertEquals(ArtistPicture.Release("al-2"), pick("ar-1", listOf("al-1", "al-2"), *known))
        assertEquals(ArtistPicture.Release("al-2"), pick(null, listOf("al-2"), *known))
    }

    @Test fun nothingWhileThePhotoIsStillAskedFor() {
        val real = { _: String -> CoverIs.REAL }
        assertNull(pickArtistPicture(null, listOf("al-1"), photoFinal = false, look = real))
        assertNull(pickArtistPicture(null, emptyList(), photoFinal = false, look = real))
        assertEquals(ArtistPicture.Release("al-1"), pickArtistPicture(null, listOf("al-1"), photoFinal = true, look = real))
        assertEquals(ArtistPicture.Photo, pickArtistPicture("ar-1", listOf("al-1"), photoFinal = false, look = real))  // found meanwhile
    }

    @Test fun aPhotoNeedsNoReleasesButNothingElseIsShownWithoutThem() {
        assertEquals(ArtistPicture.Photo, pickArtistPicture("ar-1", null) { CoverIs.REAL })
        assertNull("Their releases may have a cover", pickArtistPicture("ar-1", null) { CoverIs.MISSING })
        assertNull(pickArtistPicture(null, null) { CoverIs.MISSING })
    }

    @Test fun theThemesColourWithNeither() {
        assertEquals(ArtistPicture.None, pick("ar-1", listOf("al-1"), "ar-1" to CoverIs.MISSING, "al-1" to CoverIs.MISSING))
        assertEquals(ArtistPicture.None, pick(null, emptyList()))
    }

    /** Asks as often as it's given answers; gives how it went and how often it paused. */
    private fun ask(vararg answers: Asked): Pair<Asked, Int> = runBlocking {
        val left = ArrayDeque(answers.toList())
        var pauses = 0
        askedTwice({ pauses++ }) { left.removeFirst() }.also { assertTrue("asked too few times", left.isEmpty()) } to pauses
    }

    @Test fun aFailedAskingIsTriedOnceMore() {
        assertEquals(Asked.CAME to 1, ask(Asked.FAILED, Asked.CAME))
        assertEquals(Asked.NONE to 1, ask(Asked.FAILED, Asked.NONE))
        assertEquals(Asked.FAILED to 1, ask(Asked.FAILED, Asked.FAILED))  // then the page goes on without it
    }

    @Test fun anAnswerIsTakenAtOnce() {
        assertEquals(Asked.CAME to 0, ask(Asked.CAME))
        assertEquals(Asked.NONE to 0, ask(Asked.NONE))
    }

    @Test fun onlyNotFoundMeansThereIsNoPicture() {
        val request = ImageRequest.Builder(RuntimeEnvironment.getApplication()).data("x").build()
        fun of(problem: Throwable) = askedOf(ErrorResult(null, request, problem))
        assertEquals(Asked.NONE, of(HttpException(NetworkResponse(code = 404))))
        assertEquals(Asked.FAILED, of(HttpException(NetworkResponse(code = 502))))
        assertEquals(Asked.FAILED, of(java.io.IOException("timeout")))
    }
}
