package dev.brahmkshatriya.ktui.compose

import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.style.TuiBorderStyle
import dev.brahmkshatriya.ktui.style.TuiColor

public data class KtuiPadding(
    public val top: Int = 0,
    public val bottom: Int = 0,
    public val start: Int = 0,
    public val end: Int = 0,
) {
    public val horizontal: Int get() = start + end
    public val vertical: Int get() = top + bottom

    public companion object {
        public val Zero: KtuiPadding = KtuiPadding()
    }
}

/**
 * Immutable layout, styling, focus, and input modifier for `ktui` composables.
 */
public data class KtuiModifier(
    public val fillMaxWidth: Boolean = false,
    public val fillMaxHeight: Boolean = false,
    public val width: Int? = null,
    public val height: Int? = null,
    public val minWidth: Int = 0,
    public val minHeight: Int = 0,
    public val maxWidth: Int? = null,
    public val maxHeight: Int? = null,
    public val weight: Float = 0f,
    public val padding: KtuiPadding = KtuiPadding.Zero,
    public val background: TuiColor? = null,
    public val border: TuiBorderStyle = TuiBorderStyle.None,
    public val borderColor: TuiColor = TuiColor.Default,
    public val borderTitle: String? = null,
    public val focusId: String? = null,
    public val focusEnabled: Boolean = true,
    public val onKey: ((TuiEvent.Key) -> Boolean)? = null,
    public val onClick: (() -> Unit)? = null,
    public val onMouse: ((TuiEvent.Mouse) -> Boolean)? = null,
    public val onPaste: ((TuiEvent.Paste) -> Boolean)? = null,
) {
    public fun fillMaxSize(): KtuiModifier = copy(fillMaxWidth = true, fillMaxHeight = true)
    public fun fillMaxWidth(): KtuiModifier = copy(fillMaxWidth = true)
    public fun fillMaxHeight(): KtuiModifier = copy(fillMaxHeight = true)
    public fun width(cols: Int): KtuiModifier = copy(width = cols.coerceAtLeast(0))
    public fun height(rows: Int): KtuiModifier = copy(height = rows.coerceAtLeast(0))
    public fun minWidth(cols: Int): KtuiModifier = copy(minWidth = cols.coerceAtLeast(0))
    public fun minHeight(rows: Int): KtuiModifier = copy(minHeight = rows.coerceAtLeast(0))
    public fun maxWidth(cols: Int): KtuiModifier = copy(maxWidth = cols.coerceAtLeast(0))
    public fun maxHeight(rows: Int): KtuiModifier = copy(maxHeight = rows.coerceAtLeast(0))
    public fun weight(weight: Float): KtuiModifier = copy(weight = weight.coerceAtLeast(0f))

    public fun padding(all: Int): KtuiModifier = copy(
        padding = KtuiPadding(
            top = all.coerceAtLeast(0),
            bottom = all.coerceAtLeast(0),
            start = all.coerceAtLeast(0),
            end = all.coerceAtLeast(0),
        ),
    )

    public fun padding(horizontal: Int = 0, vertical: Int = 0): KtuiModifier = copy(
        padding = KtuiPadding(
            top = vertical.coerceAtLeast(0),
            bottom = vertical.coerceAtLeast(0),
            start = horizontal.coerceAtLeast(0),
            end = horizontal.coerceAtLeast(0),
        ),
    )

    public fun padding(
        top: Int = 0,
        bottom: Int = 0,
        start: Int = 0,
        end: Int = 0,
    ): KtuiModifier = copy(
        padding = KtuiPadding(
            top = top.coerceAtLeast(0),
            bottom = bottom.coerceAtLeast(0),
            start = start.coerceAtLeast(0),
            end = end.coerceAtLeast(0),
        ),
    )

    public fun background(color: TuiColor): KtuiModifier = copy(background = color)

    public fun border(
        style: TuiBorderStyle = TuiBorderStyle.Rounded,
        color: TuiColor = TuiColor.Default,
        title: String? = null,
    ): KtuiModifier = copy(border = style, borderColor = color, borderTitle = title)

    public fun focusable(id: String, enabled: Boolean = true): KtuiModifier =
        copy(focusId = id, focusEnabled = enabled)

    public fun onKeyEvent(handler: (TuiEvent.Key) -> Boolean): KtuiModifier {
        val prev = onKey
        return copy(
            onKey = if (prev == null) {
                handler
            } else {
                { ev -> handler(ev) || prev(ev) }
            },
        )
    }

    public fun onClick(handler: () -> Unit): KtuiModifier = copy(onClick = handler)

    public fun onMouseEvent(handler: (TuiEvent.Mouse) -> Boolean): KtuiModifier {
        val prev = onMouse
        return copy(
            onMouse = if (prev == null) {
                handler
            } else {
                { ev -> handler(ev) || prev(ev) }
            },
        )
    }

    public fun onPasteEvent(handler: (TuiEvent.Paste) -> Boolean): KtuiModifier {
        val prev = onPaste
        return copy(
            onPaste = if (prev == null) {
                handler
            } else {
                { ev -> handler(ev) || prev(ev) }
            },
        )
    }

    public companion object {
        public val Empty: KtuiModifier = KtuiModifier()
    }
}
