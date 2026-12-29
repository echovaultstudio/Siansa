package app.siansa

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import app.siansa.data.StartColours

/**
 * Runs the emulator tests on a phone that had Siansa before [StartColours.PHONE]: they walk pages, rows and blends by the
 * app's own defaults, which a new install's start changes (Home's order and hidden rows, the Floating bar).
 * What a new install starts with is checked by StartSettingsTest. The showcase's pictures (ShowcaseTest) do show it: they
 * are what someone who installs Siansa today sees.
 */
class SiansaTestRunner : AndroidJUnitRunner() {
    private var showcase = false

    // Before the app is made: the arguments are there first.
    override fun onCreate(arguments: Bundle?) {
        showcase = arguments?.getString("showcase") == "true"
        super.onCreate(arguments)
    }

    override fun callApplicationOnCreate(app: Application) {
        if (showcase) return super.callApplicationOnCreate(app)
        val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (settings.all.isEmpty()) settings.edit().putString("start_colours", StartColours.BLACK.name).commit()
        super.callApplicationOnCreate(app)
    }
}
