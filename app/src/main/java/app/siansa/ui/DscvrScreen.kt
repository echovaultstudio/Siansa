package app.siansa.ui

import app.siansa.offline.keep
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.SavedVibe
import app.siansa.log.AppLog
import app.siansa.mix.MixOffer
import app.siansa.mix.VibeTuning
import app.siansa.mix.FlowMood
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dscvr's mark (issue #339): the sparkle of stars that phones use for AI, one large four-pointed star with two
 * small ones. Drawn rather than taken from the icon set, so it stays apart from the small "AI named" mark.
 */
val DscvrStars: ImageVector by lazy {
    ImageVector.Builder("DscvrStars", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) { sparkle(10.5f, 13.5f, 8.5f) }
        path(fill = SolidColor(Color.Black)) { sparkle(19f, 5f, 3.6f) }
        path(fill = SolidColor(Color.Black)) { sparkle(19.5f, 18.5f, 2.4f) }
    }.build()
}

/** A four-pointed star around ([cx], [cy]) with points [r] out, its sides curving in. */
private fun androidx.compose.ui.graphics.vector.PathBuilder.sparkle(cx: Float, cy: Float, r: Float) {
    val k = r * STAR_WAIST
    moveTo(cx, cy - r)
    quadTo(cx + k, cy - k, cx + r, cy)
    quadTo(cx + k, cy + k, cx, cy + r)
    quadTo(cx - k, cy + k, cx - r, cy)
    quadTo(cx - k, cy - k, cx, cy - r)
    close()
}

/** How far the star's sides bow in: 0 is a thin cross, 0.5 a plain diamond. */
private const val STAR_WAIST = 0.22f

/** A vibe being made, so the buttons show it's busy even after leaving the page and coming back. */
private object VibeMaking {
    val busy = MutableStateFlow(false)
}

/**
 * Makes a vibe in the background and opens its page when it's ready (issue #339): from [words] (the AI's plan,
 * or the words searched as they are) and the mood and picks in [with]; with no words, from those alone. Shared
 * by Flow and Search's "Make a vibe from …". [notify] shows what went wrong; [onMade] runs once its page is open.
 */
internal fun makeVibe(
    graph: app.siansa.AppGraph,
    nav: NavController,
    notify: (String) -> Unit,
    words: String,
    with: VibeTuning,
    onMade: (SavedVibe) -> Unit = {},
) {
    if (VibeMaking.busy.value) return
    VibeMaking.busy.value = true
    graph.scope.launch {
        try {
            val plan = graph.generator.vibePlan(words, with)
            // A typed vibe starts from the AI's own sounds; the mood and the sounds and genres picked go over them.
            val start = if (words.isBlank()) with else FlowMood.over(VibeTuning.start(plan.steering, emptyList()), with)
            val songs = graph.generator.vibeSongs(plan.query, plan.steering, start)
            val saved = graph.savedVibes.save(
                SavedVibe(
                    id = "",
                    text = words.trim(),
                    title = plan.title,
                    description = plan.description,
                    songs = songs,
                    madeAt = System.currentTimeMillis(),
                    query = plan.query,
                    steered = plan.steering,
                    tuning = start,
                    ai = plan.ai,
                ),
            )
            AppLog.i("Vibe", "Made \"${saved.title}\" (${songs.size} songs)")
            withContext(Dispatchers.Main) {
                nav.navigate("vibe/${saved.id}")
                onMade(saved)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Vibe", "Couldn't make the vibe: ${e.message}")
            withContext(Dispatchers.Main) { notify(e.message ?: "Couldn't make the vibe") }
        } finally {
            VibeMaking.busy.value = false
        }
    }
}

/** True while a vibe is being made. */
@Composable
internal fun vibeMakingBusy(): Boolean = VibeMaking.busy.collectAsStateWithLifecycle().value

/**
 * Flow (issue #339, renamed in #369; the mood pad): say what you want to hear, or shape
 * it: drag the pad's dot for the mood, pick sounds and genres with +, choose whose music. The page takes the mood's
 * colour, and the arrow beside the words makes the vibe and plays it. Recent vibes below (the last five, plus
 * pinned ones), each one tap from playing again, and each can be renamed or deleted.
 */
@Composable
fun DscvrScreen(nav: NavController, top: Dp? = null) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val aiProblem = rememberAiProblem()
    val flow = graph.flow
    // What's set lives with the mix (FlowMix), so it's still here after a look at another tab, and steers a mix playing.
    val text by flow.text.collectAsStateWithLifecycle()
    val tuning by flow.tuning.collectAsStateWithLifecycle()
    val steering by flow.steering.collectAsStateWithLifecycle()
    val player by graph.player.state.collectAsStateWithLifecycle()
    val mix = flow.live(player)
    val hold = remember { MoodHold() }
    val look = rememberMoodLook(tuning, hold)
    val vibes by graph.savedVibes.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.savedVibes.all() }
    var renaming by remember { mutableStateOf<SavedVibe?>(null) }

    // One player: nothing of Flow's own stands in the mini player's place. The arrow beside the
    // words starts the mix, with or without words, and puts the keyboard away.
    val focus = LocalFocusManager.current

    renaming?.let { vibe ->
        RenameVibeDialog(vibe, onDismiss = { renaming = null }) { name ->
            renaming = null
            graph.scope.launch { graph.savedVibes.rename(vibe.id, name) }
        }
    }

    val flowState = androidx.compose.foundation.lazy.rememberLazyListState()
    OnTabTappedAgain("dscvr") { flowState.animateScrollToItem(0) }
    ListScrollBox(flowState, Modifier.fillMaxSize().testTag("flowPage"), top = top) {
        MoodGlow(look)
        LazyColumn(
            state = flowState,
            // As the Portal's Create a Vibe it begins under the Portal's title, [top] high, which is its own.
            modifier = Modifier.fillMaxSize().then(if (top != null) Modifier.belowHeader(top) else Modifier.statusBarsPadding()).aboveKeyboard().underHeader(flowState),
            contentPadding = PaddingValues(top = if (top != null) Space.Tight else Space.Page, bottom = bottomBarPadding(Space.Section)),
        ) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Small)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (top == null) Text("Create a Vibe", style = TextStyles.Headline, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f).testTag("flowTitle"))
                        else Spacer(Modifier.weight(1f))
                        if (aiProblem == null) {
                            TextButton(onClick = { flow.reset() }, enabled = !tuning.isNeutral || text.isNotEmpty(), modifier = Modifier.testTag("flowReset")) {
                                Text("Reset")
                            }
                        }
                    }
                    // While its mix plays, the page says so: what's moved here changes what comes next.
                    if (mix != null) {
                        Text(
                            flowLiveLine(mix.name, steering),
                            style = TextStyles.Small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = Space.Small).testTag("flowLive"),
                        )
                    }
                }
            }
            if (aiProblem != null) {
                // Nothing to shape while the sound search can't be reached: it would only make an empty vibe.
                item(key = "problem") { AiUnavailable(aiProblem, Modifier.padding(horizontal = Space.Page, vertical = Space.Medium)) }
            } else {
                item(key = "ask") {
                    val making by flow.making.collectAsStateWithLifecycle()
                    AskPill(
                        text, onText = { flow.text.value = it }, look = look, busy = making,
                        onGo = { focus.clearFocus(); flow.play(launch::notify) }, modifier = Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Small),
                    )
                }
                item(key = "shape") {
                    // The dot moving only sets what's shown; a finger lifted, a pick or Artists changed also steers a mix playing.
                    MoodShaper(
                        tuning, look, hold,
                        onChange = { flow.set(it, settled = false) },
                        onSettled = { flow.set(flow.tuning.value, settled = true) },
                        // Says right under the pad that it also steers a vibe that's playing.
                        padNote = FLOW_PAD_NOTE,
                        modifier = Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Medium),
                    )
                }
            }
            val recent = vibes.orEmpty()
            if (recent.isNotEmpty()) {
                item(key = "recent-title") { SectionTitle("Your vibes") }
                items(recent, key = { "vibe-" + it.id }) { vibe ->
                    VibeRow(
                        vibe,
                        onOpen = { nav.navigate("vibe/${vibe.id}") },
                        onPin = { graph.scope.launch { graph.savedVibes.setPinned(vibe.id, !vibe.pinned) } },
                        onRename = { renaming = vibe },
                        onDelete = {
                            AppLog.i("Vibe", "Deleted \"${vibe.shownTitle}\"")
                            graph.scope.launch { graph.savedVibes.remove(vibe.id) }
                        },
                    )
                }
            }
        }
    }
}

/** Right under Flow's pad. */
internal const val FLOW_PAD_NOTE = "Drag while it plays to change the vibe."

/** Under Flow's title while its mix plays: which mix the page is steering. */
internal fun flowLiveLine(name: String, steering: Boolean): String =
    "Playing “$name”. " + if (steering) "Changing what comes next…" else "Move anything here to change what comes next."

/**
 * The mood's colour glowing down from the top of the page, behind everything: all of it at the top, none at its end,
 * on [GlassBar.colour]'s curve in many dithered steps under the same grain as the title bar's wash, so it shows no
 * lines (a plain radial fade did).
 */
@Composable
private fun MoodGlow(look: MoodLook) {
    val dark = darkPage()
    Box(Modifier.fillMaxWidth().height(MOOD_GLOW).testTag("moodGlow")) {
        GlassWash(if (dark) look.deep else look.colour, MOOD_GLOW, amount = { if (dark) 0.85f else 0.22f })
    }
}

private val MOOD_GLOW = 320.dp

/**
 * "Or say it" (issue #369): the words for a vibe in one pill, and the round arrow at its end that plays the vibe, as
 * does the keyboard's Go. The arrow is how a vibe starts, with words or with only the mood and picks.
 */
@Composable
private fun AskPill(text: String, onText: (String) -> Unit, look: MoodLook, busy: Boolean, onGo: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(glassBoxFill)
            .glassBoxEdge(CircleShape)
            .padding(start = Space.Medium, end = Space.Tight, top = Space.Tight, bottom = Space.Tight)
            .testTag("auraBox"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Icon(DscvrStars, null, tint = look.colour, modifier = Modifier.size(IconSize.Normal))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text("Or say it: rainy Sunday, need to focus…", style = TextStyles.Body, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = text,
                onValueChange = { onText(it.take(200)) },
                singleLine = true,
                textStyle = TextStyles.Body.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (!busy) onGo() }),
                modifier = Modifier.fillMaxWidth().testTag("auraField"),
            )
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(look.colour)
                .clickable(enabled = !busy, onClickLabel = "Play this vibe", role = androidx.compose.ui.semantics.Role.Button, onClick = onGo)
                .testTag("auraGo"),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = look.ink, strokeWidth = 2.dp) // spacing: exact
            else Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Play this vibe", tint = look.ink, modifier = Modifier.size(IconSize.Normal))
        }
    }
}

/**
 * A recent vibe: tap to open it, the pin to show it on Home (as an option, issue #339), and ⋮ to rename or
 * delete it (issue #369).
 */
@Composable
private fun VibeRow(vibe: SavedVibe, onOpen: () -> Unit, onPin: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val colors = tileColors(vibe.text.ifEmpty { vibe.title })
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = Space.Page, end = Space.Tight, top = Space.Small, bottom = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GeneratedCover(vibe.shownTitle, colors, Modifier.size(48.dp).clip(RoundedCornerShape(Corner.Piece)))
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f)) {
            Text(vibe.shownTitle, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(vibe.text.takeIf { it.isNotEmpty() }?.let { "“$it”" }, "${vibe.songs.size} songs").joinToString(" · "),
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPin) {
            Icon(
                if (vibe.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                if (vibe.pinned) "Unpin from Home" else "Pin to Home",
                tint = if (vibe.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            MoreButton("More", { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/** Gives a vibe a name of your own (issue #369); an empty name goes back to the one it was made with. */
@Composable
internal fun RenameVibeDialog(vibe: SavedVibe, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember(vibe.id) { mutableStateOf(vibe.shownTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename vibe") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("renameVibe"),
                shape = FieldShape.Line,
            )
        },
        confirmButton = { TextButton(onClick = { onRename(name) }) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * A vibe from Dscvr (issue #339): its songs under the dock every list has. Its + has the rest: saving, pinning, the mood
 * pad to shape it again, renaming and deleting.
 */
@Composable
fun VibeScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    val vibes by graph.savedVibes.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.savedVibes.all() }
    val vibe = vibes?.firstOrNull { it.id == id }
    var tuning by remember(id) { mutableStateOf<VibeTuning?>(null) }
    var tuneOpen by rememberSaveable { mutableStateOf(false) }
    // What this mix's own songs have to offer: its sounds for the dials, and each song's place on the pad.
    var offer by remember(id) { mutableStateOf<MixOffer?>(null) }
    val songIds = vibe?.songs?.map { it.id }
    LaunchedEffect(songIds, tuneOpen) {
        val v = vibe ?: return@LaunchedEffect
        if (!tuneOpen || v.songs.isEmpty()) return@LaunchedEffect
        offer = graph.generator.mixOffer(v.songs)
    }
    var retuning by remember { mutableStateOf(false) }
    var tuneJob by remember { mutableStateOf<Job?>(null) }
    // Why the mix couldn't be made again: said in the sheet, which covers the page's own messages.
    var problem by remember { mutableStateOf<String?>(null) }
    // What's picked: the AI's own sounds and mine, never a fixed list (picked with +, 15 Nov).
    val shown = tuning ?: vibe?.tuning ?: VibeTuning()
    val hold = remember { MoodHold() }
    val look = rememberMoodLook(shown, hold)
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if (renaming && vibe != null) {
        RenameVibeDialog(vibe, onDismiss = { renaming = false }) { name ->
            renaming = false
            scope.launch { graph.savedVibes.rename(vibe.id, name) }
        }
    }
    if (deleting && vibe != null) {
        DeleteVibeDialog(vibe.shownTitle, onDismiss = { deleting = false }) {
            deleting = false
            AppLog.i("Vibe", "Deleted \"${vibe.shownTitle}\"")
            // The app's own scope: the page is gone before it's done.
            graph.scope.launch { graph.savedVibes.remove(vibe.id) }
            nav.back()
        }
    }

    fun retune(with: VibeTuning) {
        val v = vibe ?: return
        // Only the last dials count: a search still running for earlier ones neither saves its songs nor says it failed.
        tuneJob?.cancel()
        problem = null
        retuning = with.set != v.tuning.set
        if (!retuning) return  // the same dials set the same: nothing to search again
        tuneJob = scope.launch {
            try {
                val songs = graph.generator.vibeSongs(v.query, v.steered, with)
                graph.savedVibes.save(v.copy(songs = songs, tuning = with, madeAt = System.currentTimeMillis()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()  // a cancelled request can fail in its own words
                AppLog.w("Vibe", "Couldn't tune \"${v.title}\": ${e.message}")
                val why = e.message ?: "Couldn't tune the vibe"
                if (tuneOpen) problem = why else launch.notify(why)
            } finally {
                // One that was cancelled leaves the wheel to the one after it.
                if (isActive) retuning = false
            }
        }
    }

    val colors = tileColors(vibe?.text?.ifEmpty { vibe.title } ?: id)
    // Its songs on the phone, while only those show; the vibe itself stays whole.
    val only = rememberOnlyShelf()
    val shownSongs = remember(vibe, only) { only.keep(vibe?.songs.orEmpty()) }
    CollectionPage(
        nav = nav,
        title = vibe?.shownTitle ?: if (vibes == null) "" else "Vibe not found",
        color = CoverPaint.page(colors.first),
        songs = if (vibes == null) null else shownSongs,
        wholeSongs = vibe?.songs,
        error = if (vibes != null && vibe == null) "This vibe is no longer kept" else null,
        cover = { m -> GeneratedCover(vibe?.shownTitle ?: "", colors, m) },
        // Its name is on its cover, and Play takes the cover's colour, as every page with a drawn cover.
        showTitle = false,
        coverColour = colors.first,
        // Not before the vibe is read: its colours are its own words'.
        tones = if (vibe != null) tonesOf(colors) else null,
        saveAsPlaylist = true,
        // Among Home's mixes, where the vibes pinned from the Portal are too.
        homePin = vibe?.let {
            PinToggle(it.pinned, CardPinWords.AMONG_MIXES) {
                graph.scope.launch { graph.savedVibes.setPinned(it.id, !it.pinned) }
                launch.notify(if (it.pinned) "Taken off Home" else "Pinned to Home")
            }
        },
        // Shape it again, or rename or delete it (issue #369).
        sheetExtras = if (vibe == null) null else ({ close ->
            VibeActionLines(onShape = { close(); tuneOpen = true }, onRename = { close(); renaming = true }, onDelete = { close(); deleting = true })
        }),
        header = {
            if (vibe != null) {
                Text(vibe.description, style = TextStyles.Detail, textAlign = headAlign())
                Spacer(Modifier.height(Space.Small))
                CollectionByline(
                    null, null, null,
                    listOfNotNull(
                        vibe.text.takeIf { it.isNotEmpty() }?.let { "From “$it”" },
                        "${shownSongs.size} songs",
                        vibe.tuning.summary().takeIf { it.isNotEmpty() },
                    ).joinToString(" · "),
                )
            }
        },
    )
    if (tuneOpen && vibe != null) {
        ShapeSoundSheet(busy = retuning, canReset = !shown.isNeutral, onReset = { shown.cleared().let { tuning = it; retune(it) } }, problem = problem, onDismiss = { tuneOpen = false; problem = null }) {
            // State is written as soon as the dot moves or a pick changes, so reading it then gets the last one.
            MoodShaper(
                shown, look, hold,
                onChange = { tuning = it },
                onSettled = { tuning?.let { retune(it) } },
                dots = offer?.dots.orEmpty(),
                inMix = offer?.sounds.orEmpty(),
            )
        }
    }
}

/** A vibe's own lines in its page's + sheet, after the ones every page has. */
@Composable
internal fun ColumnScope.VibeActionLines(onShape: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    ActionLine(Icons.Rounded.Tune, "Shape your sound", "Its mood, sounds and artists", tag = "vibeShape", more = true, onClick = onShape)
    ActionLine(Icons.Rounded.Edit, "Rename", tag = "vibeRename", onClick = onRename)
    // Set apart at the foot, as a playlist's.
    HorizontalDivider(Modifier.padding(horizontal = Space.Section, vertical = Space.Tight))
    ActionLine(Icons.Rounded.Delete, "Delete vibe", tag = "vibeDelete", onClick = onDelete)
}

/** Asks before a vibe is deleted from its page, as a playlist's does. */
@Composable
private fun DeleteVibeDialog(name: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete “$name”?") },
        text = { Text("The songs stay in your library, and so does any playlist you saved from it.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The mix controls of a vibe's page, as a sheet over its songs, which stay where they are. [shaper] is the pad and its picks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShapeSoundSheet(busy: Boolean, canReset: Boolean, onReset: () -> Unit, problem: String?, onDismiss: () -> Unit, shaper: @Composable () -> Unit) {
    SiansaSheet(onDismiss = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) { ShapeSound(busy, canReset, onReset, problem, shaper) }
    }
}

/**
 * What [ShapeSoundSheet] holds: its heading with Reset, a ring beside it while the mix is made again ([busy]), and the
 * [problem] when it couldn't be.
 */
@Composable
internal fun ShapeSound(busy: Boolean, canReset: Boolean, onReset: () -> Unit, problem: String? = null, shaper: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, bottom = Space.Page).testTag("shapeSoundSheet")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Shape your sound", style = TextStyles.Heading, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            // In the heading's row, so nothing under it moves as it comes and goes.
            if (busy) CircularProgressIndicator(
                Modifier.size(IconSize.Small).semantics { contentDescription = "Making the mix again" }, color = Accent, strokeWidth = 2.dp, // spacing: exact
            )
            TextButton(enabled = canReset, onClick = onReset, modifier = Modifier.testTag("vibeReset")) { Text("Reset") }
        }
        if (problem != null) Text(problem, style = TextStyles.Small, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("shapeProblem"))
        Spacer(Modifier.height(Space.Small))
        shaper()
    }
}
