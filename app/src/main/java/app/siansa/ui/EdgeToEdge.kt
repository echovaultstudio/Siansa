package app.siansa.ui

import android.view.Window
import androidx.core.view.WindowCompat

/**
 * The app draws behind the status and navigation bars, on every Android it runs on; from Android 15 the system does this
 * by itself. [lightStatus] and [lightNavigation]: the page behind that bar is light, so its icons are dark.
 *
 * Used in place of androidx.activity's `enableEdgeToEdge()`: every version of it, the newest too, sets the bars' colours
 * and the cut-out's mode in code, by calls Android 15 has retired and Google Play reports in each release. Here the
 * theme says both instead (`Theme.Siansa`: see-through bars, and the space beside a camera cut-out used too), so no code
 * has to. Android still puts its own faint shade behind the three navigation buttons, as it did.
 */
fun Window.drawEdgeToEdge(lightStatus: Boolean, lightNavigation: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    WindowCompat.getInsetsController(this, decorView).run {
        isAppearanceLightStatusBars = lightStatus
        isAppearanceLightNavigationBars = lightNavigation
    }
}
