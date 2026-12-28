package app.siansa.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * The sheet that comes up over a page: every sheet in the app is this one, never Material's own (`SheetPolicyTest`).
 *
 * Material's (since 1.4) leaves room for the status bar inside the sheet, as much as the sheet covers of it just then. A
 * sheet that slides by the status bar so changes its height on the way, and each change starts its slide again with the
 * speed of the flick that began it: one flick up and it bounced for good. Here the room is kept above the sheet,
 * always the same, and a flick up on a sheet that is all the way up doesn't move it ([staysUp]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiansaSheet(
    onDismiss: () -> Unit,
    state: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = state,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        dragHandle = { Box(Modifier.staysUp()) { BottomSheetDefaults.DragHandle() } },
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
    ) {
        Column(Modifier.staysUp(), content = content)
    }
}

/**
 * Drags here move the sheet as before, but what's left of a flick up once nothing scrolls any further ends here, where
 * the sheet would jump over the status bar with it. The scrolling that takes nothing is for the parts that don't scroll:
 * their drags come by the same way.
 */
@Composable
private fun Modifier.staysUp(): Modifier =
    nestedScroll(FlickUpEndsHere).scrollable(rememberScrollableState { 0f }, Orientation.Vertical)

private object FlickUpEndsHere : NestedScrollConnection {
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y < 0f) available else Velocity.Zero
}
