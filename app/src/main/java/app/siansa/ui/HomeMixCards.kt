package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun HeroMix(
    mix: Mix,
    busy: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRegenerate: () -> Unit,
    /** The song Play carries on from, when the mix was left part-way (issue #269). */
    resume: Song? = null,
) {
    // Painted in the look chosen for Home's cards, from the mix's own colours or its first cover.
    val paint = cardPaint(tileColors(mix.selectorId), mix.songs.firstOrNull()?.cover, "heroMix", songIds = mix.songs.map { it.id })
    val white = paint.text
    Box(
        Modifier
            .fillMaxWidth()
            // The gap above it is Home's, from Arrange Home's Spacing: it had its own, whatever the slider said.
            .padding(start = Space.Page, end = Space.Page, top = bareGap())
            .clip(glassCardShape)
            .cardFill(paint, glassCardShape)
            .clickable(onClick = onOpen),
    ) {
        if (paint.glass) GlassBackdrop(mix.songs.firstOrNull()?.cover)
        Column(Modifier.padding(Space.Page)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardPicture(app.siansa.data.albumCovers(mix.songs), null, tileColors(mix.id), mix.title, Modifier.size(104.dp), songIds = mix.songs.map { it.id }, artists = artistLine(mix.songs))
                Spacer(Modifier.width(Space.Page))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mix.aiNamed) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(IconSize.Small), tint = white)
                            Spacer(Modifier.width(Space.Tight))
                        }
                        Text("Today's mix", style = TextStyles.Detail.medium, color = paint.faint)
                    }
                    WholeWordsText(mix.title, TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold), color = white, maxLines = 3)
                    Text(
                        if (resume != null) "${mix.songs.size} tracks · Play carries on from ${resume.title}" else "${mix.songs.size} tracks",
                        style = TextStyles.Small,
                        color = paint.faint,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mix.description.isNotBlank()) {
                Spacer(Modifier.height(Space.Medium))
                Text(mix.description, style = TextStyles.Detail, color = white)
            }
            Spacer(Modifier.height(Space.Medium))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = white, strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onRegenerate) { Icon(Icons.Rounded.Refresh, "Make a new mix", tint = white) }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onShuffle) { Icon(Icons.Rounded.Shuffle, "Shuffle", tint = white) }
                // ⏸ while this mix plays: a tap pauses it, or plays on (#562).
                val graph = LocalGraph.current
                val card = rememberCardPlay(mix.songs)
                RoundPlayButton(card.playing, if (card.playing) "Pause" else "Play", 52.dp, 30.dp, Modifier.testTag("heroPlay")) {
                    if (card.loaded) graph.player.togglePlay() else onPlay()
                }
            }
        }
    }
}

/** Today's mix with Auto update off (issue #776): nothing is made until you ask. */
@Composable
internal fun MakeTodayCard(onMake: () -> Unit) {
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap()).testTag("makeToday")) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today's mix", style = TextStyles.Heading, fontWeight = FontWeight.SemiBold)
                Text("None made yet. Auto update is off in Settings › Mixes › Today's mix and vibes, so it's made when you ask.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Space.Page))
            FilledTonalButton(onClick = onMake) { Text("Make it") }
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

@Composable
fun CoverMosaic(mix: Mix, modifier: Modifier = Modifier) = CoverMosaic(app.siansa.data.albumCovers(mix.songs), modifier)

/**
 * A mix's picture on its own page: the one its card had on Home when it was opened ([MixPictures]: its row's Pictures
 * look, with the cover Siansa Beats drew where that's the look), else four of its covers as before.
 */
@Composable
fun MixPagePicture(mix: Mix, modifier: Modifier = Modifier) {
    val shown = MixPictures.of(mix.id)
    if (shown == null) {
        CoverMosaic(mix, modifier)
        return
    }
    val covers = remember(mix.songs) { app.siansa.data.albumCovers(mix.songs, 6) }
    CardPicture(covers, null, tileColors(mix.id), mix.title, modifier, RoundedCornerShape(Corner.Piece), 600, names = false, style = shown.style.now,
        songIds = remember(mix.songs) { mix.songs.map { it.id } }, artists = remember(mix.songs) { artistLine(mix.songs) }, own = shown.own)
}

/**
 * A mix's page colour (issue #1672): the colour of the picture it shows. The cover Siansa Beats drew, when it shows
 * that ([drawn], its colour); else its covers' own, by the rule its picture is painted by ([pictureGround]) with the same
 * covers and the same fallback, so the page and the picture are one colour. Before, the page took a colour made up from
 * the mix's id, whatever its covers. [mix] null (not read yet): the colour made up from [id].
 */
internal fun mixPageColour(mix: Mix?, id: String, drawn: Color?, mosaic: Boolean = false, tone: (String) -> Color? = ::coverMain): Color {
    if (drawn != null) return drawn
    if (mix == null) return lerp(tileColors(id).first, Color.Black, 0.25f)
    val covers = mixPageCovers(mix, mosaic)
    val paint = pictureGround(null, null, topCover(covers, null), covers.distinct(), tileColors(mix.id), tone)
    return lerp(paint.first, Color.Black, 0.25f)
}

/**
 * The covers a mix's page picture shows (Gitar's review of #1673): with no look kept from Home ([mosaic]), the four the
 * mosaic draws, or the one it shows with fewer than four ([CoverMosaic]); else the six its card picture is made of
 * ([MixPagePicture]).
 */
internal fun mixPageCovers(mix: Mix, mosaic: Boolean): List<String> =
    if (mosaic) app.siansa.data.albumCovers(mix.songs).distinct().let { if (it.size < 4) it.take(1) else it.take(4) }
    else app.siansa.data.albumCovers(mix.songs, 6)

/**
 * The cover a mix's page takes its colour from (issue #1597, the page had the wrong colour): the
 * one Siansa Beats drew, when that's the picture the page shows. Null for any other picture: the page keeps the colour
 * of its kind of mix, which is the one its made-up pictures are drawn in.
 */
internal fun mixPageCover(shown: MixPictures.Shown?): String? = shown?.takeIf { it.style == app.siansa.data.PictureStyle.BEATS }?.own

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
