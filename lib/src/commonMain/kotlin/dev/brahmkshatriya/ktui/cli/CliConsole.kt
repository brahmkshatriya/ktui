package dev.brahmkshatriya.ktui.cli

import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiKey
import dev.brahmkshatriya.ktui.style.TuiColor
import dev.brahmkshatriya.ktui.style.TuiStyle
import dev.brahmkshatriya.ktui.style.UnicodeWidth
import dev.brahmkshatriya.ktui.terminal.TerminalBackend
import dev.brahmkshatriya.ktui.terminal.createPlatformTerminalBackend

public data class CliChoice(
    public val id: String,
    public val label: String,
    public val detail: String? = null,
)

/**
 * Reusable terminal console helpers for one-shot CLI subcommands (ANSI styling, prompts,
 * interactive arrow-key choosers, tables, and live single-line progress).
 */
public class CliConsole(
    public val backend: TerminalBackend = createPlatformTerminalBackend(),
) {
    public val isInteractive: Boolean
        get() = backend.isInteractive

    public val supportsColor: Boolean
        get() = backend.supportsColor

    public fun print(text: String) {
        backend.write(text)
    }

    public fun println(text: String = "") {
        backend.write("$text\n")
    }

    public fun error(text: String) {
        backend.writeErr("$text\n")
    }

    public fun styled(text: String, style: TuiStyle): String =
        if (!supportsColor || style == TuiStyle.Default) text else "${style.toAnsiSgr()}$text\u001b[0m"

    public fun prompt(
        label: String,
        default: String? = null,
        secret: Boolean = false,
    ): String? {
        if (!isInteractive) return default
        val defaultHint = if (!secret && !default.isNullOrEmpty()) " [$default]" else ""
        val promptText = styled("$label$defaultHint: ", TuiStyle(fg = TuiColor.Cyan, bold = true))
        val raw = backend.readLine(promptText, secret = secret) ?: return null
        val trimmed = raw.trimEnd('\r', '\n')
        return trimmed.ifEmpty { default ?: "" }
    }

    public fun confirm(
        message: String,
        default: Boolean = false,
    ): Boolean {
        if (!isInteractive) return default
        val hint = if (default) "[Y/n]" else "[y/N]"
        val promptText = styled("$message $hint ", TuiStyle(fg = TuiColor.Yellow, bold = true))
        val answer = backend.readLine(promptText, secret = false)?.trim()?.lowercase() ?: return default
        return when (answer) {
            "y", "yes" -> true
            "n", "no" -> false
            "" -> default
            else -> default
        }
    }

    public fun choose(
        title: String,
        options: List<CliChoice>,
    ): String? {
        if (options.isEmpty()) return null
        if (!isInteractive) return null
        return chooseInteractiveArrowKeys(title, options)
    }

    public fun printTable(
        headers: List<String>,
        rows: List<List<String>>,
    ) {
        val columnCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
        if (columnCount == 0) return
        val widths = IntArray(columnCount)
        for (c in headers.indices) {
            widths[c] = maxOf(widths[c], UnicodeWidth.stringWidth(headers[c]))
        }
        for (row in rows) {
            for (c in row.indices) {
                widths[c] = maxOf(widths[c], UnicodeWidth.stringWidth(row[c]))
            }
        }
        if (headers.isNotEmpty()) {
            val headerLine = formatRow(headers, widths)
            println(styled(headerLine, TuiStyle(bold = true)))
            println(styled(widths.joinToString("  ") { "─".repeat(it.coerceAtLeast(1)) }, TuiStyle(dim = true)))
        }
        for (row in rows) {
            println(formatRow(row, widths))
        }
    }

    public fun progressLine(): ProgressLine = ProgressLine(this)

    private fun chooseInteractiveArrowKeys(title: String, options: List<CliChoice>): String? {
        var selected = 0
        println(styled(title, TuiStyle(fg = TuiColor.Cyan, bold = true)))
        backend.enterRawMode()
        var renderedLines = 0
        try {
            while (true) {
                if (renderedLines > 0) {
                    backend.write("\u001b[${renderedLines}A")
                }
                renderedLines = options.size + 1
                for (idx in options.indices) {
                    val opt = options[idx]
                    val prefix = if (idx == selected) styled("❯ ", TuiStyle(fg = TuiColor.Green, bold = true)) else "  "
                    val label = if (idx == selected) styled(opt.label, TuiStyle(bold = true)) else opt.label
                    val detail = opt.detail?.takeIf(String::isNotBlank)?.let {
                        " " + styled("($it)", TuiStyle(dim = true))
                    }.orEmpty()
                    backend.write("\r\u001b[2K$prefix$label$detail\r\n")
                }
                backend.write("\r\u001b[2K" + styled("↑/↓ select • Enter confirm • Esc cancel", TuiStyle(dim = true)) + "\r\n")

                val event = backend.pollEvent(timeoutMs = 100) as? TuiEvent.Key ?: continue
                if (event.isCtrlC) return null
                when (event.key) {
                    TuiKey.Escape -> return null
                    TuiKey.Enter -> return options[selected].id
                    TuiKey.Up -> selected = (selected - 1 + options.size) % options.size
                    TuiKey.Down -> selected = (selected + 1) % options.size
                    is TuiKey.Character -> when (event.key.char) {
                        'k' -> selected = (selected - 1 + options.size) % options.size
                        'j' -> selected = (selected + 1) % options.size
                        'q' -> return null
                    }
                    else -> Unit
                }
            }
        } finally {
            backend.exitRawMode()
        }
    }

    private fun formatRow(cells: List<String>, widths: IntArray): String =
        widths.indices.joinToString("  ") { col ->
            val text = cells.getOrElse(col) { "" }
            val pad = (widths[col] - UnicodeWidth.stringWidth(text)).coerceAtLeast(0)
            text + " ".repeat(pad)
        }
}

public class ProgressLine internal constructor(
    private val console: CliConsole,
) {
    private var active = false

    public fun update(message: String) {
        if (console.isInteractive) {
            console.print("\r\u001b[2K$message")
            active = true
        } else {
            console.println(message)
        }
    }

    public fun finish(finalMessage: String? = null) {
        if (console.isInteractive && active) {
            console.print("\r\u001b[2K")
            active = false
        }
        if (finalMessage != null) {
            console.println(finalMessage)
        }
    }
}
