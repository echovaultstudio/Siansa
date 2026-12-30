package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import app.siansa.data.picture
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.siansa.data.Mix
import app.siansa.data.NoVibe
import app.siansa.data.Selector
import app.siansa.data.cover
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Makes a new Today's mix, beside its hero's Play; turning while one is being made. */
@Composable
internal fun NewMixButton(busy: Boolean, onClick: () -> Unit) {
    val ink = androidx.compose.material3.LocalContentColor.current
    if (busy) Box(Modifier.size(IconSize.TapArea), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(IconSize.Normal), color = ink, strokeWidth = 2.dp) }
    else IconButton(onClick = onClick, modifier = Modifier.testTag("newMix")) { Icon(Icons.Rounded.Refresh, "Make a new mix", tint = ink) }
}

/** The settings page of Today's mix: the vibes are on it only while this phone makes the mix from them. */
internal fun todaysMixPage(byBeats: Boolean): String = if (byBeats) "Today's mix" else "Today's mix and vibes"

/** Today's mix with Auto update off (issue #776): nothing is made until you ask. */
@Composable
internal fun MakeTodayCard(byBeats: Boolean = false, onMake: () -> Unit) {
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap()).testTag("makeToday")) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today's mix", style = TextStyles.Heading, fontWeight = FontWeight.SemiBold)
                Text("None made yet. Auto update is off in Settings › Mixes › ${todaysMixPage(byBeats)}, so it's made when you ask.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Space.Page))
            FilledTonalButton(onClick = onMake) { Text("Make it") }
        }
    }
}

/**
 * Today's mix with no vibe to make it from: the hour's vibe is off, which [onTurnOn] turns on, or none is set for the
 * hour, and [onVibes] opens their page.
 */
@Composable
internal fun NoVibeCard(none: NoVibe, onTurnOn: (Selector) -> Unit, onVibes: () -> Unit) {
    val off = none.off
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap()).testTag("noVibe")) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        none.allOff -> "Your vibes are off"
                        off != null -> "${off.name} is off"
                        else -> "No vibe for this hour"
                    },
                    style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        off == null -> "Today's mix is made from the vibe set for the time of day, and none is on for now."
                        none.allOff -> "Turn on ${off.name}, the one for now, to get Today's mix. The others are in Settings › Mixes › Today's mix and vibes."
                        else -> "Turn it on to get Today's mix now."
                    },
                    style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Space.Page))
            if (off != null) FilledTonalButton(onClick = { onTurnOn(off) }) { Text("Turn on") }
            else FilledTonalButton(onClick = onVibes) { Text("Open vibes") }
        }
    }
}

@Composable
internal fun BuildingCard() {
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap())) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp))
            Spacer(Modifier.width(Space.Page))
            Text("Picking today's mix…", style = TextStyles.Body)
        }
    }
}

/**
 * A mix's picture on its own page: the one its card had on Home when it was opened ([MixPictures]: its row's Pictures
 * look, with the cover Siansa Beats drew where that's the look, its name on it as there: [mixPageNamed]), else four of its
 * covers as before.
 */
@Composable
fun MixPagePicture(mix: Mix, modifier: Modifier = Modifier) {
    val shown = MixPictures.of(mix.id)
    val covers = remember(mix.songs) { app.siansa.data.albumCovers(mix.songs, FACE_COVERS) }
    MixPicture(mix.id, mix.title, covers, shown, modifier, RoundedCornerShape(Corner.Piece), px = 600, named = mixPageNamed(shown),
        songIds = remember(mix.songs) { mix.songs.map { it.id } }, artists = remember(mix.songs) { artistLine(mix.songs) })
}

/** The picture of the mix [id] wherever it's not a card of Home's: its page's, and Your Library's. [shown] null: four of its [covers]. */
@Composable
internal fun MixPicture(
    id: String, title: String, covers: List<String?>, shown: MixPictures.Shown?, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, px: Int, named: Boolean,
    songIds: List<String> = emptyList(), artists: String = "",
) {
    if (shown == null) CoverMosaic(covers, modifier)
    else CardPicture(covers, null, tileColors(id), title, modifier, shape, px, names = named, style = shown.style.now, songIds = songIds, artists = artists, own = shown.own)
}

/**
 * A mix's page colour (issue #1672): the colour of the picture it shows. The cover Siansa Beats drew, when it shows
 * that ([drawn], its colour); else its covers' own, by the rule its picture is painted by ([pictureGround]) with the same
 * covers and the same fallback, so the page and the picture are one colour. Before, the page took a colour made up from
 * the mix's id, whatever its covers. [mix] null (not read yet): the colour made up from [id].
 */
internal fun mixPageColour(mix: Mix?, id: String, drawn: Color?, mosaic: Boolean = false, tone: (String) -> Color? = ::coverMain): Color {
    if (drawn != null) return drawn
    if (mix == null) return CoverPaint.page(tileColors(id).first)
    val covers = mixPageCovers(mix, mosaic)
    val paint = pictureGround(null, topCover(covers, null), covers.distinct(), tileColors(mix.id), tone)
    return CoverPaint.page(paint.first)
}

/**
 * The colours of the picture a mix's page shows, for its background on Aura: the main one ([mixPageColour]'s) and up to
 * two more of the covers' own unlike it; a mix without covers has its own two. Null where no cover has a colour known.
 */
internal fun mixPageTones(mix: Mix, mosaic: Boolean = false, tone: (String) -> Color? = ::coverMain): CoverTones? {
    val covers = mixPageCovers(mix, mosaic).distinct()
    if (covers.isEmpty()) return tonesOf(tileColors(mix.id))
    val mains = covers.mapNotNull(tone)
    if (mains.isEmpty()) return null
    val main = pictureColors(topCover(covers, null), covers, tileColors(mix.id), tone).first
    val others = mains.fold(listOf<Color>()) { found, c ->
        if ((found + main).all { CoverPaint.hueApart(CoverPaint.hueOf(it), CoverPaint.hueOf(c)) >= MIX_HUE_APART }) found + c else found
    }
    return CoverTones(main, main, others.take(CoverTones.OTHERS))
}

/** [mixPageTones] once every cover of [mix]'s picture has been read, so the page's colours come in together; null before. */
@Composable
internal fun rememberMixPageTones(mix: Mix?, mosaic: Boolean): CoverTones? {
    if (mix == null) return null
    val covers = remember(mix, mosaic) { mixPageCovers(mix, mosaic).distinct() }
    val read = covers.map { id -> androidx.compose.runtime.key(id) { rememberCoverTones(id) } }
    return remember(mix, mosaic, read) {
        if (read.any { it == null }) null
        else mixPageTones(mix, mosaic) { id -> read[covers.indexOf(id)]?.main?.takeIf { it != Color.Unspecified } }
    }
}

/** Two covers' colours this far apart in hue (degrees) are two colours on their mix's page. */
private const val MIX_HUE_APART = 25.0

/**
 * The covers a mix's page picture shows (Gitar's review of #1673): with no look kept from Home ([mosaic]), the four the
 * mosaic draws, or the one it shows with fewer than four ([CoverMosaic]); else the six its card picture is made of
 * ([MixPagePicture]).
 */
internal fun mixPageCovers(mix: Mix, mosaic: Boolean): List<String> =
    if (mosaic) app.siansa.data.albumCovers(mix.songs).distinct().let { if (it.size < 4) it.take(1) else it.take(4) }
    else app.siansa.data.albumCovers(mix.songs, FACE_COVERS)

/**
 * The cover a mix's page takes its colour from (issue #1597, the page had the wrong colour): the
 * one Siansa Beats drew, when that's the picture the page shows. Null for any other picture: the page keeps the colour
 * of its kind of mix, which is the one its made-up pictures are drawn in.
 */
internal fun mixPageCover(shown: MixPictures.Shown?): String? = shown?.takeIf { it.style == app.siansa.data.PictureStyle.BEATS }?.own

/**
 * Whether a mix's page has its name on its cover, as its card had, and so no title under it: in Siansa Beats' large letters
 * ([BeatsName]), unless its row has the names under the pictures. Every other picture has the title under it, and so has a
 * cover those letters don't go on (a name Siansa Beats has none for, or an older Siansa Beats).
 */
internal fun mixPageNamed(shown: MixPictures.Shown?): Boolean = shown?.named == true && app.siansa.net.BeatsCovers.canName(mixPageCover(shown))

/** Four of [covers] in a square, two by two (one when there are fewer than four). */
@Composable
fun CoverMosaic(covers: List<String?>, modifier: Modifier = Modifier) {
    @Suppress("NAME_SHADOWING") val covers = covers.filterNotNull().distinct().take(4)
    if (covers.size < 4) {
        Cover(covers.firstOrNull(), 300, modifier)
        return
    }
    Column(modifier) {
        for (row in 0 until 2) {
            Row(Modifier.weight(1f)) {
                for (col in 0 until 2) {
                    val shape = RoundedCornerShape(
                        topStart = if (row == 0 && col == 0) Corner.Piece else 0.dp,
                        topEnd = if (row == 0 && col == 1) Corner.Piece else 0.dp,
                        bottomStart = if (row == 1 && col == 0) Corner.Piece else 0.dp,
                        bottomEnd = if (row == 1 && col == 1) Corner.Piece else 0.dp,
                    )
                    Cover(covers[row * 2 + col], 150, Modifier.weight(1f).fillMaxSize(), shape)
                }
            }
        }
    }
}

/** Roll the dice (issue #347): whether it's rolling, how many rolls so far (for the die's tumble) and [roll]. */
@Stable
internal class DiceRoller {
    var rolling by mutableStateOf(false)
    var rolls by mutableIntStateOf(0)
    internal var start: () -> Unit = {}

    /** Plays a song from your library you've never played, straight away. Nothing while a roll is under way. */
    fun roll() = start()
}

/** [DiceRoller] for Home's menu (issue #872): the die tumbles in the menu button while it rolls. */
@Composable
internal fun rememberDice(): DiceRoller {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val dice = remember { DiceRoller() }
    dice.start = start@{
        if (dice.rolling) return@start
        if (graph.connection.current.offline) {
            launch.notify("You're offline: rolling the dice needs the server")
            return@start
        }
        dice.rolling = true
        dice.rolls++
        buzz.tick()
        scope.launch {
            try {
                val song = graph.dice.roll()
                if (song == null) launch.notify("No songs you haven't played turned up")
                else {
                    graph.player.play(listOf(song))
                    launch.notify("Rolled: ${song.title}" + if (song.artist.isNotBlank()) " – ${song.artist}" else "")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Dice", "Couldn't roll: ${e.message}")
                launch.notify("Couldn't roll the dice: ${e.message}")
            } finally {
                dice.rolling = false
            }
        }
    }
    return dice
}

/**
 * The line under a Made for you tile (issue #338): the track count once the mix is made, otherwise what a
 * tap does ([prompt]) or why it can't be made now. Never the mix's description: that's on its own page.
 */
internal fun madeForYouCaption(trackCount: Int?, aiDown: Boolean, prompt: String): String = when {
    trackCount != null -> if (trackCount == 1) "1 track" else "$trackCount tracks"
    aiDown -> "AI backend not available :("
    else -> prompt
}
