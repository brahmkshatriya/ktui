@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)

package dev.brahmkshatriya.ktui.terminal

import dev.brahmkshatriya.ktui.input.AnsiInputParser
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiSize
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.posix.SIGWINCH
import platform.posix.STDERR_FILENO
import platform.posix.STDIN_FILENO
import platform.posix.STDOUT_FILENO
import platform.posix.TCSAFLUSH
import platform.posix.getenv
import platform.posix.isatty
import platform.posix.read
import platform.posix.signal
import platform.posix.tcgetattr
import platform.posix.tcsetattr
import platform.posix.termios
import platform.posix.write

internal expect fun posixConfigureRawTermios(raw: termios)
internal expect fun posixDisableEchoTermios(t: termios)
internal expect fun posixQueryTerminalSize(fd: Int): TuiSize?
internal expect fun posixPollStdin(timeoutMs: Int): Boolean

private val posixResizePending = AtomicBoolean(false)

private fun handleSigWinch(@Suppress("UNUSED_PARAMETER") sig: Int) {
    posixResizePending.store(true)
}

public actual fun createPlatformTerminalBackend(): TerminalBackend = PosixTerminalBackend()

internal class PosixTerminalBackend : TerminalBackend {
    private val parser = AnsiInputParser()
    private val queuedEvents = ArrayDeque<TuiEvent>()
    private var savedTermios: CPointer<termios>? = null
    private var inRawMode = false

    override val isInteractive: Boolean
        get() = isatty(STDIN_FILENO) != 0 && isatty(STDOUT_FILENO) != 0

    override val supportsColor: Boolean
        get() {
            if (!isInteractive) return false
            val noColor = getenv("NO_COLOR")?.toKString()
            if (!noColor.isNullOrEmpty()) return false
            val term = getenv("TERM")?.toKString()
            return term != "dumb"
        }

    override fun size(): TuiSize {
        posixQueryTerminalSize(STDOUT_FILENO)?.let { return it }
        val cols = getenv("COLUMNS")?.toKString()?.toIntOrNull()?.takeIf { it > 0 } ?: TuiSize.Default.width
        val rows = getenv("LINES")?.toKString()?.toIntOrNull()?.takeIf { it > 0 } ?: TuiSize.Default.height
        return TuiSize(cols, rows)
    }

    override fun enterRawMode() {
        if (inRawMode || !isInteractive) return
        val saved = nativeHeap.alloc<termios>()
        if (tcgetattr(STDIN_FILENO, saved.ptr) != 0) {
            nativeHeap.free(saved.rawPtr)
            return
        }
        savedTermios = saved.ptr
        memScoped {
            val raw = alloc<termios>()
            tcgetattr(STDIN_FILENO, raw.ptr)
            posixConfigureRawTermios(raw)
            tcsetattr(STDIN_FILENO, TCSAFLUSH, raw.ptr)
        }
        signal(SIGWINCH, staticCFunction(::handleSigWinch))
        inRawMode = true
    }

    override fun exitRawMode() {
        if (!inRawMode) return
        savedTermios?.let { saved ->
            tcsetattr(STDIN_FILENO, TCSAFLUSH, saved)
            nativeHeap.free(saved.rawValue)
        }
        savedTermios = null
        inRawMode = false
    }

    override fun write(text: String) {
        writeAll(STDOUT_FILENO, text.encodeToByteArray())
    }

    override fun writeErr(text: String) {
        writeAll(STDERR_FILENO, text.encodeToByteArray())
    }

    override fun pollResize(): TuiSize? {
        if (!posixResizePending.exchange(false)) return null
        return size()
    }

    override fun pollEvent(timeoutMs: Int): TuiEvent? {
        pollResize()?.let { return TuiEvent.Resize(it) }
        if (queuedEvents.isNotEmpty()) return queuedEvents.removeFirst()

        val waitMs = if (parser.hasPendingBytes()) minOf(timeoutMs, 25) else timeoutMs
        if (!posixPollStdin(waitMs)) {
            pollResize()?.let { return TuiEvent.Resize(it) }
            return parser.flushPendingEscape()
        }
        val buf = ByteArray(128)
        val n = buf.usePinned { pinned ->
            read(STDIN_FILENO, pinned.addressOf(0), buf.size.toULong()).toInt()
        }
        if (n <= 0) return parser.flushPendingEscape()
        for (ev in parser.feed(buf, n)) {
            queuedEvents.addLast(ev)
        }
        return queuedEvents.removeFirstOrNull()
    }

    override fun readLine(prompt: String?, secret: Boolean): String? {
        if (!prompt.isNullOrEmpty()) write(prompt)
        if (!secret || !isInteractive) {
            return readlnOrNull()
        }
        return memScoped {
            val orig = alloc<termios>()
            val hasOrig = tcgetattr(STDIN_FILENO, orig.ptr) == 0
            if (hasOrig) {
                val noEcho = alloc<termios>()
                tcgetattr(STDIN_FILENO, noEcho.ptr)
                posixDisableEchoTermios(noEcho)
                tcsetattr(STDIN_FILENO, TCSAFLUSH, noEcho.ptr)
            }
            try {
                readlnOrNull().also { write("\n") }
            } finally {
                if (hasOrig) tcsetattr(STDIN_FILENO, TCSAFLUSH, orig.ptr)
            }
        }
    }

    override fun close() {
        exitRawMode()
    }

    private fun writeAll(fd: Int, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        bytes.usePinned { pinned ->
            var written = 0
            while (written < bytes.size) {
                val n = write(fd, pinned.addressOf(written), (bytes.size - written).toULong()).toInt()
                if (n <= 0) break
                written += n
            }
        }
    }
}
