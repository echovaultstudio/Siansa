package app.siansa.ui

import app.siansa.offline.keep
import app.siansa.data.cover
import app.siansa.data.SavedVibe
import app.siansa.data.pinnedVibes

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Carousel
import app.siansa.data.carouselFor
import app.siansa.data.Mix
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/**
 * The row's title, whoever makes its mixes (issue #1353): the part of the day's own name ("Your morning", set in Vibes)
 * was shown when this phone made them, and "For now" when Siansa Beats did.
 */
internal val FOR_NOW = app.siansa.data.HomeSection.CAROUSEL.label

/** Which carousel mixes are being made right now (selector ids), shared so leaving Home doesn't start them twice. */
private object CarouselBuilding {
    val ids = MutableStateFlow<Set<String>>(emptySet())
}

/**
 * Home's carousel (issue #253): the 3 or 4 mixes set in Vibes for this part of the day ("Your morning":
 * Wake up, Caffeine kick, Mellow morning…), in the row's [look]. They're made one after
 * another the first time Home shows them each day, each leaving out the songs of the ones before.
 */
@Composable
fun HomeCarousel(nav: NavController, aiDown: String?, look: app.siansa.data.HomeLook) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val carousels by graph.carousels.state.collectAsStateWithLifecycle()
    val mixes by graph.mixes.state.collectAsStateWithLifecycle()
    val building by CarouselBuilding.ids.collectAsStateWithLifecycle()
    val hour by produceState(LocalTime.now().hour) {
        while (true) {
            delay(60_000)
            value = LocalTime.now().hour
        }
    }
    LaunchedEffect(Unit) { graph.carousels.all() }
    // Vibes pinned on Dscvr come after the mixes, as an option (issue #339).
    val saved by graph.savedVibes.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.savedVibes.all() }
    val only = rememberOnlyShelf()
    val pinned = pinnedVibes(saved.orEmpty()).map { it.copy(songs = only.keep(it.songs)) }.filter { only == null || it.songs.isNotEmpty() }
    // For this hour and this day of the week (issue #512).
    val found = carouselFor(carousels.orEmpty(), hour, LocalDate.now().dayOfWeek.value)?.takeIf { it.usable.size >= Carousel.MIN }
    if (found == null) {
        if (pinned.isNotEmpty()) HomeLookRow(look, "carousel", "Your vibes", pinned.map { vibeItem(nav, it) })
        return
    }
    val carousel: Carousel = found
    val today = LocalDate.now().toString()
    // Today's mixes as they were made: showing other music in the source filter doesn't make them again (issue #486).
    val made: List<Mix?> = carousel.usable.indices.map { i ->
        val id = "$today-${carousel.selectorFor(i).id}"
        mixes.orEmpty().firstOrNull { it.id == id }?.let { only.keep(it) }
    }

    fun make(index: Int, open: Boolean) {
        val selectorId = carousel.selectorFor(index).id
        if (selectorId in CarouselBuilding.ids.value) return
        aiDown?.let { problem ->
            if (open) launch.notify("AI backend is currently not available :( $problem")
            return
        }
        CarouselBuilding.ids.value += selectorId
        graph.scope.launch {
            try {
                val mix = graph.generator.ensureCarousel(carousel, index)
                if (open) withContext(Dispatchers.Main) { nav.navigate("mix/${mix.id}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Home", "Carousel mix ${carousel.usable[index].name} failed: ${e.message}")
                if (open) withContext(Dispatchers.Main) { launch.notify(e.message ?: "Couldn't make the mix") }
            } finally {
                CarouselBuilding.ids.value -= selectorId
            }
        }
    }

    // The day's mixes, one after another (each leaves out the songs of the ones made before it).
    LaunchedEffect(carousel.id, carousel.version, today, aiDown) {
        if (aiDown != null) return@LaunchedEffect
        val missing = carousel.usable.indices.filter { i -> graph.mixes.get("$today-${carousel.selectorFor(i).id}") == null }
        if (missing.isEmpty() || CarouselBuilding.ids.value.isNotEmpty()) return@LaunchedEffect
        graph.scope.launch {
            for (i in missing) {
                val selectorId = carousel.selectorFor(i).id
                CarouselBuilding.ids.value += selectorId
                try {
                    graph.generator.ensureCarousel(carousel, i)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("Home", "Carousel mix ${carousel.usable[i].name} failed: ${e.message}")
                } finally {
                    CarouselBuilding.ids.value -= selectorId
                }
            }
        }
    }

    // The mixes, then the pinned vibes, as the row's things: one not made yet says so, and a tap makes it.
    // While only downloaded music shows, just the ones made that have some.
    val items = carousel.usable.indices.filter { only == null || made[it] != null }.map { i ->
        val mix = made[i]
        val selector = carousel.selectorFor(i)
        HomeItem(
            selector.id, carousel.usable[i].name,
            when {
                mix != null -> "${mix.songs.size} tracks"
                selector.id in building -> "Making it…"
                aiDown != null -> "AI backend not available :("
                else -> carousel.usable[i].sound
            },
            mix?.songs?.firstOrNull()?.coverArt, tileColors(selector.id.substringBeforeLast("-v") + i),
            open = { if (mix != null) nav.navigate("mix/${mix.id}") else make(i, open = true) },
            // Carries on where the mix was left (issue #269).
            play = mix?.let { { graph.mixResume.play(it) } },
            mosaic = app.siansa.data.albumCovers(mix?.songs.orEmpty()),
            songs = mix?.songs.orEmpty(),
        )
    } + pinned.map { vibeItem(nav, it) }
    HomeLookRow(look, "carousel", FOR_NOW, items)
}

/** A vibe pinned on Dscvr: opens its page, plays its songs (issue #339). */
@Composable
private fun vibeItem(nav: NavController, vibe: SavedVibe): HomeItem {
    val graph = LocalGraph.current
    return HomeItem(vibe.id, vibe.shownTitle, "${vibe.songs.size} tracks", vibe.songs.firstOrNull()?.coverArt, open = { nav.navigate("vibe/${vibe.id}") },
        play = { graph.player.play(vibe.songs) }, mosaic = vibe.songs.map { it.cover }, songs = vibe.songs)
}
