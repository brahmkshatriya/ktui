package dev.brahmkshatriya.ktui.render

import dev.brahmkshatriya.ktui.style.TuiBorderStyle
import dev.brahmkshatriya.ktui.style.TuiStyle
import dev.brahmkshatriya.ktui.style.UnicodeWidth

/**
 * Single terminal character cell inside a [ScreenBuffer].
 */
public data class ScreenCell(
    public val glyph: String = " ",
    public val style: TuiStyle = TuiStyle.Default,
    public val isContinuation: Boolean = false,
)

/**
 * 2D character cell grid backing `ktui` layout rendering and differential ANSI flushing.
 */
public class ScreenBuffer(
    public val width: Int,
    public val height: Int,
) {
    private val cells: Array<ScreenCell> = Array(width.coerceAtLeast(0) * height.coerceAtLeast(0)) {
        ScreenCell()
    }

    public fun clear(style: TuiStyle = TuiStyle.Default) {
        val blank = ScreenCell(" ", style, isContinuation = false)
        cells.fill(blank)
    }

    public fun get(x: Int, y: Int): ScreenCell {
        if (x !in 0 until width || y !in 0 until height) return ScreenCell()
        return cells[y * width + x]
    }

    public fun set(x: Int, y: Int, glyph: String, style: TuiStyle = TuiStyle.Default) {
        if (x !in 0 until width || y !in 0 until height) return
        val idx = y * width + x
        val existing = cells[idx]
        if (existing.isContinuation && x > 0) {
            cells[idx - 1] = ScreenCell(" ", existing.style, isContinuation = false)
        }
        cells[idx] = ScreenCell(glyph, style, isContinuation = false)
    }

    public fun fillRect(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        glyph: String = " ",
        style: TuiStyle = TuiStyle.Default,
    ) {
        val x0 = x.coerceIn(0, width)
        val y0 = y.coerceIn(0, height)
        val x1 = (x + w).coerceIn(0, width)
        val y1 = (y + h).coerceIn(0, height)
        val cell = ScreenCell(glyph, style, isContinuation = false)
        for (row in y0 until y1) {
            val rowStart = row * width
            for (col in x0 until x1) {
                cells[rowStart + col] = cell
            }
        }
    }

    public fun drawText(
        x: Int,
        y: Int,
        text: String,
        style: TuiStyle = TuiStyle.Default,
        maxWidth: Int = width - x,
    ): Int {
        if (y !in 0 until height || maxWidth <= 0) return 0
        val limitX = (x + maxWidth).coerceAtMost(width)
        var col = x
        var i = 0
        while (i < text.length && col < limitX) {
            val cp = UnicodeWidth.codePointAt(text, i)
            val step = if (cp > 0xFFFF) 2 else 1
            val w = UnicodeWidth.codePointWidth(cp)
            if (w == 0) {
                i += step
                continue
            }
            if (w == 2 && col + 1 >= limitX) break
            if (col >= 0) {
                val glyph = text.substring(i, i + step)
                cells[y * width + col] = ScreenCell(glyph, style, isContinuation = false)
                if (w == 2 && col + 1 < width) {
                    cells[y * width + col + 1] = ScreenCell("", style, isContinuation = true)
                }
            }
            col += w
            i += step
        }
        return (col - x).coerceAtLeast(0)
    }

    public fun drawBox(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        border: TuiBorderStyle,
        style: TuiStyle = TuiStyle.Default,
        title: String? = null,
    ) {
        if (border == TuiBorderStyle.None || w < 2 || h < 2) return
        val right = x + w - 1
        val bottom = y + h - 1
        set(x, y, border.topLeft.toString(), style)
        set(right, y, border.topRight.toString(), style)
        set(x, bottom, border.bottomLeft.toString(), style)
        set(right, bottom, border.bottomRight.toString(), style)

        val hChar = border.horizontal.toString()
        for (col in (x + 1) until right) {
            set(col, y, hChar, style)
            set(col, bottom, hChar, style)
        }
        val vChar = border.vertical.toString()
        for (row in (y + 1) until bottom) {
            set(x, row, vChar, style)
            set(right, row, vChar, style)
        }
        val cleanTitle = title?.trim()?.takeIf(String::isNotEmpty)
        if (cleanTitle != null && w >= 6) {
            val truncated = UnicodeWidth.truncate(" $cleanTitle ", w - 4)
            drawText(x + 2, y, truncated, style, maxWidth = w - 4)
        }
    }

    public fun copyFrom(other: ScreenBuffer) {
        if (other.width != width || other.height != height) return
        other.cells.copyInto(cells)
    }

    public fun toPlainText(): String = buildString {
        for (row in 0 until height) {
            if (row > 0) append('\n')
            val line = StringBuilder()
            for (col in 0 until width) {
                val cell = cells[row * width + col]
                if (!cell.isContinuation) line.append(cell.glyph)
            }
            append(line.toString().trimEnd())
        }
    }
}
