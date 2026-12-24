package app.siansa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.UserFiles
import app.siansa.data.Users
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Removing the server in use (its ⋮ › Remove): Siansa restarts as another login, and the old one goes at that start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UsersRemoveTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun login(id: Int) = context.getSharedPreferences(UserFiles.scoped("settings", id), Context.MODE_PRIVATE)

    @Test fun theServerInUseIsRemovedAtTheNextStart() {
        Users.init(context)
        val first = Users.active
        login(first).edit().putString("nd_user", "max").commit()
        val kids = Users.add(context) { id -> login(id).edit().putString("nd_user", "kids").commit() }

        assertEquals(kids, Users.prepareRemoveInUse(context))
        Users.init(context)  // the app's next start

        assertEquals(kids, Users.active)
        assertEquals(listOf(kids), Users.ids(context))
        assertNull(login(first).getString("nd_user", null))  // its settings went with it
        assertEquals("kids", login(kids).getString("nd_user", null))
        assertEquals(setOf(kids), Users.shown(context))
        Users.init(context)  // and a start after that removes nothing more
        assertEquals(listOf(kids), Users.ids(context))
    }

    @Test fun theOnlyServerLeavesAnEmptyLoginForSetup() {
        Users.init(context)
        val only = Users.active
        login(only).edit().putString("nd_user", "max").commit()

        val next = Users.prepareRemoveInUse(context)
        Users.init(context)

        assertEquals(next, Users.active)
        assertEquals(listOf(next), Users.ids(context))
        assertNull(login(only).getString("nd_user", null))
        assertNull(login(next).getString("nd_user", null))  // nothing set up: setup asks for a server
    }
}
