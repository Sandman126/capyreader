package com.capyreader.app.ui.articles.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.magnifier
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.capyreader.app.R
import com.capyreader.app.translate.searchWeb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The element index of the paragraph being drawn, used for reading-position anchors. */
internal val LocalParagraphIndex = staticCompositionLocalOf { -1 }

internal val LocalTextSelection = staticCompositionLocalOf<TextSelectionState?> { null }

/**
 * [owner] is the layout of the very Text that holds the selection: a paragraph index is
 * not unique (a list item renders several texts under the same element index), and two
 * of them drawing the same range put the menu over the wrong text.
 */
internal data class TextSelection(
    val owner: Any,
    val range: IntRange,
    val source: String,
) {
    /** The range without the spaces and line breaks the finger happened to end on. */
    val trimmed: IntRange
        get() {
            var first = range.first.coerceIn(0, source.lastIndex)
            var last = range.last.coerceIn(first, source.lastIndex)

            while (first <= last && source[first].isWhitespace()) {
                first += 1
            }

            while (last >= first && source[last].isWhitespace()) {
                last -= 1
            }

            return first..last
        }

    val text: String
        get() = source.substring(trimmed.first, trimmed.last + 1)
}

/**
 * The reader keeps its own selection instead of Compose's SelectionContainer: the
 * Android selection toolbar is an ActionMode the phone's maker fills with its own
 * entries, and the handles have to be ours for the same reason.
 */
@Stable
internal class TextSelectionState(
    private val onTranslate: ((String) -> Unit)?,
) {
    var selection by mutableStateOf<TextSelection?>(null)
        private set

    // The range the long press settled on: dragging afterwards moves only the far end.
    /** Where the finger is while a drop is dragged, in window coordinates. */
    var dragPoint by mutableStateOf<Offset?>(null)
        private set

    private var anchorStart = 0
    private var anchorEnd = 0

    val canTranslate: Boolean
        get() = onTranslate != null

    fun select(owner: Any, source: String, range: IntRange) {
        anchorStart = range.first
        anchorEnd = range.last
        selection = TextSelection(owner = owner, range = range, source = source)
    }

    /** The finger has not been lifted since the long press: grow the selection to [offset]. */
    fun extend(owner: Any, offset: Int) {
        val current = selection?.takeIf { it.owner === owner } ?: return
        val target = offset.coerceIn(0, current.source.lastIndex)
        // A finger that has not left the word must not add the space or the line break
        // that follows it, otherwise the highlight runs to the end of the line.
        val range = when {
            target > anchorEnd + 1 -> anchorStart..target
            target < anchorStart - 1 -> target..anchorEnd
            else -> anchorStart..anchorEnd
        }

        selection = current.copy(range = range)
    }

    /** A drag of the leading handle, which may be pulled past the other end. */
    fun noteDrag(point: Offset?) {
        dragPoint = point
    }

    fun dragStart(owner: Any, offset: Int) {
        val current = selection?.takeIf { it.owner === owner } ?: return
        val target = offset.coerceIn(0, current.source.lastIndex)
        val end = current.range.last

        selection = current.copy(range = minOf(target, end)..maxOf(target, end))
    }

    /** A drag of the trailing handle, which may be pulled past the other end. */
    fun dragEnd(owner: Any, offset: Int) {
        val current = selection?.takeIf { it.owner === owner } ?: return
        val target = offset.coerceIn(0, current.source.lastIndex)
        val start = current.range.first

        selection = current.copy(range = minOf(target, start)..maxOf(target, start))
    }

    fun clear() {
        selection = null
    }

    fun translate() {
        val text = selection?.text ?: return

        clear()

        onTranslate?.invoke(text)
    }

    fun copy(context: Context) {
        val text = selection?.text ?: return

        clear()

        copyToClipboard(context, text)
    }

    fun search(context: Context) {
        val text = selection?.text ?: return

        clear()

        searchWeb(context, text)
    }

    fun selectAll() {
        val current = selection ?: return
        val first = current.source.indexOfFirst { !it.isWhitespace() }
        val last = current.source.indexOfLast { !it.isWhitespace() }

        if (first in 0..last) {
            anchorStart = first
            anchorEnd = last
            selection = current.copy(range = first..last)
        }
    }
}

/**
 * Draws the highlight, the two drag handles and the action bar above the selection,
 * anchored to the paragraph so they scroll with the text.
 */
@Composable
internal fun TextSelectionOverlay(
    state: TextSelectionState,
    layout: TextLayoutResult,
    windowTopLeft: Offset,
    textCoordinates: LayoutCoordinates?,
) {
    val selection = state.selection?.takeIf { it.owner === layout } ?: return

    DisposableEffect(layout) {
        onDispose {
            if (state.selection?.owner === layout) {
                state.clear()
            }
        }
    }

    val text = selection.source
    val trimmed = selection.trimmed
    val lastIndex = max(0, text.length - 1)

    if (trimmed.isEmpty()) {
        return
    }

    val start = trimmed.first.coerceIn(0, lastIndex)
    val end = trimmed.last.coerceIn(start, lastIndex)

    val color = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val density = LocalDensity.current

    Canvas(
        modifier = Modifier.size(
            width = with(density) { layout.size.width.toDp() },
            height = with(density) { layout.size.height.toDp() },
        )
    ) {
        val firstLine = layout.getLineForOffset(start)
        val lastLine = layout.getLineForOffset(end)

        for (line in firstLine..lastLine) {
            val left: Float = if (line == firstLine) {
                layout.getHorizontalPosition(start, true)
            } else {
                0f
            }
            val right: Float = if (line == lastLine) {
                min(layout.getBoundingBox(end).right, layout.size.width.toFloat())
            } else {
                layout.size.width.toFloat()
            }
            val top: Float = layout.getLineTop(line)
            val bottom: Float = layout.getLineBottom(line)
            val width: Float = if (right > left) right - left else 1f

            drawRect(
                color = color.copy(alpha = 0.22f),
                topLeft = Offset(left, top),
                size = Size(width = width, height = bottom - top),
            )
        }
    }

    // Only the paragraph that owns the selection shows handles, and only its own layout
    // can turn a finger position into a character.
    val startLine = layout.getLineForOffset(start)
    val endLine = layout.getLineForOffset(end)

    SelectionHandle(
        x = layout.getBoundingBox(start).left,
        y = layout.getLineBottom(startLine),
        textCoordinates = textCoordinates,
        onMoved = { point -> state.dragStart(layout, layout.getOffsetForPosition(point)) },
        onDragPoint = state::noteDrag,
    )

    SelectionHandle(
        // The drops sit on the outer edges of the characters the selection runs
        // between, exactly where the highlight stops.
        x = min(layout.getBoundingBox(end).right, layout.size.width.toFloat()),
        y = layout.getLineBottom(endLine),
        textCoordinates = textCoordinates,
        onMoved = { point -> state.dragEnd(layout, layout.getOffsetForPosition(point)) },
        onDragPoint = state::noteDrag,
    )

    val dragPoint = state.dragPoint

    if (dragPoint != null) {
        val loupe = DpSize(with(density) { 136.dp }, with(density) { 52.dp })
        val loupeHeight = with(density) { loupe.height.toPx() }
        val gap = with(density) { 6.dp.toPx() }
        val startX = windowTopLeft.x + layout.getBoundingBox(start).left
        val endX = windowTopLeft.x + min(layout.getBoundingBox(end).right, layout.size.width.toFloat())
        // The loupe hangs over the line the drop is on rather than over the finger,
        // so the words being adjusted stay visible; it follows the drop sideways.
        val line = if (abs(dragPoint.x - startX) < abs(dragPoint.x - endX)) startLine else endLine
        val lineTop = windowTopLeft.y + layout.getLineTop(line)
        val centerY = (lineTop - loupeHeight / 2f - gap)
            .coerceAtLeast(loupeHeight / 2f + gap)

        Box(
            modifier = Modifier
                .size(1.dp)
                .magnifier(
                    sourceCenter = { dragPoint },
                    magnifierCenter = { Offset(dragPoint.x, centerY) },
                    zoom = 1.5f,
                    size = loupe,
                )
        )
    }

    SelectionContextBar(
        state = state,
        start = start,
        layout = layout,
        windowTopLeft = windowTopLeft,
        onCopy = { state.copy(context) },
        onSearch = { state.search(context) },
    )
}

@Composable
private fun SelectionHandle(
    x: Float,
    y: Float,
    textCoordinates: LayoutCoordinates?,
    onMoved: (Offset) -> Unit,
    onDragPoint: (Offset?) -> Unit,
) {
    val density = LocalDensity.current
    val touch = with(density) { 56.dp.toPx() }
    val color = MaterialTheme.colorScheme.primary
    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = Modifier
            .offset {
                // The drop's point sits on the character: the canvas hangs below the line.
                IntOffset(
                    (x - touch / 2).roundToInt(),
                    (y - with(density) { 4.dp.toPx() }).roundToInt(),
                )
            }
            .size(with(density) { 56.dp })
            .zIndex(1f)
            .onGloballyPositioned { handleCoordinates = it }
            .pointerInput(Unit) {
                // The handle moves under the finger while it is dragged, so every event is
                // translated through the window instead of counting pixel deltas.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)

                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val handle = handleCoordinates
                        val text = textCoordinates

                        if (handle != null && text != null) {
                            val windowPoint = handle.localToWindow(change.position)

                            onDragPoint(windowPoint)
                            onMoved(text.windowToLocal(windowPoint))
                        }

                        change.consume()

                        if (change.changedToUpIgnoreConsumed()) break
                    }

                    onDragPoint(null)
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(
            modifier = Modifier
                .width(with(density) { 24.dp })
                .height(with(density) { 26.dp }),
        ) {
            val bulbRadius = size.width * 0.42f
            val centerX = size.width / 2f
            val centerY = size.height - bulbRadius
            val outline = Path()

            outline.moveTo(centerX, 0f)
            outline.cubicTo(
                centerX - bulbRadius * 0.4f,
                centerY - bulbRadius * 1.3f,
                centerX - bulbRadius,
                centerY - bulbRadius * 0.8f,
                centerX - bulbRadius,
                centerY,
            )
            outline.arcTo(
                rect = Rect(
                    left = centerX - bulbRadius,
                    top = centerY - bulbRadius,
                    right = centerX + bulbRadius,
                    bottom = centerY + bulbRadius,
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            outline.cubicTo(
                centerX + bulbRadius,
                centerY - bulbRadius * 0.8f,
                centerX + bulbRadius * 0.4f,
                centerY - bulbRadius * 1.3f,
                centerX,
                0f,
            )
            outline.close()

            drawPath(outline, color)
        }
    }
}


@Composable
private fun SelectionContextBar(
    state: TextSelectionState,
    start: Int,
    layout: TextLayoutResult,
    windowTopLeft: Offset,
    onCopy: () -> Unit,
    onSearch: () -> Unit,
) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val gap = with(density) { 10.dp.toPx() }
    val line = layout.getLineForOffset(start)
    val lineTop = layout.getLineTop(line)
    val lineBottom = layout.getLineBottom(line)
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    // The popup is positioned inside this paragraph's own box, so the offsets stay
    // local: only the "is there room above" question needs the window position.
    val anchorX = layout.getHorizontalPosition(start, true)
    val above = barSize.height > 0 && windowTopLeft.y + lineTop - barSize.height - gap > 0f

    val minX = -windowTopLeft.x
    val maxX = window.width - windowTopLeft.x - barSize.width
    val x = (anchorX - barSize.width / 2f)
        .roundToInt()
        .coerceIn(minX.roundToInt(), max(minX, maxX).roundToInt())
    val y = if (above) {
        (lineTop - barSize.height - gap).roundToInt()
    } else {
        (lineBottom + gap).roundToInt()
    }

    Popup(
        offset = IntOffset(x, y),
        // A tap on the handles sits outside the popup; dismissing there would drop the
        // selection the handle is about to move. The bar closes when an action runs,
        // when another word is pressed, or when the paragraph leaves the screen.
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
        onDismissRequest = {},
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            modifier = Modifier.onGloballyPositioned { barSize = it.size },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                if (state.canTranslate) {
                    SelectionAction(stringResource(R.string.translation_action_title)) {
                        state.translate()
                    }
                }

                SelectionAction(stringResource(R.string.selection_copy), onCopy)
                SelectionAction(stringResource(R.string.selection_search), onSearch)
                SelectionAction(stringResource(R.string.selection_select_all)) { state.selectAll() }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return

    clipboard.setPrimaryClip(ClipData.newPlainText("Capy", text))
}
