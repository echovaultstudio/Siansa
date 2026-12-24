package app.siansa.ui

import android.content.Context
import android.content.SharedPreferences
import app.siansa.data.PictureStyle

/**
 * How a mix's card was shown on Home when it was last opened or played, so its own page shows the same picture.
 *
 * Kept by the mix's id: its row's Pictures look, the cover Siansa Beats drew for it when it has one, and whether its row
 * has the names under the pictures. A few dozen are kept on the phone, the oldest let go; a mix never opened from a card
 * has none, and its page shows four covers as before.
 */
object MixPictures {
    /** [named]: its name goes on [own], as Siansa Beats' covers come; false when its row has the names under them. */
    data class Shown(val style: PictureStyle, val own: String?, val named: Boolean = true)

    private const val MOST = 80
    private val shown = LinkedHashMap<String, Shown>()
    private var prefs: SharedPreferences? = null

    /** Reads what's kept on the phone; called once as the app starts. */
    fun attach(context: Context) {
        val kept = context.getSharedPreferences("mix_pictures", Context.MODE_PRIVATE)
        prefs = kept
        synchronized(shown) {
            shown.clear()
            shown.putAll(parse(kept.getString("shown", null)))
        }
    }

    fun of(mixId: String): Shown? = synchronized(shown) { shown[mixId] }

    fun note(mixId: String, style: PictureStyle, own: String?, named: Boolean) {
        val now = Shown(style, own, named)
        val saved = synchronized(shown) {
            if (shown[mixId] == now) return
            shown.remove(mixId)
            shown[mixId] = now
            while (shown.size > MOST) shown.remove(shown.keys.first())
            format(shown)
        }
        prefs?.edit()?.putString("shown", saved)?.apply()
    }

    /** Ends the line of a mix whose row has the names under the pictures; any other line ends with its cover. */
    private const val UNDER = "under"

    /** One mix a line: its id, its look's id, its own cover and [UNDER], tabs between (none of them has one). */
    internal fun format(all: Map<String, Shown>): String =
        all.entries.joinToString("\n") { (id, s) -> listOfNotNull(id, s.style.id, s.own.orEmpty(), UNDER.takeUnless { s.named }).joinToString("\t") }

    internal fun parse(saved: String?): Map<String, Shown> {
        val out = LinkedHashMap<String, Shown>()
        for (line in saved.orEmpty().split('\n')) {
            val parts = line.split('\t')
            if (parts.size !in 3..4 || parts[0].isBlank()) continue
            val style = PictureStyle.entries.firstOrNull { it.id == parts[1] } ?: continue
            out[parts[0]] = Shown(style, parts[2].takeIf { app.siansa.net.BeatsCovers.handles(it) }, named = parts.getOrNull(3) != UNDER)
        }
        return out
    }
}
