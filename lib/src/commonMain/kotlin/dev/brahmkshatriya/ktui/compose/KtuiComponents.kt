package dev.brahmkshatriya.ktui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiKey
import dev.brahmkshatriya.ktui.input.TuiMouseButton
import dev.brahmkshatriya.ktui.style.TuiBorderStyle
import dev.brahmkshatriya.ktui.style.TuiColor
import dev.brahmkshatriya.ktui.style.TuiStyle

@Composable
public fun Box(
    modifier: KtuiModifier = KtuiModifier.Empty,
    content: @Composable () -> Unit = {},
) {
    ComposeNode<KtuiBoxNode, KtuiApplier>(
        factory = ::KtuiBoxNode,
        update = {
            set(modifier) { this.modifier = it }
        },
        content = content,
    )
}

@Composable
public fun Row(
    modifier: KtuiModifier = KtuiModifier.Empty,
    gap: Int = 0,
    content: @Composable () -> Unit,
) {
    ComposeNode<KtuiRowNode, KtuiApplier>(
        factory = { KtuiRowNode(gap) },
        update = {
            set(modifier) { this.modifier = it }
            set(gap) { this.gap = it }
        },
        content = content,
    )
}

@Composable
public fun Column(
    modifier: KtuiModifier = KtuiModifier.Empty,
    gap: Int = 0,
    content: @Composable () -> Unit,
) {
    ComposeNode<KtuiColumnNode, KtuiApplier>(
        factory = { KtuiColumnNode(gap) },
        update = {
            set(modifier) { this.modifier = it }
            set(gap) { this.gap = it }
        },
        content = content,
    )
}

@Composable
public fun Spacer(modifier: KtuiModifier = KtuiModifier.Empty) {
    ComposeNode<KtuiSpacerNode, KtuiApplier>(
        factory = ::KtuiSpacerNode,
        update = {
            set(modifier) { this.modifier = it }
        },
    )
}

@Composable
public fun Divider(
    modifier: KtuiModifier = KtuiModifier.Empty,
    color: TuiColor = TuiColor.BrightBlack,
    char: Char = '─',
    vertical: Boolean = false,
) {
    val style = TuiStyle(fg = color)
    ComposeNode<KtuiDividerNode, KtuiApplier>(
        factory = { KtuiDividerNode(char = char, style = style, vertical = vertical) },
        update = {
            set(modifier) { this.modifier = it }
            set(char) { this.char = it }
            set(style) { this.style = it }
            set(vertical) { this.vertical = it }
        },
    )
}

@Composable
public fun Text(
    text: String,
    modifier: KtuiModifier = KtuiModifier.Empty,
    style: TuiStyle = TuiStyle.Default,
    color: TuiColor? = null,
    bg: TuiColor? = null,
    bold: Boolean? = null,
    dim: Boolean? = null,
    italic: Boolean? = null,
    underline: Boolean? = null,
    maxLines: Int = 1,
    wrap: Boolean = false,
) {
    val resolved = style.copy(
        fg = color ?: style.fg,
        bg = bg ?: style.bg,
        bold = bold ?: style.bold,
        dim = dim ?: style.dim,
        italic = italic ?: style.italic,
        underline = underline ?: style.underline,
    )
    ComposeNode<KtuiTextNode, KtuiApplier>(
        factory = { KtuiTextNode(text = text, style = resolved, maxLines = maxLines, wrap = wrap) },
        update = {
            set(modifier) { this.modifier = it }
            set(text) { this.text = it }
            set(resolved) { this.style = it }
            set(maxLines) { this.maxLines = it }
            set(wrap) { this.wrap = it }
        },
    )
}

@Composable
public fun ProgressBar(
    progress: Float?,
    modifier: KtuiModifier = KtuiModifier.Empty,
    label: String? = null,
    fillColor: TuiColor = TuiColor.Cyan,
    trackColor: TuiColor = TuiColor.BrightBlack,
    labelColor: TuiColor = TuiColor.Default,
    pulseOffset: Int = 0,
) {
    val fillStyle = TuiStyle(fg = fillColor)
    val trackStyle = TuiStyle(fg = trackColor)
    val labelStyle = TuiStyle(fg = labelColor)
    ComposeNode<KtuiProgressBarNode, KtuiApplier>(
        factory = ::KtuiProgressBarNode,
        update = {
            set(modifier) { this.modifier = it }
            set(progress) { this.progress = it }
            set(label) { this.label = it }
            set(fillStyle) { this.fillStyle = it }
            set(trackStyle) { this.trackStyle = it }
            set(labelStyle) { this.labelStyle = it }
            set(pulseOffset) { this.pulseOffset = it }
        },
    )
}

@Composable
public fun SpectrumBars(
    levels: List<Float>,
    modifier: KtuiModifier = KtuiModifier.Empty,
    color: TuiColor = TuiColor.Cyan,
) {
    val style = TuiStyle(fg = color)
    ComposeNode<KtuiSpectrumNode, KtuiApplier>(
        factory = ::KtuiSpectrumNode,
        update = {
            set(modifier) { this.modifier = it }
            set(levels) { this.levels = it }
            set(style) { this.style = it }
        },
    )
}

@Composable
public fun Tabs(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: KtuiModifier = KtuiModifier.Empty,
    activeStyle: TuiStyle = TuiStyle(fg = TuiColor.Black, bg = TuiColor.Cyan, bold = true),
    inactiveStyle: TuiStyle = TuiStyle(fg = TuiColor.White),
) {
    Row(modifier = modifier.height(1), gap = 1) {
        titles.forEachIndexed { idx, title ->
            val selected = idx == selectedIndex
            val label = " $title "
            Text(
                text = label,
                style = if (selected) activeStyle else inactiveStyle,
                modifier = KtuiModifier.Empty.onClick { onSelect(idx) },
            )
        }
    }
}

@Composable
public fun TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: KtuiModifier = KtuiModifier.Empty,
    placeholder: String = "",
    secret: Boolean = false,
    focused: Boolean = true,
    onSubmit: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    style: TuiStyle = TuiStyle(fg = TuiColor.White),
    placeholderStyle: TuiStyle = TuiStyle(fg = TuiColor.BrightBlack),
) {
    var cursorPos by remember { mutableIntStateOf(value.length) }
    val clampedCursor = cursorPos.coerceIn(0, value.length)
    if (clampedCursor != cursorPos) cursorPos = clampedCursor

    val termWidth = LocalTerminalSize.current.width
    val maxVisibleCols = (modifier.width ?: (termWidth - 8)).coerceAtLeast(12)

    val displayed = when {
        value.isEmpty() -> placeholder
        secret -> "•".repeat(value.length)
        else -> value
    }
    val textToShow = formatTextFieldWindow(
        displayed = displayed,
        isEmpty = value.isEmpty(),
        focused = focused,
        cursor = clampedCursor,
        maxCols = maxVisibleCols,
    )
    val activeStyle = if (value.isEmpty()) placeholderStyle else style
    val interactiveModifier = if (focused) {
        modifier
            .onKeyEvent { ev ->
                handleTextFieldKey(
                    event = ev,
                    value = value,
                    cursor = clampedCursor,
                    onUpdate = { nextVal, nextCursor ->
                        cursorPos = nextCursor.coerceIn(0, nextVal.length)
                        if (nextVal != value) onValueChange(nextVal)
                    },
                    onSubmit = onSubmit,
                    onCancel = onCancel,
                )
            }
            .onPasteEvent { paste ->
                val sanitized = paste.text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
                if (sanitized.isEmpty()) return@onPasteEvent true
                val nextVal = value.substring(0, clampedCursor) + sanitized + value.substring(clampedCursor)
                cursorPos = clampedCursor + sanitized.length
                onValueChange(nextVal)
                true
            }
    } else {
        modifier
    }
    Text(text = textToShow, style = activeStyle, modifier = interactiveModifier)
}

private fun formatTextFieldWindow(
    displayed: String,
    isEmpty: Boolean,
    focused: Boolean,
    cursor: Int,
    maxCols: Int,
): String {
    if (isEmpty) {
        return if (focused) "█ $displayed" else displayed
    }
    if (!focused) return displayed
    val withCursor = buildString(displayed.length + 1) {
        append(displayed, 0, cursor.coerceIn(0, displayed.length))
        append('█')
        if (cursor < displayed.length) {
            append(displayed, cursor, displayed.length)
        }
    }
    if (withCursor.length <= maxCols) return withCursor
    val start = (cursor - maxCols + 2).coerceIn(0, (withCursor.length - maxCols).coerceAtLeast(0))
    val end = (start + maxCols).coerceAtMost(withCursor.length)
    return withCursor.substring(start, end)
}

private fun handleTextFieldKey(
    event: TuiEvent.Key,
    value: String,
    cursor: Int,
    onUpdate: (String, Int) -> Unit,
    onSubmit: (() -> Unit)?,
    onCancel: (() -> Unit)?,
): Boolean = when (val key = event.key) {
    TuiKey.Enter -> {
        onSubmit?.invoke()
        true
    }
    TuiKey.Escape -> {
        onCancel?.invoke()
        onCancel != null
    }
    TuiKey.Left -> {
        onUpdate(value, (cursor - 1).coerceAtLeast(0))
        true
    }
    TuiKey.Right -> {
        onUpdate(value, (cursor + 1).coerceAtMost(value.length))
        true
    }
    TuiKey.Home -> {
        onUpdate(value, 0)
        true
    }
    TuiKey.End -> {
        onUpdate(value, value.length)
        true
    }
    TuiKey.Backspace -> {
        if (cursor > 0) {
            onUpdate(value.removeRange(cursor - 1, cursor), cursor - 1)
        }
        true
    }
    TuiKey.Delete -> {
        if (cursor < value.length) {
            onUpdate(value.removeRange(cursor, cursor + 1), cursor)
        }
        true
    }
    is TuiKey.Character -> handleTextFieldChar(event, key.char, value, cursor, onUpdate)
    else -> false
}

private fun handleTextFieldChar(
    event: TuiEvent.Key,
    ch: Char,
    value: String,
    cursor: Int,
    onUpdate: (String, Int) -> Unit,
): Boolean {
    if (event.modifiers.ctrl) {
        return when (ch.lowercaseChar()) {
            'a' -> { onUpdate(value, 0); true }
            'e' -> { onUpdate(value, value.length); true }
            'u' -> { onUpdate(value.substring(cursor), 0); true }
            'k' -> { onUpdate(value.substring(0, cursor), cursor); true }
            'w' -> {
                val before = value.substring(0, cursor).trimEnd()
                val cut = before.lastIndexOf(' ').let { if (it < 0) 0 else it + 1 }
                onUpdate(value.substring(0, cut) + value.substring(cursor), cut)
                true
            }
            else -> false
        }
    }
    if (event.modifiers.alt) return false
    val next = value.substring(0, cursor) + ch + value.substring(cursor)
    onUpdate(next, cursor + 1)
    return true
}

@Composable
public fun <T> LazyColumn(
    items: List<T>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: KtuiModifier = KtuiModifier.Empty,
    onActivate: ((index: Int, item: T) -> Unit)? = null,
    focused: Boolean = true,
    visibleRows: Int = 16,
    itemContent: @Composable (index: Int, item: T, selected: Boolean) -> Unit,
) {
    val safeRows = visibleRows.coerceAtLeast(1)
    val clampedSelected = if (items.isEmpty()) 0 else selectedIndex.coerceIn(0, items.lastIndex)
    var scrollOffset by remember { mutableIntStateOf(0) }

    if (clampedSelected < scrollOffset) {
        scrollOffset = clampedSelected
    } else if (clampedSelected >= scrollOffset + safeRows) {
        scrollOffset = (clampedSelected - safeRows + 1).coerceAtLeast(0)
    }
    val maxScroll = (items.size - safeRows).coerceAtLeast(0)
    if (scrollOffset > maxScroll) scrollOffset = maxScroll

    val interactiveMod = modifier
        .onMouseEvent { mouse ->
            when (mouse.button) {
                TuiMouseButton.WheelUp -> {
                    if (items.isNotEmpty()) onSelect((clampedSelected - 1).coerceAtLeast(0))
                    true
                }
                TuiMouseButton.WheelDown -> {
                    if (items.isNotEmpty()) onSelect((clampedSelected + 1).coerceAtMost(items.lastIndex))
                    true
                }
                else -> false
            }
        }
        .let { base ->
            if (!focused) base else base.onKeyEvent { ev ->
                handleLazyColumnKey(
                    event = ev,
                    items = items,
                    selected = clampedSelected,
                    pageSize = safeRows,
                    onSelect = onSelect,
                    onActivate = onActivate,
                )
            }
        }

    Column(modifier = interactiveMod) {
        val end = (scrollOffset + safeRows).coerceAtMost(items.size)
        for (index in scrollOffset until end) {
            val item = items[index]
            LazyColumnItemRow(
                index = index,
                item = item,
                selected = index == clampedSelected,
                onSelect = onSelect,
                onActivate = onActivate,
                itemContent = itemContent,
            )
        }
    }
}

@Composable
private fun <T> LazyColumnItemRow(
    index: Int,
    item: T,
    selected: Boolean,
    onSelect: (Int) -> Unit,
    onActivate: ((index: Int, item: T) -> Unit)?,
    itemContent: @Composable (index: Int, item: T, selected: Boolean) -> Unit,
) {
    Box(
        modifier = KtuiModifier.Empty
            .fillMaxWidth()
            .onClick {
                if (selected) onActivate?.invoke(index, item) else onSelect(index)
            },
    ) {
        itemContent(index, item, selected)
    }
}

private fun <T> handleLazyColumnKey(
    event: TuiEvent.Key,
    items: List<T>,
    selected: Int,
    pageSize: Int,
    onSelect: (Int) -> Unit,
    onActivate: ((Int, T) -> Unit)?,
): Boolean {
    if (items.isEmpty() || event.modifiers.ctrl || event.modifiers.alt) return false
    return when (val key = event.key) {
        TuiKey.Up -> {
            onSelect((selected - 1).coerceAtLeast(0))
            true
        }
        TuiKey.Down -> {
            onSelect((selected + 1).coerceAtMost(items.lastIndex))
            true
        }
        TuiKey.PageUp -> {
            onSelect((selected - pageSize).coerceAtLeast(0))
            true
        }
        TuiKey.PageDown -> {
            onSelect((selected + pageSize).coerceAtMost(items.lastIndex))
            true
        }
        TuiKey.Home -> {
            onSelect(0)
            true
        }
        TuiKey.End -> {
            onSelect(items.lastIndex)
            true
        }
        TuiKey.Enter -> {
            onActivate?.invoke(selected, items[selected])
            onActivate != null
        }
        is TuiKey.Character -> when (key.char) {
            'k' -> {
                onSelect((selected - 1).coerceAtLeast(0))
                true
            }
            'j' -> {
                onSelect((selected + 1).coerceAtMost(items.lastIndex))
                true
            }
            'g' -> {
                onSelect(0)
                true
            }
            'G' -> {
                onSelect(items.lastIndex)
                true
            }
            else -> false
        }
        else -> false
    }
}

@Composable
public fun Modal(
    title: String,
    width: Int = 60,
    height: Int = 16,
    borderStyle: TuiBorderStyle = TuiBorderStyle.Rounded,
    borderColor: TuiColor = TuiColor.Cyan,
    bgColor: TuiColor = TuiColor.Black,
    onDismiss: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    ComposeNode<KtuiModalNode, KtuiApplier>(
        factory = {
            KtuiModalNode(
                title = title,
                modalWidth = width,
                modalHeight = height,
                borderStyle = borderStyle,
                borderColor = borderColor,
                bgColor = bgColor,
                onDismiss = onDismiss,
            )
        },
        update = {
            set(title) { this.title = it }
            set(width) { this.modalWidth = it }
            set(height) { this.modalHeight = it }
            set(borderStyle) { this.borderStyle = it }
            set(borderColor) { this.borderColor = it }
            set(bgColor) { this.bgColor = it }
            set(onDismiss) { this.onDismiss = it }
        },
        content = content,
    )
}
