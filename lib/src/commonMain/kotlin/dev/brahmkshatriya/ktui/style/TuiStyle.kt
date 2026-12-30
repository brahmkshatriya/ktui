package dev.brahmkshatriya.ktui.style

/**
 * Terminal color value supporting default, 16-color ANSI, 256-color palette, and 24-bit TrueColor.
 */
public sealed interface TuiColor {
    public data object Default : TuiColor
    public data class Ansi16(public val code: Int) : TuiColor
    public data class Ansi256(public val code: Int) : TuiColor
    public data class Rgb(public val r: Int, public val g: Int, public val b: Int) : TuiColor

    public companion object {
        public val Black: TuiColor = Ansi16(0)
        public val Red: TuiColor = Ansi16(1)
        public val Green: TuiColor = Ansi16(2)
        public val Yellow: TuiColor = Ansi16(3)
        public val Blue: TuiColor = Ansi16(4)
        public val Magenta: TuiColor = Ansi16(5)
        public val Cyan: TuiColor = Ansi16(6)
        public val White: TuiColor = Ansi16(7)

        public val BrightBlack: TuiColor = Ansi16(8)
        public val BrightRed: TuiColor = Ansi16(9)
        public val BrightGreen: TuiColor = Ansi16(10)
        public val BrightYellow: TuiColor = Ansi16(11)
        public val BrightBlue: TuiColor = Ansi16(12)
        public val BrightMagenta: TuiColor = Ansi16(13)
        public val BrightCyan: TuiColor = Ansi16(14)
        public val BrightWhite: TuiColor = Ansi16(15)

        public fun hex(rgb: Int): Rgb = Rgb(
            r = (rgb shr 16) and 0xFF,
            g = (rgb shr 8) and 0xFF,
            b = rgb and 0xFF,
        )
    }
}

/**
 * Cell rendering attributes for foreground/background color and text decorations.
 */
public data class TuiStyle(
    public val fg: TuiColor = TuiColor.Default,
    public val bg: TuiColor = TuiColor.Default,
    public val bold: Boolean = false,
    public val dim: Boolean = false,
    public val italic: Boolean = false,
    public val underline: Boolean = false,
    public val reverse: Boolean = false,
) {
    public fun toAnsiSgr(): String {
        val codes = mutableListOf<String>()
        if (bold) codes += "1"
        if (dim) codes += "2"
        if (italic) codes += "3"
        if (underline) codes += "4"
        if (reverse) codes += "7"
        appendColorCode(codes, fg, isBackground = false)
        appendColorCode(codes, bg, isBackground = true)
        return if (codes.isEmpty()) "\u001b[0m" else "\u001b[0;${codes.joinToString(";")}m"
    }

    public companion object {
        public val Default: TuiStyle = TuiStyle()

        private fun appendColorCode(target: MutableList<String>, color: TuiColor, isBackground: Boolean) {
            when (color) {
                TuiColor.Default -> Unit
                is TuiColor.Ansi16 -> {
                    val idx = color.code.coerceIn(0, 15)
                    val base = if (idx < 8) {
                        if (isBackground) 40 + idx else 30 + idx
                    } else {
                        if (isBackground) 100 + (idx - 8) else 90 + (idx - 8)
                    }
                    target += base.toString()
                }
                is TuiColor.Ansi256 -> {
                    val prefix = if (isBackground) "48;5" else "38;5"
                    target += "$prefix;${color.code.coerceIn(0, 255)}"
                }
                is TuiColor.Rgb -> {
                    val prefix = if (isBackground) "48;2" else "38;2"
                    val r = color.r.coerceIn(0, 255)
                    val g = color.g.coerceIn(0, 255)
                    val b = color.b.coerceIn(0, 255)
                    target += "$prefix;$r;$g;$b"
                }
            }
        }
    }
}

/**
 * Box-drawing border glyph set for terminal containers.
 */
public enum class TuiBorderStyle(
    public val topLeft: Char,
    public val topRight: Char,
    public val bottomLeft: Char,
    public val bottomRight: Char,
    public val horizontal: Char,
    public val vertical: Char,
) {
    None(' ', ' ', ' ', ' ', ' ', ' '),
    Single('┌', '┐', '└', '┘', '─', '│'),
    Rounded('╭', '╮', '╰', '╯', '─', '│'),
    Double('╔', '╗', '╚', '╝', '═', '║'),
    Heavy('┏', '┓', '┗', '┛', '━', '┃'),
}
