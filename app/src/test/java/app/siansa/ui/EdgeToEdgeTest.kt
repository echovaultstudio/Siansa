package app.siansa.ui

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.graphics.Insets
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.view.WindowCompat
import app.siansa.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Drawing behind the system's bars: the same on every Android, and with none of the calls Android 15 retired. */
@RunWith(RobolectricTestRunner::class)
class EdgeToEdgeTest {
    class Themed : Activity() {
        override fun onCreate(state: android.os.Bundle?) {
            setTheme(R.style.Theme_Siansa)
            super.onCreate(state)
            setContentView(View(this))
        }
    }

    private fun activity() = Robolectric.buildActivity(Themed::class.java).setup().get()

    @Suppress("DEPRECATION")
    private fun seeThroughBars() = activity().window.run {
        assertEquals("status bar", Color.TRANSPARENT, statusBarColor)
        assertEquals("navigation bar", Color.TRANSPARENT, navigationBarColor)
    }

    @Suppress("DEPRECATION")
    private fun behindTheBars() = activity().window.run {
        drawEdgeToEdge(lightStatus = true, lightNavigation = true)
        val behind = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        assertEquals(behind, decorView.systemUiVisibility and behind)
    }

    /** How far down the page starts, and how far above the foot it ends, under a status bar of 60 px and a navigation bar of 90. */
    private fun roomLeft(set: Window.() -> Unit): Pair<Int, Int> {
        val activity = activity()
        val decor = activity.window.decorView
        activity.window.set()
        val bars = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 60, 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 90))
            .build()
        decor.dispatchApplyWindowInsets(bars)
        decor.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, 1080, 2400)
        val at = IntArray(2).also { activity.findViewById<View>(android.R.id.content).getLocationInWindow(it) }
        return at[1] to 2400 - at[1] - activity.findViewById<View>(android.R.id.content).height
    }

    @Test @Config(sdk = [30, 34, 35], application = Application::class)
    fun thePageReachesBehindTheBarsOnNewerAndroids() =
        assertEquals(0 to 0, roomLeft { drawEdgeToEdge(lightStatus = true, lightNavigation = true) })

    /** What the test above would see without it: the page kept clear of both bars. */
    @Test @Config(sdk = [30, 34], application = Application::class)
    fun withoutItThePageStopsAtTheBars() = assertEquals(60 to 90, roomLeft { })

    private fun cutout() = activity().window.attributes.layoutInDisplayCutoutMode

    @Test @Config(sdk = [26], application = Application::class)
    fun android8() { seeThroughBars(); behindTheBars() }

    @Suppress("DEPRECATION")
    @Test @Config(sdk = [28], application = Application::class)
    fun android9() { seeThroughBars(); behindTheBars(); assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, cutout()) }

    @Test @Config(sdk = [34], application = Application::class)
    fun android14() { seeThroughBars(); assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, cutout()) }

    @Test @Config(sdk = [35], application = Application::class)
    fun android15() = assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, cutout())

    @Test @Config(sdk = [26, 29, 35], application = Application::class)
    fun eachBarsIconsFollowThePageBehindIt() {
        val window = activity().window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        // A black status bar over a light page.
        window.drawEdgeToEdge(lightStatus = false, lightNavigation = true)
        assertFalse(bars.isAppearanceLightStatusBars)
        assertTrue(bars.isAppearanceLightNavigationBars)
        window.drawEdgeToEdge(lightStatus = true, lightNavigation = false)
        assertTrue(bars.isAppearanceLightStatusBars)
        assertFalse(bars.isAppearanceLightNavigationBars)
    }

    private fun folder(path: String): File = listOf(File("../$path"), File(path)).firstOrNull { it.isDirectory }
        ?: throw AssertionError("$path not found from ${File(".").absolutePath}")

    @Test @Config(sdk = [35], application = Application::class)
    fun noRetiredCallsInThePhoneOrTheTvApp() {
        val retired = Regex("""\b(enableEdgeToEdge|SystemBarStyle|(set)?(statusBar|navigationBar|StatusBar|NavigationBar)(Divider)?Color|LAYOUT_IN_DISPLAY_CUTOUT_MODE_\w+)\b""")
        val files = listOf("app/src/main/java", "tv/src/main/java").flatMap { root -> folder(root).walkTopDown().filter { it.extension == "kt" }.toList() }
        val found = files.flatMap { f ->
            f.readLines().withIndex().filter { (_, line) -> !line.trim().startsWith("*") && retired.containsMatchIn(line) }.map { (i, line) -> "${f.name}:${i + 1}: ${line.trim()}" }
        }
        assertEquals("Use drawEdgeToEdge (ui/EdgeToEdge.kt): Google Play reports these in every release", emptyList<String>(), found)
        for (screen in listOf("MainActivity.kt", "TvActivity.kt")) {
            assertTrue("$screen draws edge to edge", files.single { it.name == screen }.readText().contains("window.drawEdgeToEdge("))
        }
    }
}
