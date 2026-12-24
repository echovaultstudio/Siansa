package app.siansa.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.AppSettings
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * A login's own picture: a photo from the phone, or up to two letters on a colour. Changed only in Settings (the
 * picture at the top), and shown wherever the login's round picture is: the top of Settings and Your Library.
 */
internal object PictureLook {
    /** The colours to pick from, by name. "" is Siansa's gradient (the theme's, in other themes), the default. */
    val colours: List<Pair<String, Color>> = listOf(
        "AMBER" to Color(0xFFA85F00),
        "VIOLET" to Color(0xFF6A4FD8),
        "BLUE" to Color(0xFF2F6BD0),
        "TEAL" to Color(0xFF13786F),
        "GREEN" to Color(0xFF2E7D46),
        "PINK" to Color(0xFFB8336A),
        "RED" to Color(0xFFC0362E),
    )

    /** Every colour's words for a screen reader. */
    fun colourName(name: String): String = if (name.isBlank()) "Siansa" else name.lowercase().replaceFirstChar { it.uppercase() }

    /** The saved colour by [name], or null for the default gradient (also for a name no longer offered). */
    fun colour(name: String): Color? = colours.firstOrNull { it.first == name }?.second

    /** At most two letters or digits, in capitals: what may be saved as the picture's letters. */
    fun cleanLetters(typed: String): String = typed.filter { it.isLetterOrDigit() }.uppercase().take(MAX_LETTERS)  // uppercase first: ß becomes SS

    /** The letters to draw: the saved ones, else the user name's first letter, else "M" (as before there was a choice). */
    fun letters(saved: String, user: String): String =
        cleanLetters(saved).ifBlank { user.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "M" }

    /** The middle square of a [width] × [height] picture, as left, top and side: what a round picture keeps. */
    fun centreSquare(width: Int, height: Int): Triple<Int, Int, Int> {
        val side = minOf(width, height)
        return Triple((width - side) / 2, (height - side) / 2, side)
    }

    /** How much to shrink a picture of [width] × [height] while reading it so its short side is still at least [side]. */
    fun sampleSize(width: Int, height: Int, side: Int = PHOTO_SIDE): Int {
        var sample = 1
        while (minOf(width, height) / (sample * 2) >= side) sample *= 2
        return sample
    }

    /**
     * How to stand a photo upright from the orientation its camera noted in it (EXIF): how far to turn it clockwise,
     * and whether to mirror it first-hand (2, 4, 5 and 7 are the mirrored forms). Phones often save a photo sideways
     * with this note rather than turning the picture itself.
     */
    fun uprightFix(exifOrientation: Int): Pair<Int, Boolean> = when (exifOrientation) {
        2 -> 0 to true
        3 -> 180 to false
        4 -> 180 to true
        5 -> 90 to true
        6 -> 90 to false
        7 -> 270 to true
        8 -> 270 to false
        else -> 0 to false
    }

    /** [turns] quarter turns one more, kept within a full turn (Rotate on the sheet). */
    fun oneMoreTurn(turns: Int): Int = (turns + 1) % 4

    const val MAX_LETTERS = 2

    /** The kept photo's side in pixels: sharp at the biggest place it shows, small enough to keep with the settings. */
    const val PHOTO_SIDE = 192
}

/** [bytes] of a picture from the phone as the kept photo: its middle square, [PictureLook.PHOTO_SIDE] across, JPEG in base64. */
internal fun photoForPicture(bytes: ByteArray): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val read = BitmapFactory.Options().apply { inSampleSize = PictureLook.sampleSize(bounds.outWidth, bounds.outHeight) }
    val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, read) ?: return null
    val (left, top, side) = PictureLook.centreSquare(full.width, full.height)
    val square = Bitmap.createBitmap(full, left, top, side, side)
    val small = Bitmap.createScaledBitmap(square, PictureLook.PHOTO_SIDE, PictureLook.PHOTO_SIDE, true)
    // Stand it upright as the camera noted (most phone photos are saved sideways with that note).
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val (degrees, mirror) = PictureLook.uprightFix(orientation)
    return encodePhoto(turned(small, degrees, mirror))
}

/**
 * The kept [photo] turned [turns] quarter turns clockwise, or null when it can't be read. Rotate on the sheet only
 * counts its turns; this runs once, on Done, so the photo is saved again only once.
 */
internal fun photoTurned(photo: String, turns: Int): String? {
    if (turns % 4 == 0) return photo.takeIf { photoBitmap(it) != null }
    val bytes = runCatching { Base64.decode(photo, Base64.DEFAULT) }.getOrNull() ?: return null
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    return encodePhoto(turned(bitmap, (turns % 4) * 90, mirror = false))
}

/** [bitmap] mirrored left to right when [mirror], then turned [degrees] clockwise. */
private fun turned(bitmap: Bitmap, degrees: Int, mirror: Boolean): Bitmap {
    if (degrees == 0 && !mirror) return bitmap
    val matrix = Matrix().apply {
        if (mirror) postScale(-1f, 1f)
        postRotate(degrees.toFloat())
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

private fun encodePhoto(bitmap: Bitmap): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** The kept photo, ready to draw, or null when there's none or it can't be read. */
internal fun photoBitmap(photo: String): ImageBitmap? = if (photo.isBlank()) null else runCatching {
    val bytes = Base64.decode(photo, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

private const val PHOTO_QUALITY = 85
private const val MAX_PICTURE_BYTES = 20 * 1024 * 1024

/**
 * The round picture of [s]'s login at [size]: its photo, or its letters on its colour. [name] gives the letter when
 * none is saved (Settings passes "API key" for a login without a user name, as its card always showed A).
 */
@Composable
internal fun ProfilePicture(s: AppSettings, size: Dp, modifier: Modifier = Modifier, name: String = s.navidromeUser) =
    ProfilePicture(s.pictureColour, PictureLook.letters(s.pictureLetters, name), s.picturePhoto, size, modifier)

/** A round picture: [photo] when there's one, else [letters] on [colour] (blank: Siansa's gradient). */
@Composable
internal fun ProfilePicture(colour: String, letters: String, photo: String, size: Dp, modifier: Modifier = Modifier, turns: Int = 0) {
    val image = remember(photo) { photoBitmap(photo) }
    val fill = PictureLook.colour(colour)
    val paint = if (fill != null) Modifier.background(fill) else Modifier.background(Brush.linearGradient(BrandGradient))
    Box(
        modifier.size(size).clip(CircleShape).then(if (image == null) paint else Modifier).testTag("profilePicture"),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            // [turns] quarter turns shown before they're saved (Rotate on the sheet).
            Image(image, null, Modifier.size(size).rotate(turns * 90f), contentScale = ContentScale.Crop)
        } else {
            // The letters scale with the circle: one letter a little bigger than two.
            val scale = if (letters.length > 1) 0.36f else 0.44f
            Text(letters, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * scale).sp, maxLines = 1)
        }
    }
}

/**
 * The picture at the top of Settings: tap it to change it. A small pen on its corner says it can be changed.
 */
@Composable
internal fun EditablePicture(s: AppSettings, size: Dp, name: String = s.navidromeUser, onClick: () -> Unit) {
    // Only the picture is clipped round (so the tap ripple is round); the pen sits over its edge, unclipped.
    Box(Modifier.size(size).testTag("editPicture")) {
        ProfilePicture(
            s, size,
            Modifier.clip(CircleShape).clickable(onClickLabel = "Change your picture", onClick = onClick)
                .semantics { contentDescription = "Your picture" },
            name = name,
        )
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp)  // spacing: exact
                .size(20.dp).clip(CircleShape).background(Accent)  // spacing: exact
                .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),  // spacing: exact
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Edit, null, Modifier.size(12.dp), tint = Color.Black) }  // icon: exact (a badge on the picture)
    }
}

/** The picture being changed: what the sheet shows before Done saves it. */
internal data class PictureDraft(val colour: String, val letters: String, val photo: String, val turns: Int = 0) {
    val usesPhoto: Boolean get() = photo.isNotBlank()

    /**
     * What Done saves: the photo only when Photo is the picked tab (with Letters and colour picked, no photo), turned
     * by Rotate's quarter turns once, here. [turn] does the turning (photoTurned on the phone).
     */
    fun toSave(photoPicked: Boolean, turn: (String, Int) -> String? = ::photoTurned): PictureDraft = when {
        !photoPicked -> copy(photo = "", turns = 0)
        turns % 4 == 0 -> copy(turns = 0)
        else -> copy(photo = turn(photo, turns) ?: photo, turns = 0)
    }

    companion object {
        fun of(s: AppSettings) = PictureDraft(s.pictureColour, PictureLook.cleanLetters(s.pictureLetters), s.picturePhoto)
    }
}

/** Settings' "Your picture" sheet: pick a photo, or letters and a colour; Done saves it for this login. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YourPictureSheet(s: AppSettings, name: String, onSave: (PictureDraft) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(PictureDraft.of(s)) }
    var problem by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val photo = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("not readable")
                    if (bytes.size > MAX_PICTURE_BYTES) error("too big: ${bytes.size} bytes")
                    photoForPicture(bytes) ?: error("not a picture")
                }
            }
            photo.onSuccess { draft = draft.copy(photo = it, turns = 0); problem = null; AppLog.i("Picture", "Photo picked") }
                .onFailure { AppLog.w("Picture", "Photo not used: ${it.message}"); problem = "That picture couldn't be used. Try another one." }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        YourPictureContent(
            draft = draft,
            user = name,
            problem = problem,
            onDraft = { draft = it },
            onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onDone = { onSave(it); onDismiss() },
        )
    }
}

private enum class PictureKind(val words: String) { PHOTO("Photo"), LETTERS("Letters and colour") }

/** The sheet's contents, apart for the screenshot test. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YourPictureContent(
    draft: PictureDraft,
    user: String,
    problem: String?,
    onDraft: (PictureDraft) -> Unit,
    onPickPhoto: () -> Unit,
    onDone: (PictureDraft) -> Unit,
) {
    // Starts on Photo when one is saved; either tab can then be picked, and Done saves the picked one.
    var kind by remember { mutableStateOf(if (draft.usesPhoto) PictureKind.PHOTO else PictureKind.LETTERS) }
    // A photo just chosen shows on the Photo tab.
    LaunchedEffect(draft.photo) { if (draft.usesPhoto) kind = PictureKind.PHOTO }
    Column(
        Modifier.navigationBarsPadding().padding(start = Space.Section, end = Space.Section, bottom = Space.Section).testTag("pictureSheet"),
        verticalArrangement = Arrangement.spacedBy(Space.Section),
    ) {
        Text("Your picture", style = TextStyles.Title, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
            ProfilePicture(draft.colour, PictureLook.letters(draft.letters, user), if (kind == PictureKind.PHOTO) draft.photo else "", 88.dp, turns = draft.turns)  // spacing: exact
            Text(
                "Shown at the top of Settings and in Your Library. Only for this login.",
                style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
        }
        // Photo opens the phone's pictures and only shows as picked once one is chosen: cancelling keeps the letters.
        PickBar(kind, PictureKind.entries, { it.words }, { "pictureKind-${it.name}" }) {
            if (it == PictureKind.PHOTO && !draft.usesPhoto) onPickPhoto() else kind = it
        }
        if (kind == PictureKind.PHOTO && draft.usesPhoto) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth().testTag("pictureAnotherPhoto")) {
                    Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(IconSize.Small))
                    Text("Choose another photo", Modifier.padding(start = Space.Small))
                }
                // Turns the photo a quarter turn clockwise, for one that still comes in sideways.
                OutlinedButton(
                    onClick = { onDraft(draft.copy(turns = PictureLook.oneMoreTurn(draft.turns))) },
                    modifier = Modifier.fillMaxWidth().testTag("pictureRotate"),
                ) {
                    Icon(Icons.Rounded.RotateRight, null, Modifier.size(IconSize.Small))
                    Text("Rotate", Modifier.padding(start = Space.Small))
                }
                TextButton(
                    onClick = { onDraft(draft.copy(photo = "", turns = 0)); kind = PictureKind.LETTERS },
                    modifier = Modifier.fillMaxWidth().testTag("pictureRemovePhoto"),
                ) { Text("Remove photo", color = MaterialTheme.colorScheme.error) }
                Text("Cropped round and turned upright as the camera saved it; Rotate turns it further. Kept with this login's settings.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                SettingName("Colour")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    (listOf("" to null) + PictureLook.colours).forEach { (name, colour) ->
                        PictureSwatch(name, colour, picked = draft.colour == name) { onDraft(draft.copy(colour = name)) }
                    }
                }
                OutlinedTextField(
                    value = draft.letters,
                    onValueChange = { onDraft(draft.copy(letters = PictureLook.cleanLetters(it))) },
                    label = { Text("Letters") },
                    placeholder = { Text(PictureLook.letters("", user)) },
                    supportingText = { Text("One or two. Empty uses your name's first letter.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth().testTag("pictureLetters"),
                    shape = FieldShape.Line,
                )
            }
        }
        problem?.let { Text(it, style = TextStyles.Small, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { onDone(draft.toSave(photoPicked = kind == PictureKind.PHOTO)) }, modifier = Modifier.fillMaxWidth().testTag("pictureDone")) { Text("Done") }
    }
}

/** One colour to pick, ringed in the accent when it's the picked one. */
@Composable
private fun PictureSwatch(name: String, colour: Color?, picked: Boolean, onClick: () -> Unit) {
    val ring = if (picked) Modifier.border(2.dp, Accent, CircleShape).padding(Space.Tight) else Modifier.padding(Space.Tight)  // spacing: exact
    val paint = if (colour != null) Modifier.background(colour) else Modifier.background(Brush.linearGradient(BrandGradient))
    Box(
        Modifier.size(IconSize.TapArea).clip(CircleShape).clickable(onClickLabel = "Use ${PictureLook.colourName(name)}", onClick = onClick)
            .semantics { contentDescription = PictureLook.colourName(name); selected = picked }
            .testTag("pictureColour-${name.ifBlank { "SIANSA" }}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(ring) { Box(Modifier.size(36.dp).clip(CircleShape).then(paint)) }  // spacing: exact
    }
}
