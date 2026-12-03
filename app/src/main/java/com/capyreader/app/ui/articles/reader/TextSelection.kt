package com.capyreader.app.ui.articles.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.capyreader.app.R
import com.capyreader.app.translate.searchWeb
import kotlin.math.max
import kotlin.math.roundToInt

/** The paragraph a [TextSelection] belongs to, so only that paragraph draws handles. */
internal val LocalParagraphIndex = staticCompositionLocalOf { -1 }

internal val LocalTextSelection = staticCompositionLocalOf<TextSelectionState?> { null }

internal data class TextSelection(
    val paragraph: Int,
    val range: IntRange,
    val source: String,
) {
    val text: String
        get() = source.substring(range.first, range.last + 1)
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

    val canTranslate: Boolean
        get() = onTranslate != null

    fun select(paragraph: Int, source: String, range: IntRange) {
        selection = TextSelection(paragraph = paragraph, range = range, source = source)
    }

    fun update(paragraph: Int, range: IntRange) {
        val current = selection ?: return
        val lastIndex = current.source.lastIndex

        if (current.paragraph != paragraph || range.isEmpty() || range.last > lastIndex) {
            return
        }

        selection = current.copy(range = range)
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
    paragraph: Int,
    layout: TextLayoutResult,
    windowTopLeft: Offset,
) {
    val selection = state.selection?.takeIf { it.paragraph == paragraph } ?: return

    DisposableEffect(paragraph) {
        onDispose {
            if (state.selection?.paragraph == paragraph) {
                state.clear()
            }
        }
    }

    val text = selection.source
    val lastIndex = max(0, text.length - 1)
    val start = selection.range.first.coerceIn(0, lastIndex)
    val end = selection.range.last.coerceIn(start, lastIndex)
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
                layout.getHorizontalPosition(end, true)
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

    val startLine = layout.getLineForOffset(start)
    val endLine = layout.getLineForOffset(end)

    SelectionHandle(
        x = layout.getHorizontalPosition(start, true),
        y = layout.getLineBottom(startLine),
        onMoved = { x ->
            val offset = layout.getOffsetForPosition(Offset(x, layout.getLineBottom(startLine)))
            val word = wordRangeAt(text = text, offset = offset)

            if (word != null) {
                state.update(paragraph, word.first.coerceAtMost(end)..end)
            }
        },
    )

    SelectionHandle(
        x = layout.getHorizontalPosition(end, true),
        y = layout.getLineBottom(endLine),
        onMoved = { x ->
            val offset = layout.getOffsetForPosition(Offset(x, layout.getLineBottom(endLine)))
            val word = wordRangeAt(text = text, offset = offset)

            if (word != null) {
                state.update(paragraph, start..max(word.last, start))
            }
        },
    )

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
    onMoved: (Float) -> Unit,
) {
    val density = LocalDensity.current
    val touch = with(density) { 44.dp.toPx() }
    val color = MaterialTheme.colorScheme.primary
    var drag by remember { mutableFloatStateOf(0f) }

    // The handle moves after every update; the accumulated drag has to start over then,
    // otherwise the pointer would keep adding its old travel.
    LaunchedEffect(x) { drag = 0f }

    Box(
        modifier = Modifier
            .offset {
                // The drop's point sits on the character: the canvas hangs below the line.
                IntOffset(
                    (x - touch / 2).roundToInt(),
                    (y - with(density) { 4.dp.toPx() }).roundToInt(),
                )
            }
            .size(with(density) { 44.dp })
            .pointerInput(x, y) {
                detectDragGestures(
                    onDragStart = { drag = 0f },
                    onDrag = { change, amount ->
                        change.consume()

                        drag += amount.x

                        onMoved(x + drag)
                    },
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(
            modifier = Modifier
                .width(with(density) { 26.dp })
                .height(with(density) { 32.dp }),
        ) {
            val bulbRadius = size.width * 0.36f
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
