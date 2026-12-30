package app.siansa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.AppJson
import app.siansa.data.LocalPlaylist
import app.siansa.data.LocalPlaylists
import app.siansa.data.UserFiles
import app.siansa.data.Users
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Removing the server in use (its ⋮ › Remove): Siansa restarts as another login, and the old one goes at that start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UsersRemoveTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** The app's start, with the clearing it runs in the background done: else that clears what a test has only just written. */
    private fun startApp() {
        Users.init(context)
        Thread.getAllStackTraces().keys.filter { it.name == "removed-users" }.forEach { it.join() }
    }

    private fun login(id: Int) = context.getSharedPreferences(UserFiles.scoped("settings", id), Context.MODE_PRIVATE)

    @Test fun theServerInUseIsRemovedAtTheNextStart() {
        startApp()
        val first = Users.active
        login(first).edit().putString("nd_user", "max").commit()
        val kids = Users.add(context) { id -> login(id).edit().putString("nd_user", "kids").commit() }

        assertEquals(kids, Users.prepareRemoveInUse(context))
        startApp()  // the app's next start

        assertEquals(kids, Users.active)
        assertEquals(listOf(kids), Users.ids(context))
        assertNull(login(first).getString("nd_user", null))  // its settings went with it
        assertEquals("kids", login(kids).getString("nd_user", null))
        assertEquals(setOf(kids), Users.shown(context))
        startApp()  // and a start after that removes nothing more
        assertEquals(listOf(kids), Users.ids(context))
    }

    @Test fun theOnlyServerLeavesAnEmptyLoginForSetup() {
        startApp()
        val only = Users.active
        login(only).edit().putString("nd_user", "max").commit()

        val next = Users.prepareRemoveInUse(context)
        startApp()

        assertEquals(next, Users.active)
        assertEquals(listOf(next), Users.ids(context))
        assertNull(login(only).getString("nd_user", null))
        assertNull(login(next).getString("nd_user", null))  // nothing set up: setup asks for a server
    }

    private val users get() = context.getSharedPreferences("users", Context.MODE_PRIVATE)

    /** One of everything kept for login [id]: each settings store, file, folder and database, by its name on the phone. */
    private fun fill(id: Int): List<File> {
        UserFiles.PREFS.forEach { context.getSharedPreferences(UserFiles.scoped(it, id), Context.MODE_PRIVATE).edit().putString("kept", "$id").commit() }
        val files = UserFiles.FILES.map { name ->
            val file = File(context.filesDir, UserFiles.scoped(name, id))
            if ('.' in name) file else File(file.apply { mkdirs() }, "song.mp3")
        } + File(context.filesDir, "beats_mixes__shown$id.json") +
            UserFiles.CACHE_FILES.map { File(context.cacheDir, UserFiles.scoped(it, id)) } +
            listOf(UserFiles.DATABASE, UserFiles.PLAYS).map { context.getDatabasePath(UserFiles.scoped(it, id)) }
        files.forEach { it.parentFile!!.mkdirs(); it.writeText("$id") }
        return files
    }

    private fun kept(id: Int) = UserFiles.PREFS.filter { context.getSharedPreferences(UserFiles.scoped(it, id), Context.MODE_PRIVATE).contains("kept") }

    /** A backup brings a removed login back: what it wrote stays, also when a clearing was asked for meanwhile. */
    @Test fun aClearingWaitsForARestoreAndLeavesWhatItBroughtBack() {
        startApp()
        val kids = Users.active + 1
        lateinit var files: List<File>
        lateinit var clearing: Thread
        Users.withoutClearing {
            // Filled in here: the clearing that init starts in the background would otherwise take what is there of a
            // login not yet on the list, part way through the filling.
            files = fill(kids)
            clearing = Thread { Users.clearRemoved(context) }.apply { start() }
            val until = System.currentTimeMillis() + 5_000
            while (clearing.state != Thread.State.BLOCKED && System.currentTimeMillis() < until) Thread.sleep(5)
            assertTrue("Nothing is cleared yet", files.all { it.exists() })
            users.edit().putString("ids", "${Users.active},$kids").commit()
        }
        clearing.join()
        assertTrue(files.all { it.exists() })
        assertEquals(UserFiles.PREFS, kept(kids))
    }

    @Test fun everythingKeptForARemovedLoginGoesAndOnlyThat() {
        startApp()
        val own = fill(Users.active)
        val shared = File(context.filesDir, "voted-genres.json").apply { writeText("all") }
        val kids = Users.add(context) { }
        val theirs = fill(kids)

        Users.remove(context, kids)
        Users.clearRemoved(context)

        assertEquals(emptyList<File>(), theirs.filter { it.exists() })
        assertEquals(emptyList<String>(), kept(kids))
        assertEquals(emptyList<File>(), own.filterNot { it.exists() })
        assertEquals(UserFiles.PREFS, kept(Users.active))
        assertTrue(shared.exists())
    }

    @Test fun aRemovedLoginsPlaylistPicturesGoToo() {
        startApp()
        val kids = Users.add(context) { }
        val pictures = File(context.filesDir, "playlist_pictures").apply { mkdirs() }
        val theirs = File(pictures, "local-a-1700000000000.jpg").apply { writeText("a") }
        val own = File(pictures, "local-b-1700000000000.jpg").apply { writeText("b") }
        File(context.filesDir, UserFiles.scoped(LocalPlaylists.FILE, kids)).writeText(
            AppJson.encodeToString(ListSerializer(LocalPlaylist.serializer()), listOf(LocalPlaylist("local-a", "Road trip", emptyList(), createdAt = 1, changedAt = 1))),
        )

        Users.remove(context, kids)
        Users.clearRemoved(context)

        assertFalse(theirs.exists())
        assertTrue(own.exists())
    }

    /** The list of their playlists says whose the pictures are, so it stays until they are gone. */
    @Test fun aPictureThatCantBeDeletedIsTriedAgain() {
        startApp()
        val kids = Users.add(context) { }
        // A folder with something in it can't be deleted as a file.
        val stuck = File(context.filesDir, "playlist_pictures/local-a-1700000000000.jpg").apply { mkdirs() }
        val hold = File(stuck, "x").apply { writeText("x") }
        val list = File(context.filesDir, UserFiles.scoped(LocalPlaylists.FILE, kids))
        list.writeText(AppJson.encodeToString(ListSerializer(LocalPlaylist.serializer()), listOf(LocalPlaylist("local-a", "Road trip", emptyList(), createdAt = 1, changedAt = 1))))
        Users.remove(context, kids)
        Users.clearRemoved(context)
        assertTrue(list.exists())

        hold.delete()
        Users.clearRemoved(context)
        assertFalse(stuck.exists())
        assertFalse(list.exists())
    }

    @Test fun aLoginAddedLaterNeverGetsARemovedOnesId() {
        startApp()
        val kids = Users.add(context) { }
        Users.remove(context, kids)
        assertNotEquals(kids, Users.add(context) { })
    }

    @Test fun theFirstLoginsFilesGoWhenItIsRemoved() {
        startApp()
        val first = Users.active
        val files = fill(first)
        val shared = File(context.filesDir, "voted-genres.json").apply { writeText("all") }
        Users.prepareRemoveInUse(context)
        startApp()
        Users.clearRemoved(context)

        assertEquals(emptyList<File>(), files.filter { it.exists() })
        assertEquals(emptyList<String>(), kept(first))
        assertTrue(shared.exists())
    }

    /** A phone where an earlier Siansa removed login 1 and left its files, before any login has been added since. */
    @Test fun whatAnEarlierSiansaLeftIsClearedAndNotHandedOn() {
        users.edit().putString("ids", "0").commit()
        val left = fill(1)
        startApp()
        Users.clearRemoved(context)

        assertEquals(emptyList<File>(), left.filter { it.exists() })
        assertEquals(emptyList<String>(), kept(1))
        assertEquals(2, Users.add(context) { })
    }
}
