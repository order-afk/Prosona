package app.dinle.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dinle.ui.reader.paging.PagerOverlayLayout

/*
 * Fullscreen reading (issue #75): the text area is the whole window less the cutout, and the chrome floats over it.
 * D14 flexes in one place only, when the setting itself is switched: nothing here may depend on whether the chrome or
 * the system bars are showing, or a tap would re-paginate the book.
 */

/** Keeps the first line inside the display's rounded top corners on a phone without a cutout there. */
private val TEXT_TOP_CLEARANCE = 8.dp

/** Lifts the page counter off the bottom gesture edge and out of the rounded corners. */
private val TEXT_BOTTOM_CLEARANCE = 12.dp

/** What the fullscreen text stays clear of. Never the system bars: they come and go, and the text must not move. */
@Composable
internal fun fullscreenTextInsets(): WindowInsets = WindowInsets.displayCutout
    // A desktop window's caption bar cannot be hidden; zero on a phone.
    .union(WindowInsets.captionBar)
    .union(WindowInsets(top = TEXT_TOP_CLEARANCE, bottom = TEXT_BOTTOM_CLEARANCE))

/**
 * What the overlay chrome stays clear of: the bars' places even while they are hidden, so a swipe that brings them back
 * for a moment covers no control, and the chrome keeps one height in Read, Sync and Listen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun fullscreenChromeInsets(): WindowInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)

/** What fits between the overlay's top and bottom bars. */
internal data class OverlayPlan(val strip: Boolean, val pageRow: Boolean, val returnChip: Boolean) {
    companion object {
        val ALL: OverlayPlan = OverlayPlan(strip = true, pageRow = true, returnChip = true)
    }
}

/** Text left bare between the bars, so there is always a page to tap to put the chrome away again. */
internal const val OVERLAY_TAP_ROOM_DP: Float = 48f

private const val STRIP_DP = 48f
private const val CHIP_SLOT_DP: Float = 48f + PagerOverlayLayout.GAP_DP

/**
 * Overlays never share a place: in a short window (landscape, split screen) those that do not fit in [freeDp] are left
 * out, the way back to the audio last. Everything left out is one tap (hide the chrome) or one rotation away.
 */
internal fun overlayPlan(freeDp: Float, chipWanted: Boolean): OverlayPlan {
    var left = freeDp - OVERLAY_TAP_ROOM_DP
    fun take(height: Float): Boolean = (left >= height).also { if (it) left -= height }
    val chip = chipWanted && take(CHIP_SLOT_DP)
    val strip = take(STRIP_DP)
    val row = take(PagerOverlayLayout.ROW_TOUCH_DP.toFloat())
    return OverlayPlan(strip = strip, pageRow = row, returnChip = chip)
}

/**
 * The dock and the mode bar side by side instead of stacked: in a wide, short window the stack would cover the page
 * from edge to edge, at 200% the top bar too. Each half is still about a phone's width.
 */
internal fun overlayBarsSideBySide(widthDp: Float, heightDp: Float): Boolean = widthDp >= 640f && heightDp < 480f

/**
 * The page row and "Return to audio" while the overlay chrome shows: above the bottom bar, whose top is [lift] over the
 * text area's bottom edge. Null means their usual place, the band under the page (fullscreen off, or chrome hidden).
 */
internal data class PageOverlay(val lift: Dp, val row: Boolean, val chip: Boolean) {
    val chipBottom: Dp get() = lift + (if (row) PagerOverlayLayout.ROW_TOUCH_DP.dp else 0.dp) + PagerOverlayLayout.GAP_DP.dp
}

/** [row] where [overlay] puts it: on its own opaque strip above the bottom bar, or as ever on the band under the page. */
@Composable
internal fun PageRowSlot(overlay: PageOverlay?, modifier: Modifier, row: @Composable (Modifier) -> Unit) {
    if (overlay == null) return row(modifier)
    if (!overlay.row) return
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .padding(bottom = overlay.lift)
            .fillMaxWidth()
            .background(colors.surface)
            .drawBehind { drawLine(colors.outlineVariant, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .blockTouches()
            // It overlaps the page: TalkBack reads it after the text, before the bars below it.
            .semantics {
                isTraversalGroup = true
                traversalIndex = 0.5f
            },
        contentAlignment = Alignment.Center,
    ) { row(Modifier) }
}

/** An overlay's own gaps must not hand a tap to the page beneath: a node that listens ends the hit test there. */
internal fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {}
