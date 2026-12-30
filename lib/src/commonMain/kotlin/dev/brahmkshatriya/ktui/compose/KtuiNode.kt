package dev.brahmkshatriya.ktui.compose

import androidx.compose.runtime.AbstractApplier
import dev.brahmkshatriya.ktui.render.ScreenBuffer
import dev.brahmkshatriya.ktui.style.TuiBorderStyle
import dev.brahmkshatriya.ktui.style.TuiColor
import dev.brahmkshatriya.ktui.style.TuiStyle
import dev.brahmkshatriya.ktui.style.UnicodeWidth
import kotlin.math.roundToInt

/**
 * Base layout and rendering node managed by Compose Runtime via [KtuiApplier].
 */
public sealed class KtuiNode {
    public var modifier: KtuiModifier = KtuiModifier.Empty
    public val children: MutableList<KtuiNode> = mutableListOf()

    public var layoutX: Int = 0
        internal set
    public var layoutY: Int = 0
        internal set
    public var layoutW: Int = 0
        internal set
    public var layoutH: Int = 0
        internal set

    protected fun borderInset(): Int = if (modifier.border != TuiBorderStyle.None) 1 else 0
    protected fun insetHorizontal(): Int = borderInset() * 2 + modifier.padding.horizontal
    protected fun insetVertical(): Int = borderInset() * 2 + modifier.padding.vertical

    internal fun clampWidth(raw: Int, available: Int): Int {
        var w = modifier.width ?: if (modifier.fillMaxWidth) available else raw
        w = w.coerceAtLeast(modifier.minWidth)
        modifier.maxWidth?.let { w = w.coerceAtMost(it) }
        return w.coerceIn(0, available.coerceAtLeast(0))
    }

    internal fun clampHeight(raw: Int, available: Int): Int {
        var h = modifier.height ?: if (modifier.fillMaxHeight) available else raw
        h = h.coerceAtLeast(modifier.minHeight)
        modifier.maxHeight?.let { h = h.coerceAtMost(it) }
        return h.coerceIn(0, available.coerceAtLeast(0))
    }

    public open fun measureWidth(maxW: Int): Int =
        clampWidth(insetHorizontal(), maxW)

    public open fun measureHeight(maxW: Int, maxH: Int): Int =
        clampHeight(insetVertical(), maxH)

    public open fun layout(x: Int, y: Int, w: Int, h: Int) {
        layoutX = x
        layoutY = y
        layoutW = w.coerceAtLeast(0)
        layoutH = h.coerceAtLeast(0)
    }

    public open fun render(buffer: ScreenBuffer) {
        renderChrome(buffer)
        for (child in children) {
            if (child !is KtuiModalNode) child.render(buffer)
        }
    }

    protected fun renderChrome(buffer: ScreenBuffer) {
        if (layoutW <= 0 || layoutH <= 0) return
        val bg = modifier.background
        if (bg != null) {
            buffer.fillRect(layoutX, layoutY, layoutW, layoutH, " ", TuiStyle(bg = bg))
        }
        if (modifier.border != TuiBorderStyle.None) {
            val borderStyle = TuiStyle(
                fg = modifier.borderColor,
                bg = bg ?: TuiColor.Default,
            )
            buffer.drawBox(
                x = layoutX,
                y = layoutY,
                w = layoutW,
                h = layoutH,
                border = modifier.border,
                style = borderStyle,
                title = modifier.borderTitle,
            )
        }
    }

    protected fun innerX(): Int = layoutX + borderInset() + modifier.padding.start
    protected fun innerY(): Int = layoutY + borderInset() + modifier.padding.top
    protected fun innerW(): Int = (layoutW - insetHorizontal()).coerceAtLeast(0)
    protected fun innerH(): Int = (layoutH - insetVertical()).coerceAtLeast(0)

    internal fun containsPoint(x: Int, y: Int): Boolean =
        x in layoutX until (layoutX + layoutW) && y in layoutY until (layoutY + layoutH)
}

internal class KtuiRootNode : KtuiNode() {
    override fun layout(x: Int, y: Int, w: Int, h: Int) {
        super.layout(x, y, w, h)
        for (child in children) {
            if (child is KtuiModalNode) {
                layoutModal(child, w, h)
            } else {
                child.layout(x, y, w, h)
            }
        }
    }

    override fun render(buffer: ScreenBuffer) {
        for (child in children) {
            if (child !is KtuiModalNode) child.render(buffer)
        }
        // Render modals on top of everything else
        for (modal in collectModals(this)) {
            layoutModal(modal, layoutW, layoutH)
            modal.render(buffer)
        }
    }

    private fun layoutModal(modal: KtuiModalNode, screenW: Int, screenH: Int) {
        val mw = modal.modalWidth.coerceIn(10, (screenW - 2).coerceAtLeast(10))
        val mh = modal.modalHeight.coerceIn(5, (screenH - 2).coerceAtLeast(5))
        val mx = ((screenW - mw) / 2).coerceAtLeast(0)
        val my = ((screenH - mh) / 2).coerceAtLeast(0)
        modal.layout(mx, my, mw, mh)
    }

    internal fun collectModals(node: KtuiNode, out: MutableList<KtuiModalNode> = mutableListOf()): List<KtuiModalNode> {
        for (child in node.children) {
            if (child is KtuiModalNode) {
                out += child
            } else {
                collectModals(child, out)
            }
        }
        return out
    }
}

internal class KtuiBoxNode : KtuiNode() {
    override fun measureWidth(maxW: Int): Int {
        val innerMax = (maxW - insetHorizontal()).coerceAtLeast(0)
        val contentW = children.filter { it !is KtuiModalNode }.maxOfOrNull { it.measureWidth(innerMax) } ?: 0
        return clampWidth(contentW + insetHorizontal(), maxW)
    }

    override fun measureHeight(maxW: Int, maxH: Int): Int {
        val innerMaxW = (maxW - insetHorizontal()).coerceAtLeast(0)
        val innerMaxH = (maxH - insetVertical()).coerceAtLeast(0)
        val contentH = children.filter { it !is KtuiModalNode }.maxOfOrNull { it.measureHeight(innerMaxW, innerMaxH) } ?: 0
        return clampHeight(contentH + insetVertical(), maxH)
    }

    override fun layout(x: Int, y: Int, w: Int, h: Int) {
        super.layout(x, y, w, h)
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        val ih = innerH()
        for (child in children) {
            if (child is KtuiModalNode) continue
            val cw = if (child.modifier.fillMaxWidth) iw else child.measureWidth(iw)
            val ch = if (child.modifier.fillMaxHeight) ih else child.measureHeight(cw, ih)
            child.layout(ix, iy, cw, ch)
        }
    }
}

internal class KtuiRowNode(var gap: Int = 0) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int {
        val visible = children.filter { it !is KtuiModalNode }
        val innerMax = (maxW - insetHorizontal()).coerceAtLeast(0)
        val gaps = if (visible.size > 1) gap * (visible.size - 1) else 0
        val total = visible.sumOf { it.measureWidth(innerMax) } + gaps
        return clampWidth(total + insetHorizontal(), maxW)
    }

    override fun measureHeight(maxW: Int, maxH: Int): Int {
        val visible = children.filter { it !is KtuiModalNode }
        val innerMaxW = (maxW - insetHorizontal()).coerceAtLeast(0)
        val innerMaxH = (maxH - insetVertical()).coerceAtLeast(0)
        val maxChildH = visible.maxOfOrNull { it.measureHeight(innerMaxW, innerMaxH) } ?: 0
        return clampHeight(maxChildH + insetVertical(), maxH)
    }

    override fun layout(x: Int, y: Int, w: Int, h: Int) {
        super.layout(x, y, w, h)
        val visible = children.filter { it !is KtuiModalNode }
        if (visible.isEmpty()) return
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        val ih = innerH()
        val totalGap = if (visible.size > 1) gap * (visible.size - 1) else 0
        val usableW = (iw - totalGap).coerceAtLeast(0)

        var fixedSum = 0
        var totalWeight = 0f
        val measured = IntArray(visible.size)
        for (i in visible.indices) {
            val child = visible[i]
            if (child.modifier.weight > 0f) {
                totalWeight += child.modifier.weight
            } else {
                val cw = child.measureWidth((usableW - fixedSum).coerceAtLeast(0))
                measured[i] = cw
                fixedSum += cw
            }
        }
        val remaining = (usableW - fixedSum).coerceAtLeast(0)
        var cursorX = ix
        var usedWeighted = 0
        val lastWeighted = visible.indexOfLast { it.modifier.weight > 0f }

        for (i in visible.indices) {
            val child = visible[i]
            val cw = if (child.modifier.weight > 0f && totalWeight > 0f) {
                val share = if (i == lastWeighted) {
                    (remaining - usedWeighted).coerceAtLeast(0)
                } else {
                    ((remaining * (child.modifier.weight / totalWeight)).roundToInt())
                        .coerceAtMost((remaining - usedWeighted).coerceAtLeast(0))
                }
                usedWeighted += share
                share
            } else {
                measured[i]
            }
            val ch = if (child.modifier.fillMaxHeight) ih else child.measureHeight(cw, ih)
            child.layout(cursorX, iy, cw, ch)
            cursorX += cw + gap
        }
    }
}

internal class KtuiColumnNode(var gap: Int = 0) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int {
        val visible = children.filter { it !is KtuiModalNode }
        val innerMax = (maxW - insetHorizontal()).coerceAtLeast(0)
        val maxChildW = visible.maxOfOrNull { it.measureWidth(innerMax) } ?: 0
        return clampWidth(maxChildW + insetHorizontal(), maxW)
    }

    override fun measureHeight(maxW: Int, maxH: Int): Int {
        val visible = children.filter { it !is KtuiModalNode }
        val innerMaxW = (maxW - insetHorizontal()).coerceAtLeast(0)
        val innerMaxH = (maxH - insetVertical()).coerceAtLeast(0)
        val gaps = if (visible.size > 1) gap * (visible.size - 1) else 0
        val total = visible.sumOf { it.measureHeight(innerMaxW, innerMaxH) } + gaps
        return clampHeight(total + insetVertical(), maxH)
    }

    override fun layout(x: Int, y: Int, w: Int, h: Int) {
        super.layout(x, y, w, h)
        val visible = children.filter { it !is KtuiModalNode }
        if (visible.isEmpty()) return
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        val ih = innerH()
        val totalGap = if (visible.size > 1) gap * (visible.size - 1) else 0
        val usableH = (ih - totalGap).coerceAtLeast(0)

        var fixedSum = 0
        var totalWeight = 0f
        val measured = IntArray(visible.size)
        for (i in visible.indices) {
            val child = visible[i]
            if (child.modifier.weight > 0f) {
                totalWeight += child.modifier.weight
            } else {
                val ch = child.measureHeight(iw, (usableH - fixedSum).coerceAtLeast(0))
                measured[i] = ch
                fixedSum += ch
            }
        }
        val remaining = (usableH - fixedSum).coerceAtLeast(0)
        var cursorY = iy
        var usedWeighted = 0
        val lastWeighted = visible.indexOfLast { it.modifier.weight > 0f }

        for (i in visible.indices) {
            val child = visible[i]
            val ch = if (child.modifier.weight > 0f && totalWeight > 0f) {
                val share = if (i == lastWeighted) {
                    (remaining - usedWeighted).coerceAtLeast(0)
                } else {
                    ((remaining * (child.modifier.weight / totalWeight)).roundToInt())
                        .coerceAtMost((remaining - usedWeighted).coerceAtLeast(0))
                }
                usedWeighted += share
                share
            } else {
                measured[i]
            }
            val cw = if (child.modifier.fillMaxWidth) iw else child.measureWidth(iw)
            child.layout(ix, cursorY, cw, ch)
            cursorY += ch + gap
        }
    }
}

internal class KtuiTextNode(
    var text: String = "",
    var style: TuiStyle = TuiStyle.Default,
    var maxLines: Int = 1,
    var wrap: Boolean = false,
) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int {
        val raw = if (text.contains('\n')) {
            text.split('\n').maxOfOrNull { UnicodeWidth.stringWidth(it) } ?: 0
        } else {
            UnicodeWidth.stringWidth(text)
        }
        return clampWidth(raw + insetHorizontal(), maxW)
    }

    override fun measureHeight(maxW: Int, maxH: Int): Int {
        val innerMaxW = (maxW - insetHorizontal()).coerceAtLeast(1)
        val lines = computeLines(innerMaxW)
        val count = lines.size.coerceAtMost(maxLines.coerceAtLeast(1))
        return clampHeight(count + insetVertical(), maxH)
    }

    override fun render(buffer: ScreenBuffer) {
        renderChrome(buffer)
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        val ih = innerH()
        if (iw <= 0 || ih <= 0) return
        val effectiveStyle = if (modifier.background != null && style.bg == TuiColor.Default) {
            style.copy(bg = modifier.background!!)
        } else {
            style
        }
        val limit = minOf(ih, maxLines.coerceAtLeast(1))
        val lines = computeLines(iw)
        for (row in 0 until minOf(lines.size, limit)) {
            val line = if (row == limit - 1 && lines.size > limit) {
                UnicodeWidth.truncate(lines[row], iw)
            } else if (!wrap) {
                UnicodeWidth.truncate(lines[row], iw)
            } else {
                lines[row]
            }
            buffer.drawText(ix, iy + row, line, effectiveStyle, maxWidth = iw)
        }
    }

    private fun computeLines(maxW: Int): List<String> =
        if (wrap) UnicodeWidth.wrap(text, maxW) else text.split('\n')
}

internal class KtuiSpacerNode : KtuiNode() {
    override fun measureWidth(maxW: Int): Int = clampWidth(0, maxW)
    override fun measureHeight(maxW: Int, maxH: Int): Int = clampHeight(0, maxH)
}

internal class KtuiDividerNode(
    var char: Char = '─',
    var style: TuiStyle = TuiStyle(fg = TuiColor.BrightBlack),
    var vertical: Boolean = false,
) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int =
        if (vertical) clampWidth(1, maxW) else clampWidth(maxW, maxW)

    override fun measureHeight(maxW: Int, maxH: Int): Int =
        if (vertical) clampHeight(maxH, maxH) else clampHeight(1, maxH)

    override fun render(buffer: ScreenBuffer) {
        if (layoutW <= 0 || layoutH <= 0) return
        val glyph = char.toString()
        if (vertical) {
            for (y in layoutY until layoutY + layoutH) {
                buffer.set(layoutX, y, glyph, style)
            }
        } else {
            for (x in layoutX until layoutX + layoutW) {
                buffer.set(x, layoutY, glyph, style)
            }
        }
    }
}

internal class KtuiProgressBarNode(
    var progress: Float? = null,
    var label: String? = null,
    var fillStyle: TuiStyle = TuiStyle(fg = TuiColor.Cyan),
    var trackStyle: TuiStyle = TuiStyle(fg = TuiColor.BrightBlack),
    var labelStyle: TuiStyle = TuiStyle.Default,
    var pulseOffset: Int = 0,
) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int = clampWidth(maxW, maxW)
    override fun measureHeight(maxW: Int, maxH: Int): Int = clampHeight(1, maxH)

    override fun render(buffer: ScreenBuffer) {
        renderChrome(buffer)
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        if (iw <= 0 || innerH() <= 0) return
        val suffix = label?.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()
        val suffixW = UnicodeWidth.stringWidth(suffix)
        val barW = (iw - suffixW).coerceAtLeast(4).coerceAtMost(iw)

        val p = progress
        if (p != null) {
            val filled = (barW * p.coerceIn(0f, 1f)).roundToInt().coerceIn(0, barW)
            for (c in 0 until barW) {
                val glyph = if (c < filled) "━" else "─"
                val st = if (c < filled) fillStyle else trackStyle
                buffer.set(ix + c, iy, glyph, st)
            }
        } else {
            val thumbW = (barW / 4).coerceAtLeast(2)
            val start = if (barW > thumbW) pulseOffset % (barW - thumbW) else 0
            for (c in 0 until barW) {
                val active = c in start until (start + thumbW)
                buffer.set(ix + c, iy, if (active) "━" else "─", if (active) fillStyle else trackStyle)
            }
        }
        if (suffix.isNotEmpty() && barW < iw) {
            buffer.drawText(ix + barW, iy, suffix, labelStyle, maxWidth = iw - barW)
        }
    }
}

internal class KtuiSpectrumNode(
    var levels: List<Float> = emptyList(),
    var style: TuiStyle = TuiStyle(fg = TuiColor.Cyan),
) : KtuiNode() {
    override fun measureWidth(maxW: Int): Int = clampWidth(levels.size.coerceAtLeast(1), maxW)
    override fun measureHeight(maxW: Int, maxH: Int): Int = clampHeight(1, maxH)

    override fun render(buffer: ScreenBuffer) {
        renderChrome(buffer)
        val ix = innerX()
        val iy = innerY()
        val iw = innerW()
        if (iw <= 0 || innerH() <= 0 || levels.isEmpty()) return
        val count = minOf(iw, levels.size)
        for (i in 0 until count) {
            val v = levels[i].coerceIn(0f, 1f)
            val idx = (v * (BAR_GLYPHS.lastIndex)).roundToInt().coerceIn(0, BAR_GLYPHS.lastIndex)
            buffer.set(ix + i, iy, BAR_GLYPHS[idx].toString(), style)
        }
    }

    private companion object {
        val BAR_GLYPHS = charArrayOf(' ', '▁', '▂', '▃', '▄', '▅', '▆', '▇', '█')
    }
}

internal class KtuiModalNode(
    var title: String = "",
    var modalWidth: Int = 60,
    var modalHeight: Int = 16,
    var borderStyle: TuiBorderStyle = TuiBorderStyle.Rounded,
    var borderColor: TuiColor = TuiColor.Cyan,
    var bgColor: TuiColor = TuiColor.Black,
    var onDismiss: (() -> Unit)? = null,
) : KtuiNode() {
    override fun layout(x: Int, y: Int, w: Int, h: Int) {
        super.layout(x, y, w, h)
        val ix = layoutX + 2
        val iy = layoutY + 1
        val iw = (layoutW - 4).coerceAtLeast(0)
        val ih = (layoutH - 2).coerceAtLeast(0)
        for (child in children) {
            child.layout(ix, iy, iw, ih)
        }
    }

    override fun render(buffer: ScreenBuffer) {
        if (layoutW < 4 || layoutH < 3) return
        buffer.fillRect(layoutX, layoutY, layoutW, layoutH, " ", TuiStyle(bg = bgColor))
        buffer.drawBox(
            x = layoutX,
            y = layoutY,
            w = layoutW,
            h = layoutH,
            border = borderStyle,
            style = TuiStyle(fg = borderColor, bg = bgColor, bold = true),
            title = title,
        )
        for (child in children) {
            child.render(buffer)
        }
    }
}

internal class KtuiApplier(root: KtuiNode) : AbstractApplier<KtuiNode>(root) {
    override fun insertTopDown(index: Int, instance: KtuiNode) {
        current.children.add(index, instance)
    }

    override fun insertBottomUp(index: Int, instance: KtuiNode) = Unit

    override fun remove(index: Int, count: Int) {
        current.children.remove(index, count)
    }

    override fun move(from: Int, to: Int, count: Int) {
        current.children.move(from, to, count)
    }

    override fun onClear() {
        root.children.clear()
    }
}
