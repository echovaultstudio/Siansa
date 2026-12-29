package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider

/**
 * This phone had Siansa before [StartColours.PHONE]: what's never set is the app's own default ([AppSettings]). For tests
 * of a setting itself; what a new install starts with is [StartSettingsTest]'s.
 */
fun installedBefore() {
    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("settings", Context.MODE_PRIVATE)
        .edit().putString("start_colours", StartColours.BLACK.name).commit()
}
