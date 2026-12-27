package app.siansa

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import app.siansa.data.StartColours

/**
 * Runs the emulator tests on a phone that had Siansa before [StartColours.PHONE]: they walk pages, rows and blends by the
 * app's own defaults, which a new install's start changes (Home's hidden rows, no blends with Untouched playback on).
 * What a new install starts with is checked by StartSettingsTest.
 */
class SiansaTestRunner : AndroidJUnitRunner() {
    override fun callApplicationOnCreate(app: Application) {
        val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (settings.all.isEmpty()) settings.edit().putString("start_colours", StartColours.BLACK.name).commit()
        super.callApplicationOnCreate(app)
    }
}
