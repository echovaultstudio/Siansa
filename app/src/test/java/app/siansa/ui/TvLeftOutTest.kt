package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What the owner left off the TV (10 Dec 2026, issue #895: "Dont include them in tv build not needed"): downloads,
 * backups and the sleep timer. The TV's Storage is the phone's page, so its Downloads group is left out there. Issue
 * #1670: the TV's mixes are Siansa Beats' only, so it makes none of its own and its Mixes and Discovery pages say so.
 */
class TvLeftOutTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    @Test fun theTvsStorageHasNoDownloads() {
        val storage = File(ui, "SettingsHub.kt").readText().substringAfter("fun StreamingDataScreen(").substringBefore("SettingsGroup(\"Song cache\")")
        assertTrue("Storage shows Downloads on the TV", storage.contains("if (!tv) DownloadsGroup(nav)"))
    }

    @Test fun theTvMakesNoMixesOfItsOwn() {
        val worker = File(ui.parentFile, "mix/MixWorker.kt").readText()
        val tvStop = worker.indexOf("if (app.siansa.BuildConfig.TV_APP) return Result.success()")
        assertTrue("MixWorker stops on the TV", tvStop > 0)
        assertTrue("…before it makes Today's mix", tvStop < worker.indexOf("ensureToday()"))
        assertTrue("…and the personal mixes", tvStop < worker.indexOf("ensurePersonal("))
    }

    @Test fun theTvsMixesPageHasNoVibes() {
        val hub = File(ui, "SettingsHub.kt").readText()
        val radios = hub.substringAfter("fun RadiosScreen(").substringBefore("SettingsGroup(\"Your cards\")")
        val tvFirst = radios.indexOf("TvHomesMixes(")
        assertTrue("The TV has its own Home's mixes", tvFirst > 0 && radios.indexOf("return@SettingsGroup") > tvFirst)
        assertTrue("…before the phone's Made by", tvFirst < radios.indexOf("\"Made by\""))
        val tv = hub.substringAfter("private fun TvHomesMixes(").substringBefore("\n}\n")
        assertTrue("…without Today's mix and vibes", "vibes" !in tv)
        assertTrue("…without the phone's Smooth run", "phoneSmoothRun" !in tv)
        assertTrue("…with Siansa Beats' switch for mixes", "setBeatsUse(app.siansa.data.BeatsUse.MIXES" in tv)
    }

    @Test fun theTvsDiscoveryHasNoFlow() {
        val discovery = File(ui, "DiscoveryScreen.kt").readText()
        assertTrue(discovery.contains("if (!app.siansa.BuildConfig.TV_APP) SettingsGroup(\"Flow\""))
    }
}
