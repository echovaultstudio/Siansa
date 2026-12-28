package app.siansa.ui

import app.siansa.offline.keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.PictureStyle
import app.siansa.log.AppLog
import app.siansa.mix.CardRow
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.timeListRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The lists On this day shows with [s], from the phone's [card]: those its cog leaves on; none without a history that far back. */
internal fun memoriesOf(card: TimeCard?, s: AppSettings): List<TimeCardList> =
    if (!s.navidromeReady) emptyList() else OnThisDay.lists(card, OnThisDay.hasHistory(s), OnThisDay.hidden(s.onThisDayHidden))

/** Plays one of the look back lists, or your top songs: read from the phone's library first. */
internal fun AppGraph.playTimeList(list: TimeCardList) {
    scope.launch(Dispatchers.Main) {
        val songs = withContext(Dispatchers.IO) { onlyShelf().keep(library.songs(list.songIds)) }
        if (songs.isEmpty()) return@launch
        StartedList.started(timeListRoute(list.kind), songs)
        player.play(songs)
    }
}

/** The card of [day] was opened or played: it isn't new any more. */
private fun AppGraph.memorySeen(list: TimeCardList, day: String?) {
    if (day == null || !OnThisDay.isNew(list) || settings.current.onThisDaySeen == day) return
    AppLog.i("Home", "On this day: today's card seen")
    settings.save(settings.current.copy(onThisDaySeen = day))
}

/** Each of [day]'s [lists] as a card, its picture as [pictures] says: a tap opens its page, held it plays. */
@Composable
private fun memoryItems(nav: NavController, day: String?, lists: List<TimeCardList>, pictures: PictureStyle): List<HomeItem> {
    val graph = LocalGraph.current
    val seen = OnThisDay.seen(graph.settings.state.collectAsStateWithLifecycle().value.onThisDaySeen, day)
    return remember(nav, day, lists, pictures, seen) {
        lists.map { list ->
            OnThisDay.item(list, pictures, seen, open = { graph.memorySeen(list, day); nav.navigate(timeListRoute(list.kind)) }, play = { graph.memorySeen(list, day); graph.playTimeList(list) })
        }
    }
}

/** [day]'s [lists] as Home's [row] has them, with the covers Siansa Beats drew where it made them. */
@Composable
internal fun OnThisDayRow(nav: NavController, title: String, day: String?, lists: List<TimeCardList>, row: CardRow) =
    MemoryCards(title, memoryItems(nav, day, lists, row.picture), row, OnThisDay.byBeats(lists))

/**
 * On this day's cards ([items], made for [row]'s Pictures) as its row draws them. [beats]: Siansa Beats made them, so
 * they come with the covers it drew, unless the row's Pictures are one of On this day's own two ([OnThisDay.drawnByBeats]).
 */
@Composable
internal fun MemoryCards(title: String, items: List<HomeItem>, row: CardRow, beats: Boolean) =
    BeatsPictures(drawn = OnThisDay.drawnByBeats(beats, row.picture)) { HomeLookRow(row.look, "on-this-day", title, items) }

/** On this day on the Portal: the cards Home's row has, as the Portal's tiles. Brought up to date here too, as the row may be off Home. */
@Composable
internal fun portalMemories(nav: NavController): List<CrateRecord> {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val card by graph.timeCards.card.collectAsStateWithLifecycle(initialValue = graph.timeCards.current)
    // And once the library is there: the lists are made from it.
    val library by graph.library.status.collectAsStateWithLifecycle()
    LaunchedEffect(library != null) { withContext(Dispatchers.IO) { runCatching { graph.timeCards.refresh() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it } } }
    val only = rememberOnlyShelf()
    return memoryItems(nav, card?.day, memoriesOf(card?.let { only.keep(it) }, settings), PictureStyle.AUTO).map(::recordOf)
}

/** [item] as a tile of the Portal's rows. */
internal fun recordOf(item: HomeItem): CrateRecord =
    CrateRecord(key = item.key, name = item.title, caption = item.subtitle, covers = item.mosaic, songs = item.songs, onOpen = item.open, colors = item.colors, own = item.own, onPlay = item.play)
