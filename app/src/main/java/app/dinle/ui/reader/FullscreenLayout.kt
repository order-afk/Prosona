package app.dinle.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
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
 * The reader's layout (issue #75): the text area is the whole window less the cutout, and the chrome floats over it.
 * D14: nothing here that sizes the text may depend on whether the chrome or the system bars are showing, or a tap would
 * re-paginate the book.
 */

/** Keeps the first line inside the display's rounded top corners on a phone without a cutout there. */
private val TEXT_TOP_CLEARANCE = 8.dp

/** Lifts the page counter off the bottom gesture edge and out of the rounded corners. */
private val TEXT_BOTTOM_CLEARANCE = 12.dp

/**
 * What the text stays clear of. Not the system bars: they come and go with a tap, and the text must not move. In a
 * [multiWindow] they never go, so there the text keeps out from under them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun readerTextInsets(multiWindow: Boolean): WindowInsets {
    val own = WindowInsets.displayCutout.union(WindowInsets(top = TEXT_TOP_CLEARANCE, bottom = TEXT_BOTTOM_CLEARANCE))
    return if (multiWindow) own.union(WindowInsets.systemBarsIgnoringVisibility) else own
}

/**
 * What the overlay chrome stays clear of: the bars' places even while they are hidden, so a swipe that brings them back
 * for a moment covers no control, and the chrome keeps one height in Read, Sync and Listen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun readerChromeInsets(): WindowInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)

/** What fits between the overlay's top and bottom bars. */
internal data class OverlayPlan(val strip: Boolean, val pageRow: Boolean, val returnChip: Boolean)

/** Text left bare between the bars, so there is always a page to tap to put the chrome away again. */
internal const val OVERLAY_TAP_ROOM_DP: Float = 48f

/** The brightness strip's height. */
internal const val STRIP_DP: Float = 48f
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
 * The page row and "Return to audio" while the chrome shows: above the bottom bar, whose top is [lift] over the text
 * area's bottom edge. The top bar and the strip reach [top] down into that area. Null (chrome hidden) means their usual
 * place, the band under the page.
 */
internal data class PageOverlay(val top: Dp, val lift: Dp, val row: Boolean, val chip: Boolean) {
    /** How far the bottom bar and the page row reach up into the text area. */
    val bottom: Dp get() = lift + (if (row) PagerOverlayLayout.ROW_TOUCH_DP.dp else 0.dp)
    val chipBottom: Dp get() = bottom + PagerOverlayLayout.GAP_DP.dp
}

/**
 * §3.1 follow mode's band, from 15 % to 75 % of the [viewport]: the lines a spoken sentence may start on before the list
 * scrolls. The chrome covers [coveredTop] and [coveredBottom] of it, and a line of [lineHeight] under either is not
 * seen, so the band ends there. All in px; in a window with no room between the bars it stays as it is.
 */
internal fun followBand(viewport: Float, coveredTop: Float, coveredBottom: Float, lineHeight: Float): ClosedFloatingPointRange<Float> {
    val whole = FOLLOW_BAND_TOP * viewport..FOLLOW_BAND_BOTTOM * viewport
    val top = maxOf(whole.start, coveredTop)
    val bottom = minOf(whole.endInclusive, viewport - coveredBottom - lineHeight)
    return if (top <= bottom) top..bottom else whole
}

private const val FOLLOW_BAND_TOP = 0.15f
private const val FOLLOW_BAND_BOTTOM = 0.75f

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
