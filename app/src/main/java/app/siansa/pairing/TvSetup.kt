package app.siansa.pairing

import app.siansa.data.UserFiles
import app.siansa.net.SourceKind

/**
 * Where each server a phone sends goes on the TV (issue #1710), worked out before anything is saved.
 *
 * A TV not signed in yet (the first time, or after Add a server or user made it a new, empty user) takes one server
 * into the user in use: the one marked in use on the phone, unless the TV already has that one as another user, then the
 * first one it doesn't have; none when it has them all, so nothing is signed in twice. Every other server updates the TV's user that has it (a new password, other libraries), or
 * becomes a new user. A server the TV's user in use already has changes nothing there: it's signed in.
 */
object TvSetup {
    /** One server and login on the TV, as [app.siansa.data.UserEntry] has it. */
    data class TvUser(val id: Int, val kind: SourceKind, val server: String?, val user: String)

    /** What to do: the server for the user in use (null: it stays as it is), the users to update and the new ones. */
    data class Plan(val active: Pairing.Server?, val updates: Map<Int, Pairing.Server>, val adds: List<Pairing.Server>) {
        val isEmpty: Boolean get() = active == null && updates.isEmpty() && adds.isEmpty()
    }

    /** Whether [server] is [user]'s server and login: the same kind at the same address, by the same name. */
    fun same(server: Pairing.Server, user: TvUser): Boolean {
        val key = UserFiles.serverKey(server.login.url) ?: return false
        return SourceKind.parse(server.login.source) == user.kind && key == user.server &&
            server.login.user.trim().equals(user.user.trim(), ignoreCase = true)
    }

    fun plan(setup: Pairing.Setup, users: List<TvUser>, activeId: Int, activeSignedIn: Boolean): Plan {
        val others = users.filter { it.id != activeId }
        // Only a server the TV doesn't have yet (Gitar's review of #1713): with none, the user in use stays as it is,
        // and the TV's own users are brought up to date.
        val active: Pairing.Server? = if (activeSignedIn) null else {
            val ordered = listOf(setup.inUse) + setup.servers.filter { it !== setup.inUse }
            ordered.firstOrNull { s -> others.none { same(s, it) } }
        }
        val activeUser = users.firstOrNull { it.id == activeId }
        val updates = linkedMapOf<Int, Pairing.Server>()
        val adds = mutableListOf<Pairing.Server>()
        for (s in setup.servers) {
            if (s === active) continue
            // The user in use already has it, signed in: nothing to change there.
            if (activeSignedIn && activeUser != null && same(s, activeUser)) continue
            val match = others.firstOrNull { same(s, it) }
            when {
                match != null -> updates[match.id] = s
                // Sent twice (the same login under two names on the phone): once is enough.
                adds.any { a -> sameLogin(a, s) } || (active != null && sameLogin(active, s)) -> Unit
                else -> adds += s
            }
        }
        return Plan(active, updates, adds)
    }

    private fun sameLogin(a: Pairing.Server, b: Pairing.Server): Boolean =
        a.login.source == b.login.source && UserFiles.serverKey(a.login.url) != null &&
            UserFiles.serverKey(a.login.url) == UserFiles.serverKey(b.login.url) &&
            a.login.user.trim().equals(b.login.user.trim(), ignoreCase = true)
}
