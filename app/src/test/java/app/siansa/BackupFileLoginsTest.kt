package app.siansa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.AppSettings
import app.siansa.data.Backups
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A backup file has no passwords, and the phone's own stay when it's restored: never beside an address that came from
 * the file, or a file made by someone else would have them sent to its own server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupFileLoginsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val backups = Backups(context, seal = { it }, open = { it }, daily = { })
    private fun store(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun set(name: String, vararg values: Pair<String, String>) =
        store(name).edit().apply { values.forEach { (key, value) -> putString(key, value) } }.commit()
    private fun has(name: String, vararg keys: String) = keys.filter { !store(name).getString(it, null).isNullOrEmpty() }

    /** A file as someone could write it: each store with its settings, all text. */
    private fun file(vararg stores: Pair<String, Map<String, String>>) = """{"app":"siansa","format":1,"createdAt":1690000000000,"prefs":{""" +
        stores.joinToString(",") { (name, values) ->
            "\"$name\":{" + values.entries.joinToString(",") { (key, value) -> """"$key":{"type":"string","value":"$value"}""" } + "}"
        } + "}}"

    @Before fun aPhoneSignedInEverywhere() {
        listOf("settings", "settings__u2", "connections", "emby", "emby__u2", "backup").forEach { store(it).edit().clear().commit() }
        set(
            "settings", "nd_url" to HOME, "nd_user" to "max", "nd_pass" to "hunter2", "nd_api_key" to "nd-key", "jf_token" to "jf-token",
            "proxy_user" to "door", "proxy_pass" to "door-pass", "lb_token" to "lb-token", "lfm_key" to "lfm-key", "lfm_session" to "lfm-session",
        )
        set(
            "connections", "am_url" to "http://sound:8000", "am_user" to "max", "am_token" to "am-token", "am_pass" to "am-pass",
            "ai_provider" to "OPENAI", "or_key" to "ai-key", "abs_url" to "http://books:13378", "abs_token" to "abs-token", "abs_pass" to "abs-pass",
        )
        store("connections").edit().putBoolean("seeded", true).commit()
        set("emby", "key" to "$HOME|max", "user_id" to "1", "token" to "emby-token")
    }

    /** What the server a file names is sent, when it says it wants the password itself (error 41). */
    @Test fun aServerNamedByTheFileIsNeverSentThePassword() {
        backups.restore(file("settings" to mapOf("nd_url" to ELSEWHERE, "nd_user" to "max")))
        val sent = mutableListOf<String>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            sent += chain.request().url.toString()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(
                """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":41,"message":"No tokens"}}}""".toResponseBody("application/json".toMediaType()),
            ).build()
        }.build()
        val now = AppSettings(
            navidromeUrl = store("settings").getString("nd_url", "").orEmpty(), navidromeUser = store("settings").getString("nd_user", "").orEmpty(),
            navidromePassword = store("settings").getString("nd_pass", "").orEmpty(),
        )
        runBlocking { runCatching { SubsonicApi(http) { now }.ping() } }
        assertEquals("The address is the file's", ELSEWHERE, now.navidromeUrl)
        assertFalse("The password is sent there: $sent", sent.any { PASSWORD_IN_HEX in it })
    }

    @Test fun anotherServerAddressLeavesNoneOfThatServersLogins() {
        backups.restore(file("settings" to mapOf("nd_url" to ELSEWHERE, "nd_user" to "max")))
        assertEquals(emptyList<String>(), has("settings", "nd_pass", "nd_api_key", "jf_token", "proxy_pass"))
        assertEquals("The Emby token too, though the file has no Emby store", emptyList<String>(), has("emby", "token"))
        assertEquals("The other services' stay", listOf("lb_token", "lfm_key", "lfm_session"), has("settings", "lb_token", "lfm_key", "lfm_session"))
        assertEquals(listOf("or_key", "abs_token", "abs_pass", "am_token"), has("connections", "or_key", "abs_token", "abs_pass", "am_token"))
        assertTrue(backups.takeSignInAgain())
        assertFalse("Said once", backups.takeSignInAgain())
    }

    @Test fun aFileThatLeavesTheAddressOutLeavesNoLoginEither() {
        backups.restore(file("settings" to mapOf("nd_user" to "max")))
        assertEquals(emptyList<String>(), has("settings", "nd_pass", "proxy_pass"))
    }

    @Test fun theSameServerWrittenAnotherWayKeepsTheLogins() {
        backups.restore(file("settings" to mapOf("nd_url" to "HTTP://Home.local:4533/", "nd_user" to "max")))
        assertEquals(listOf("nd_pass", "nd_api_key", "jf_token", "proxy_pass"), has("settings", "nd_pass", "nd_api_key", "jf_token", "proxy_pass"))
        assertEquals(listOf("token"), has("emby", "token"))
        assertFalse(backups.takeSignInAgain())
    }

    /** The scheme and the port are part of the address: the password isn't sent unencrypted, or to another service there. */
    @Test fun theSameHostOnAnotherPortOrSchemeIsAnotherServer() {
        for (address in listOf("https://home.local:4533", "http://home.local:8080", "http://home.local:4533@elsewhere.example", "home.local:4533")) {
            aPhoneSignedInEverywhere()
            backups.restore(file("settings" to mapOf("nd_url" to address)))
            assertEquals(address, emptyList<String>(), has("settings", "nd_pass"))
        }
    }

    @Test fun eachServiceKeepsItsKeyOnlyAtItsOwnAddress() {
        backups.restore(
            file(
                "settings" to mapOf("nd_url" to HOME, "nd_user" to "max", "lb_url" to ELSEWHERE),
                "connections" to mapOf("ai_provider" to "OTHER", "ai_address" to "$ELSEWHERE/v1", "abs_url" to ELSEWHERE),
            ),
        )
        assertEquals(listOf("nd_pass"), has("settings", "nd_pass", "lb_token"))
        assertEquals(emptyList<String>(), has("connections", "or_key", "abs_token", "abs_pass"))
    }

    /** AudioMuse-AI is sent the music server's password as well ("Your sound"), so a file never says where it is. */
    @Test fun audioMuseStaysWhereThisPhoneHasIt() {
        backups.restore(file("connections" to mapOf("am_url" to ELSEWHERE, "am_user" to "someone", "ai_provider" to "OPENAI", "or_model" to "a-model", "abs_url" to "http://books:13378")))
        assertEquals("http://sound:8000", store("connections").getString("am_url", null))
        assertEquals("max", store("connections").getString("am_user", null))
        assertEquals(listOf("am_token", "am_pass"), has("connections", "am_token", "am_pass"))
        assertEquals("The rest of the store is the file's", "a-model", store("connections").getString("or_model", null))
        assertFalse(backups.takeSignInAgain())
        store("connections").edit().clear().commit()
        backups.restore(file("connections" to mapOf("am_url" to ELSEWHERE)))
        assertFalse("Nor on a phone without one", store("connections").contains("am_url"))
    }

    /** Which of its servers is this user's is in each user's own settings, and means nothing in another AudioMuse-AI. */
    @Test fun audioMusesServerStaysWithItsAddress() {
        set("settings", "am_server" to "mine")
        backups.restore(file("settings" to mapOf("nd_url" to HOME, "am_server" to "theirs"), "settings__u2" to mapOf("am_server" to "theirs")))
        assertEquals("mine", store("settings").getString("am_server", null))
        assertFalse(store("settings__u2").contains("am_server"))
    }

    /** Before #416 a user's own settings had the address: they're only read while the shared store isn't marked as filled. */
    @Test fun anAddressInTheOldPlaceIsntTakenOver() {
        backups.restore(file("settings" to mapOf("nd_url" to HOME, "am_url" to ELSEWHERE, "abs_url" to ELSEWHERE), "connections" to mapOf("abs_url" to "http://books:13378")))
        assertTrue("Still marked as filled", store("connections").getBoolean("seeded", false))
        app.siansa.data.sharedStore(context, store("settings"))
        assertEquals("http://sound:8000", store("connections").getString("am_url", null))
        assertEquals("http://books:13378", store("connections").getString("abs_url", null))
    }

    @Test fun anEmbyTokenStaysOnlyWithTheSignInItCameFrom() {
        backups.restore(file("emby" to mapOf("key" to "$ELSEWHERE|max", "user_id" to "1")))
        assertEquals(emptyList<String>(), has("emby", "token"))
    }

    @Test fun everyLoginOnThePhoneIsLookedAtOnItsOwn() {
        set("settings__u2", "nd_url" to HOME, "nd_user" to "kids", "nd_pass" to "kids-pass")
        set("emby__u2", "key" to "$HOME|kids", "token" to "kids-token")
        backups.restore(file("settings" to mapOf("nd_url" to HOME, "nd_user" to "max"), "settings__u2" to mapOf("nd_url" to ELSEWHERE, "nd_user" to "kids")))
        assertEquals(listOf("nd_pass"), has("settings", "nd_pass"))
        assertEquals(emptyList<String>(), has("settings__u2", "nd_pass"))
        assertEquals(emptyList<String>(), has("emby__u2", "token"))
    }

    /** One's own backup, restored on the phone that made it: every login works on. */
    @Test fun thisPhonesOwnBackupKeepsEveryLogin() {
        val stores = listOf("settings", "connections", "emby")
        val before = stores.associateWith { store(it).all.toMap() }
        val mine = runBlocking { backups.create() }
        store("settings").edit().putString("text_strength", "STRONG").commit()
        backups.restore(mine)
        assertEquals(before, stores.associateWith { store(it).all.toMap() })
        assertFalse(backups.takeSignInAgain())
    }

    private companion object {
        /** "hunter2", as the app sends a password that a server asks for. */
        const val PASSWORD_IN_HEX = "68756e74657232"
        const val HOME = "http://home.local:4533"
        const val ELSEWHERE = "https://elsewhere.example"
    }
}
