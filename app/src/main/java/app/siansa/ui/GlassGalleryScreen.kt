package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavController

/** Whether this build shows the gallery: the test builds do, the app people install doesn't. */
internal val glassGalleryShown: Boolean get() = app.siansa.BuildConfig.BUILD_TYPE != "release"

/**
 * Every piece of the glass look on one page (docs/glass/rules.md), for looking them over on a phone as the Design
 * lab's sliders move. Only in test builds ([glassGalleryShown]), opened from the Design lab.
 */
@Composable
fun GlassGalleryScreen(nav: NavController) {
    var sheet by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf(false) }
    Screen(title = "Glass gallery", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Section),
        ) {
            GlassType {
                GlassGalleryControls(onSheet = { sheet = true }, onDialog = { dialog = true })
                GlassGalleryStates()
            }
        }
    }
    if (sheet) GlassType {
        GlassSheet(onDismiss = { sheet = false }) {
            Column(Modifier.padding(horizontal = Space.Page)) {
                GlassRow("Play next", null, onClick = { sheet = false })
                GlassRow("Add to playlist", null, onClick = { sheet = false })
                GlassRow("Download", "For listening without a connection", onClick = { sheet = false })
            }
        }
    }
    if (dialog) GlassType {
        GlassDialog("Remove download?", GALLERY_DIALOG, "Remove", onConfirm = { dialog = false }, onDismiss = { dialog = false }, removes = true)
    }
}

private val GALLERY_SORTS = listOf("Name", "Recently added", "Most played")
private const val GALLERY_DIALOG = "It stays in your library. It just won't play without a connection."

/** The pieces you press and read, each under its name, with long words where they could be cut off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlassGalleryControls(onSheet: () -> Unit = {}, onDialog: () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var chips by remember { mutableStateOf(setOf(1)) }
    var sort by rememberSaveable { mutableStateOf(GALLERY_SORTS[1]) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
        Piece("Top bar") {
            GlassTopBar("Neo-Classical Downtempo With Field Recordings", onBack = {}) {
                IconButton(onClick = {}) { Icon(Icons.Rounded.MoreVert, "More", tint = LocalContentColor.current) }
            }
        }
        Piece("Search box") { GlassSearchField(query, { query = it }, "Songs, albums, artists", Modifier.testTag("gallerySearch")) }
        Piece("Chips") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                listOf("All", "Downloaded", "Liked").forEachIndexed { i, name ->
                    GlassChip(name, on = i in chips, icon = if (i == 1) Icons.Rounded.Download else null) { chips = if (i in chips) chips - i else chips + i }
                }
            }
        }
        Piece("Choice bar") { GlassPickBar(sort, GALLERY_SORTS, { it }, Modifier.testTag("galleryPick"), { "galleryPick-$it" }) { sort = it } }
        Piece("Buttons") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                GlassPlay(playing = false, description = "Play") {}
                GlassButton("Shuffle", Icons.Rounded.Shuffle) {}
                GlassButton("Sheet", null, onClick = onSheet)
                GlassButton("Dialog", null, onClick = onDialog)
            }
        }
        Piece("Rows") {
            Column {
                GlassRow("Movement 6", "Floating Points") { Text("8:51", style = TextStyles.Small, color = glassSecondLine) }
                GlassRow("A Song With A Name Far Too Long To Fit On One Line Of Any Phone", "Jon Hopkins", playing = true) { Text("5:37", style = TextStyles.Small, color = glassSecondLine) }
            }
        }
    }
}

/** The pieces that say something: a dialog, messages, the empty page and the loading shapes. */
@Composable
internal fun GlassGalleryStates() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
        Piece("Dialog") { GlassDialogBody("Remove download?", GALLERY_DIALOG, "Remove", onConfirm = {}, onDismiss = {}, removes = true) }
        Piece("Messages") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                GlassMessage("Added to Night drive", NoticeTone.DONE, action = "Undo")
                GlassMessage("Last.fm didn't answer", NoticeTone.PROBLEM)
            }
        }
        Piece("Empty page") { GlassEmpty(Icons.Rounded.LibraryMusic, "Nothing here yet", "Songs you like show up here.", button = "Find music") }
        Piece("Loading") { GlassLoadingRows(3) }
    }
}

@Composable
private fun Piece(name: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        Text(name.uppercase(), style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold, color = glassSecondLine)
        content()
    }
}
