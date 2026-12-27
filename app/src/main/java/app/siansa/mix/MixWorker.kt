package app.siansa.mix

import app.siansa.net.wordsReady
import app.siansa.net.soundReady
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.siansa.SiansaApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Prepares the day's first mix and today's personal mixes in the background, so they're ready when the app opens. */
class MixWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as SiansaApp).graph
        val settings = graph.settings.current
        // Without AudioMuse the vibe's mix comes from the library (beta #25).
        if (!settings.navidromeReady) return Result.success()
        // Started for this work, the app is still opening its library, and what's made here is made from it.
        withTimeoutOrNull(LIBRARY_OPENS_MS) { graph.library.loaded.first { it } }
        // Home's Time Machine card for today (issue #1341): made once a day; later runs find it ready.
        if (app.siansa.data.HomeSection.entries.any { it.usesTimeCard && it !in settings.homeHidden }) runCatching { graph.timeCards.refresh() }
        // The TV makes no mixes of its own (issue #1670): its mixes are Siansa Beats' only.
        if (app.siansa.BuildConfig.TV_APP) return Result.success()
        // The vibe's mix is an AI mix: only with AudioMuse (issue #486).
        // Only the day's first mix: a new vibe for the hour doesn't replace the one you have (beta testers #37). Made
        // whoever makes the other mixes: Today's mix is Siansa Beats' while it makes it (issue #2025), else the phone's own.
        if (graph.beatsToday.on || MixRules.showsAiMixes(settings.wordsReady)) runCatching { graph.generator.ensureToday() }
        // While Siansa Beats makes Home's other mixes, the phone makes none of them.
        if (settings.beatsReady && settings.beatsFor(app.siansa.data.BeatsUse.MIXES) && app.siansa.net.BeatsSound.mixes.value) return Result.success()
        // Today's personal mixes too (each is made once a day; later runs find them ready).
        MixGenerator.Personal.entries.filter { MixRules.showsPersonal(it, settings.soundReady, settings.phoneSmoothRun) }
            .forEach { kind -> runCatching { graph.generator.ensurePersonal(kind) } }
        return Result.success()
    }

    companion object {
        /** The longest the work waits for the library to be opened: it takes a moment, and one that can't be opened doesn't hold it up. */
        private const val LIBRARY_OPENS_MS = 20_000L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MixWorker>(2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("daily-mixes", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
