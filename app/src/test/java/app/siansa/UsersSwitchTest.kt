package app.siansa

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.UserFiles
import app.siansa.data.Users
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Switching to another login: Siansa restarts as it, and what the first one had stays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UsersSwitchTest {
    private class Restarted : RuntimeException()

    private var started: Intent? = null

    /** Stops where the app would close itself to start again, as that would end the tests too. */
    private val context: Context = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
        override fun getApplicationContext(): Context = this
        override fun startActivity(intent: Intent) {
            started = intent
            throw Restarted()
        }
    }
    private var first = 0
    private var kids = 0

    private fun login(id: Int) = context.getSharedPreferences(UserFiles.scoped("settings", id), Context.MODE_PRIVATE)

    @Before fun twoLogins() {
        Users.init(context)
        first = Users.active
        login(first).edit().putString("nd_user", "listener").commit()
        kids = Users.add(context) { login(it).edit().putString("nd_user", "kids").commit() }
    }

    /** Which login is in use is kept for the whole run: the next test starts with the first again. */
    @After fun back() {
        context.getSharedPreferences("users", Context.MODE_PRIVATE).edit().putInt("active", first).commit()
        Users.init(context)
    }

    private fun canStart() {
        val page = ComponentName(context, "app.siansa.MainActivity")
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(page)
            addIntentFilterForActivity(page, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    private fun switchTo(id: Int) {
        try {
            Users.switchTo(context, id)
        } catch (_: Restarted) {
        }
    }

    @Test fun siansaStartsAgainAsTheOtherLogin() {
        canStart()
        switchTo(kids)
        assertNotNull("it starts again", started)
        assertEquals("not before that start: the music and pages still belong to the first", first, Users.active)
        Users.init(context)  // that start
        assertEquals(kids, Users.active)
        assertEquals("only its own music shows", setOf(kids), Users.shown(context))
        assertEquals("both logins are still there", listOf(first, kids), Users.ids(context))
        assertEquals("listener", login(first).getString("nd_user", null))
        assertEquals("kids", login(kids).getString("nd_user", null))
    }

    @Test fun loginsShownTogetherStayTogether() {
        val third = Users.add(context) {}
        Users.setShown(context, setOf(first, third))
        canStart()
        switchTo(kids)
        Users.init(context)
        assertEquals(setOf(first, kids, third), Users.shown(context))
    }

    @Test fun switchingToTheOneInUseOrOneNotThereDoesNothing() {
        canStart()
        switchTo(first)
        switchTo(99)
        assertNull(started)
        Users.init(context)
        assertEquals(first, Users.active)
    }
}
