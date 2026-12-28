package app.siansa.data

import app.siansa.net.EmbyLogins
import app.siansa.net.ListenBrainzApi

/**
 * Which of this phone's logins a backup file would send somewhere else. A file has addresses but no passwords, and the
 * phone's own passwords stay when it's restored: a login whose address is another one in the file loses its passwords,
 * tokens and keys instead, so what was typed for one server is never sent to one that a file names.
 */
internal object BackupLogins {
    /** Secrets that are sent to one address, and that address as a settings store has it. */
    private class Login(val secrets: Set<String>, val address: (Map<String, Any?>) -> String)

    private fun Map<String, Any?>.text(key: String) = this[key] as? String ?: ""

    private val MUSIC_SERVER = Login(setOf("nd_pass", "nd_api_key", "jf_token", "proxy_pass")) { it.text("nd_url") }

    /** By settings store. Last.fm's keys go to Last.fm alone, and Siansa Beats and AudioMuse-AI stay as they are ([BackupRules]). */
    private val LOGINS = mapOf(
        "settings" to listOf(
            MUSIC_SERVER,
            Login(setOf("lb_token")) { ListenBrainzApi.apiRoot(it.text("lb_url")) },
        ),
        BackupRules.CONNECTIONS to listOf(
            Login(setOf("or_key")) { aiCompletionsUrl(AiProvider.parse(it.text("ai_provider")), it.text("ai_address")).orEmpty() },
            Login(setOf("abs_token", "abs_pass")) { it.text("abs_url") },
        ),
        // The address and user the token was given for, in one.
        EmbyLogins.STORE to listOf(Login(setOf("token")) { it.text("key") }),
    )

    /** The secrets to forget, by settings store, when the stores of a file ([file]) replace this phone's ([here], by name). */
    fun moved(file: Map<String, Map<String, BackupValue>>, here: (store: String) -> Map<String, Any?>): Map<String, Set<String>> {
        val moved = mutableMapOf<String, Set<String>>()
        fun add(store: String, secrets: Set<String>) { moved[store] = moved[store].orEmpty() + secrets }
        file.forEach { (store, saved) ->
            val now = here(store)
            val then = saved.mapValues { BackupRules.decodeValue(it.value) }
            LOGINS[UserFiles.base(store)].orEmpty().filterNot { same(it.address(now), it.address(then)) }.forEach { login ->
                add(store, login.secrets)
                // Emby's token is in a store of its own, which the file may leave out.
                if (login === MUSIC_SERVER) add(UserFiles.scoped(EmbyLogins.STORE, UserFiles.userOf(store)), setOf("token"))
            }
        }
        return moved
    }

    /** The same address, also when written another way ([UserFiles.serverKey]). */
    private fun same(a: String, b: String): Boolean = a == b || UserFiles.serverKey(a).let { it != null && it == UserFiles.serverKey(b) }
}
