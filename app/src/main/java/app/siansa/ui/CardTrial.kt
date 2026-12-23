package app.siansa.ui

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.siansa.log.AppLog

/*
 * A try-out, only ever on its own branch: how strong the colours taken from pictures are, in three strengths, switched
 * on any page. Everything painted in a cover's colour takes it from [CoverPaint], so one switch changes the whole app.
 */

/**
 * How strong a colour from a picture is painted: how much colour ([chroma]) and how bright (tones, 0 black to 100 white)
 * at a card's [top] and [foot] and on the mini player ([bar]); [glow], as bright as that for a card of soft lights.
 */
enum class CardTrial(val label: String, val chroma: Double, val top: Double, val foot: Double, val bar: Double, val glow: Float) {
    DARK("A", 16.0, 24.0, 8.0, 20.0, 0f),
    MIDDLE("B", 36.0, 38.0, 15.0, 27.0, 0.14f),
    RICH("C", 52.0, 48.0, 24.0, 34.0, 0.44f);

    companion object {
        /** The one shown now. */
        var shown by mutableStateOf(MIDDLE)
            internal set

        /** Whether Home's rows leave out their own Colour (Mood, Glow) while this is tried. */
        internal var coversOnly = true

        private const val FILE = "card_trial"
        private const val KEY = "shown"

        /** The one picked last. */
        fun load(context: Context) {
            val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
            entries.firstOrNull { it.name == saved }?.let { shown = it }
        }

        fun pick(context: Context, which: CardTrial) {
            shown = which
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, which.name).apply()
            AppLog.i("Colours", "Strength tried: ${which.label} (${which.name.lowercase()})")
        }
    }
}

/** The switch, over a page's foot. */
@Composable
internal fun CardTrialBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    PickBar(CardTrial.shown, CardTrial.entries, { it.label }, { "cardTrial-${it.name.lowercase()}" }, modifier.width(TRIAL_BAR).testTag("cardTrial")) { CardTrial.pick(context, it) }
}

private val TRIAL_BAR = 188.dp
