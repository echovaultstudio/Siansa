package app.siansa.ui

import android.content.Context
import android.content.SharedPreferences
import app.siansa.data.PictureStyle

/**
 * How a mix's card was shown on Home when it was last opened or played, so its own page shows the same picture (the
 * owner, 7 Dec: "whatever is selected needs to be the image on the actual list page… it defaults to four covers").
 *
 * Kept by the mix's id: its row's Pictures look, and the cover Siansa Beats drew for it when it has one. A few dozen
 * are kept on the phone, the oldest let go; a mix never opened from a card has none, and its page shows four covers
 * as before.
 */
object MixPictures {
    data class Shown(val style: PictureStyle, val own: String?)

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

    fun note(mixId: String, style: PictureStyle, own: String?) {
        val saved = synchronized(shown) {
            if (shown[mixId] == Shown(style, own)) return
            shown.remove(mixId)
            shown[mixId] = Shown(style, own)
            while (shown.size > MOST) shown.remove(shown.keys.first())
            format(shown)
        }
        prefs?.edit()?.putString("shown", saved)?.apply()
    }

    /** One mix a line: its id, its look's id and its own cover, tabs between (none of them has one). */
    internal fun format(all: Map<String, Shown>): String =
        all.entries.joinToString("\n") { (id, s) -> listOf(id, s.style.id, s.own.orEmpty()).joinToString("\t") }

    internal fun parse(saved: String?): Map<String, Shown> {
        val out = LinkedHashMap<String, Shown>()
        for (line in saved.orEmpty().split('\n')) {
            val parts = line.split('\t')
            if (parts.size != 3 || parts[0].isBlank()) continue
            val style = PictureStyle.entries.firstOrNull { it.id == parts[1] } ?: continue
            out[parts[0]] = Shown(style, parts[2].takeIf { app.siansa.net.BeatsCovers.handles(it) })
        }
        return out
    }
}
