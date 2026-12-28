package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import app.siansa.playback.TestPhone
import app.siansa.playback.TestPhone.Companion.songs
import app.siansa.playback.TestSoundCard
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the app has to say is seen wherever you are: an open player covers the page, and the page's own messages with it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class, shadows = [TestSoundCard::class])
class PlayerMessagesTest {
    @get:Rule val compose = createComposeRule()
    private val phone by lazy { TestPhone(RuntimeEnvironment.getApplication()) }

    @After fun close() = phone.close()

    private fun overPlayer(text: String) = hasText(text) and hasAnyAncestor(hasTestTag("playerMessages"))

    @Test fun aMessageShowsOverTheOpenPlayer() {
        phone.music.play(songs("a", seconds = 20))
        phone.waitFor("a to play") { phone.playing == "a" }
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides phone.graph) { SiansaTheme { SiansaRoot() } }
        }
        compose.onNodeWithTag("miniPlayer").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("playerSheet")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        val text = "Can't reach your music server. The music goes on when it's back."
        phone.music.notice(text)
        compose.waitUntil(10_000) { compose.onAllNodes(overPlayer(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(overPlayer(text)).assertIsDisplayed()
        val play = compose.onNode(hasTestTag("playButton") and hasAnyAncestor(hasTestTag("playerSheet")), useUnmergedTree = true).getBoundsInRoot()
        // The box starts inside the room it keeps round itself; a long message may come up to the button's edge.
        val box = compose.onNodeWithTag("playerMessages").getBoundsInRoot().top + Space.Medium
        assertTrue("Play stays in reach: it ends at ${play.bottom}, the message starts at $box", box >= play.bottom - Space.Small)

        // Closed again, the page shows its own.
        compose.onNode(hasTestTag("playerSheet")).performTouchInput { swipeDown() }
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("playerSheet")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("playerMessages").assertDoesNotExist()
        phone.music.notice("Back on the page")
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Back on the page")).fetchSemanticsNodes().isNotEmpty() }
    }
}
