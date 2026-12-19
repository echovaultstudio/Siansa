package app.siansa.ui

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import app.siansa.net.SourceKind

/**
 * Each music server's own logo, beside its name at setup, in the server type rows and on the server cards. Jellyfin's
 * icon is the project's own (jellyfin-ux, CC BY-SA 4.0), in its purple-to-blue gradient; Emby's is its green mark
 * with the white play shape; OpenSubsonic has no logo of its own, so it gets Subsonic's submarine in the yellow of
 * its server colour. The logos keep their own colours, so they are drawn as images, not tinted icons. Credited on
 * docs/licenses.html. Null for files on this phone, which keeps its plain icon.
 */
internal fun serverLogo(kind: SourceKind, dark: Boolean): ImageVector? = when (kind) {
    SourceKind.JELLYFIN -> JellyfinLogo
    SourceKind.EMBY -> EmbyLogo
    SourceKind.OPENSUBSONIC -> if (dark) SubmarineDark else SubmarineLight
    SourceKind.LOCAL -> null
}

/** Whether [kind] has a logo of its own. */
internal fun hasServerLogo(kind: SourceKind): Boolean = serverLogo(kind, dark = true) != null

/** [kind]'s logo at [modifier]'s size, for the page it's on (light or dark), or nothing for a kind without one. */
@Composable
internal fun ServerLogo(kind: SourceKind, modifier: Modifier = Modifier) {
    val logo = serverLogo(kind, MaterialTheme.colorScheme.surface.luminance() < 0.5f) ?: return
    Image(rememberVectorPainter(logo), null, modifier)
}

/** The submarine's yellow: Subsonic's on a dark page, a deeper yellow on a light one so it stands out from the page. */
internal val SUBMARINE_DARK = Color(0xFFFFC820)
internal val SUBMARINE_LIGHT = Color(0xFFC79200)

private fun logo(name: String, size: Float, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, size, size).apply(build).build()

private val JellyfinLogo: ImageVector by lazy {
    val gradient = Brush.linearGradient(listOf(Color(0xFFAA5CC3), Color(0xFF00A4DC)), Offset(110.25f, 213.3f), Offset(496.14f, 436.09f))
    logo("Jellyfin", 512f) {
        addPath(addPathNodes(JELLYFIN_INNER), fill = gradient)
        addPath(addPathNodes(JELLYFIN_OUTER), fill = gradient, pathFillType = PathFillType.EvenOdd)
    }
}

private val EmbyLogo: ImageVector by lazy {
    logo("Emby", 24f) {
        addPath(addPathNodes(EMBY_GREEN), fill = SolidColor(Color(0xFF52B54B)), pathFillType = PathFillType.EvenOdd)
        addPath(addPathNodes(EMBY_WHITE), fill = SolidColor(Color.White))
    }
}

private fun submarine(colour: Color) = logo("Subsonic", 24f) {
    addPath(addPathNodes(SUBMARINE), fill = SolidColor(colour), pathFillType = PathFillType.EvenOdd)
}

private val SubmarineDark: ImageVector by lazy { submarine(SUBMARINE_DARK) }
private val SubmarineLight: ImageVector by lazy { submarine(SUBMARINE_LIGHT) }

private const val JELLYFIN_INNER = "M256,201.6c-20.4,0-86.2,119.3-76.2,139.4s142.5,19.9,152.4,0S276.5,201.6,256,201.6z"
private const val JELLYFIN_OUTER =
    "M256,23.3c-61.6,0-259.8,359.4-229.6,420.1s429.3,60,459.2,0S317.6,23.3,256,23.3z M406.5,390.8c-19.6,39.3-281.1," +
        "39.8-300.9,0s110.1-275.3,150.4-275.3S426.1,351.4,406.5,390.8z"
private const val EMBY_GREEN =
    "M10.23,20.70L7.63,18.10L7.21,18.52C6.99,18.75 6.78,18.94 6.75,18.94C6.73,18.94 5.68,17.91 4.42,16.66C3.16,15.4" +
        "1 1.92,14.19 1.68,13.95C1.44,13.72 1.11,13.39 0.95,13.23L0.66,12.93L3.27,10.32C4.71,8.88 5.88,7.69 5.88,7.66C5" +
        ".88,7.64 5.69,7.42 5.45,7.19L5.02,6.75L8.05,3.71L11.09,0.68L13.73,3.32L16.37,5.96L16.79,5.53C17.02,5.30 17.23," +
        "5.11 17.25,5.11C17.26,5.11 18.19,6.01 19.31,7.12C20.43,8.23 21.79,9.58 22.33,10.11C22.88,10.65 23.32,11.10 23." +
        "31,11.12C23.30,11.14 22.12,12.34 20.68,13.78L18.05,16.40L18.46,16.82C18.69,17.04 18.87,17.25 18.87,17.27C18.87" +
        ",17.29 18.16,18.01 17.29,18.88C16.42,19.75 15.71,20.47 15.71,20.49C15.71,20.54 12.94,23.30 12.88,23.30C12.85,2" +
        "3.30 11.66,22.13 10.23,20.70Z"
private const val EMBY_WHITE =
    "M9.40,12.02C9.40,9.22 9.41,7.77 9.44,7.77C9.47,7.77 9.49,7.79 9.49,7.81C9.49,7.84 9.52,7.86 9.56,7.88C9.61,7.8" +
        "9 9.74,7.97 9.86,8.04C9.99,8.11 10.14,8.20 10.20,8.23C10.26,8.26 10.32,8.30 10.34,8.33C10.36,8.35 10.38,8.36 1" +
        "0.38,8.34C10.38,8.32 10.43,8.34 10.50,8.40C10.57,8.45 10.68,8.52 10.75,8.56C10.83,8.59 10.99,8.68 11.11,8.75C1" +
        "1.23,8.82 11.37,8.90 11.41,8.91C11.45,8.93 11.49,8.96 11.49,8.99C11.49,9.01 11.50,9.02 11.52,9.01C11.53,8.99 1" +
        "1.63,9.03 11.73,9.10C12.00,9.28 12.07,9.33 12.24,9.40C12.33,9.44 12.46,9.52 12.54,9.59C12.62,9.65 12.69,9.68 1" +
        "2.69,9.66C12.69,9.65 12.76,9.68 12.84,9.74C12.92,9.81 13.05,9.89 13.14,9.93C13.22,9.97 13.33,10.02 13.38,10.05" +
        "C13.43,10.08 13.55,10.16 13.65,10.22C13.74,10.28 13.89,10.37 13.98,10.41C14.27,10.56 14.62,10.76 14.65,10.81C1" +
        "4.67,10.83 14.69,10.85 14.71,10.85C14.76,10.85 15.04,10.97 15.05,11.01C15.06,11.03 15.15,11.08 15.25,11.13C15." +
        "35,11.18 15.52,11.28 15.63,11.35C15.74,11.43 15.84,11.49 15.85,11.49C15.92,11.50 16.14,11.63 16.17,11.68C16.19" +
        ",11.71 16.23,11.73 16.25,11.73C16.27,11.73 16.41,11.80 16.54,11.87L16.79,12.01L16.69,12.10C16.63,12.15 16.50,1" +
        "2.22 16.40,12.27C16.18,12.38 16.06,12.45 16.02,12.51C16.00,12.54 15.98,12.54 15.98,12.52C15.98,12.50 15.92,12." +
        "53 15.84,12.59C15.68,12.70 15.52,12.79 15.25,12.93C15.02,13.05 14.90,13.12 14.86,13.18C14.84,13.20 14.83,13.21" +
        " 14.83,13.19C14.82,13.17 14.76,13.20 14.68,13.25C14.60,13.31 14.47,13.39 14.38,13.43C14.13,13.56 13.83,13.73 1" +
        "3.76,13.80C13.72,13.83 13.62,13.88 13.52,13.92C13.43,13.95 13.36,13.99 13.36,14.01C13.36,14.03 13.25,14.09 13." +
        "12,14.16C12.99,14.22 12.79,14.33 12.67,14.40C12.54,14.48 12.39,14.56 12.32,14.59C12.26,14.62 12.20,14.66 12.20" +
        ",14.68C12.20,14.70 12.18,14.71 12.16,14.71C12.13,14.71 11.63,14.99 11.36,15.16C11.32,15.18 11.24,15.23 11.18,1" +
        "5.26C11.12,15.29 11.06,15.32 11.04,15.34C11.03,15.35 10.99,15.38 10.95,15.40C10.92,15.41 10.79,15.49 10.67,15." +
        "56C10.54,15.63 10.39,15.72 10.33,15.75C10.27,15.78 10.21,15.81 10.20,15.82C10.17,15.85 9.99,15.96 9.82,16.04C9" +
        ".75,16.08 9.64,16.14 9.58,16.19C9.52,16.23 9.46,16.27 9.44,16.27C9.41,16.27 9.40,14.38 9.40,12.02Z"
private const val SUBMARINE =
    "M12.26,20.42C10.78,20.25 8.45,19.76 6.65,19.25C5.80,19.00 5.04,18.80 4.96,18.80C4.88,18.80 4.56,18.93 4.25,19." +
        "07C3.59,19.40 2.65,19.51 2.28,19.31C1.90,19.11 1.94,18.57 2.39,17.95C2.83,17.34 2.85,17.17 2.52,16.87C2.38,16." +
        "75 2.18,16.38 2.07,16.04C1.91,15.56 1.75,15.35 1.38,15.11C1.11,14.94 0.89,14.78 0.89,14.74C0.89,14.70 1.14,14." +
        "57 1.44,14.44C1.97,14.21 1.99,14.18 2.37,13.04C2.58,12.40 2.77,11.57 2.79,11.19L2.82,10.50L3.31,10.54C3.58,10." +
        "57 3.94,10.64 4.11,10.70C4.34,10.79 4.58,10.74 5.15,10.49L5.88,10.16L5.88,9.13C5.88,8.32 5.93,8.06 6.09,7.93C6" +
        ".27,7.78 6.28,7.53 6.22,5.90C6.13,3.61 6.18,3.45 6.93,3.45C7.24,3.45 7.52,3.50 7.56,3.56C7.61,3.64 8.00,7.04 8" +
        ".00,7.42C8.00,7.45 8.17,7.32 8.38,7.15C8.86,6.74 9.52,6.65 11.41,6.72C12.50,6.76 13.08,6.84 13.44,7.00C13.92,7" +
        ".21 13.92,7.22 13.64,7.33C13.42,7.42 10.74,7.67 9.82,7.69C9.75,7.70 9.77,7.75 9.87,7.81C10.26,8.06 11.73,8.09 " +
        "13.16,7.88C14.59,7.67 14.62,7.68 15.81,7.95L17.01,8.23L16.97,8.79C16.93,9.32 16.90,9.36 16.43,9.53C15.66,9.81 " +
        "14.07,10.04 12.26,10.14C9.55,10.28 9.63,10.41 12.44,10.43C14.48,10.43 15.40,10.38 16.62,10.19C18.48,9.90 19.31" +
        ",9.87 19.40,10.11C19.44,10.20 19.79,10.46 20.18,10.68C21.26,11.29 22.52,12.62 22.84,13.48C23.26,14.61 23.26,14" +
        ".62 22.21,14.63C21.54,14.64 20.90,14.76 19.80,15.09C17.84,15.69 17.04,15.82 14.87,15.92C13.32,15.99 13.15,16.0" +
        "2 13.67,16.11C14.01,16.17 15.16,16.19 16.23,16.15C17.90,16.09 18.43,16.02 19.93,15.64C20.89,15.40 22.00,15.16 " +
        "22.39,15.12C23.22,15.02 23.22,15.02 22.91,16.07C22.33,18.05 20.59,19.49 17.93,20.18C16.76,20.49 13.94,20.61 12" +
        ".26,20.42ZM10.66,17.21C11.23,16.58 11.12,15.00 10.47,14.52L10.13,14.26L9.78,14.51C9.28,14.89 9.05,15.70 9.24,1" +
        "6.42C9.32,16.74 9.48,17.09 9.59,17.21C9.85,17.49 10.41,17.49 10.66,17.21ZM6.75,16.51C7.01,16.19 7.06,15.14 6.8" +
        "3,14.71C6.58,14.22 6.33,14.20 6.05,14.64C5.80,15.01 5.78,16.00 6.00,16.41C6.16,16.72 6.53,16.77 6.75,16.51ZM4." +
        "03,15.80C4.14,15.31 4.04,14.34 3.87,14.23C3.59,14.06 3.39,14.48 3.39,15.24C3.39,16.32 3.84,16.71 4.03,15.80Z"
