@file:OptIn(ExperimentalForeignApi::class)

package dev.brahmkshatriya.ktui.terminal

import dev.brahmkshatriya.ktui.input.AnsiInputParser
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.posix.getenv
import platform.windows.CONSOLE_SCREEN_BUFFER_INFO
import platform.windows.ENABLE_ECHO_INPUT
import platform.windows.ENABLE_LINE_INPUT
import platform.windows.ENABLE_PROCESSED_INPUT
import platform.windows.ENABLE_VIRTUAL_TERMINAL_INPUT
import platform.windows.ENABLE_VIRTUAL_TERMINAL_PROCESSING
import platform.windows.GetConsoleMode
import platform.windows.GetConsoleScreenBufferInfo
import platform.windows.GetStdHandle
import platform.windows.INVALID_HANDLE_VALUE
import platform.windows.ReadFile
import platform.windows.STD_ERROR_HANDLE
import platform.windows.STD_INPUT_HANDLE
import platform.windows.STD_OUTPUT_HANDLE
import platform.windows.SetConsoleCP
import platform.windows.SetConsoleMode
import platform.windows.SetConsoleOutputCP
import platform.windows.WAIT_OBJECT_0
import platform.windows.WaitForSingleObject
import platform.windows.WriteFile

private const val UTF8_CODEPAGE: UInt = 65001u

public actual fun createPlatformTerminalBackend(): TerminalBackend = MingwTerminalBackend()

internal class MingwTerminalBackend : TerminalBackend {
    private val parser = AnsiInputParser()
    private val queuedEvents = ArrayDeque<TuiEvent>()
    private var savedInMode: UInt? = null
    private var savedOutMode: UInt? = null
    private var lastKnownSize: TuiSize = size()
    private var inRawMode = false

    override val isInteractive: Boolean
        get() = memScoped {
            val hIn = GetStdHandle(STD_INPUT_HANDLE)
            val hOut = GetStdHandle(STD_OUTPUT_HANDLE)
            if (hIn == INVALID_HANDLE_VALUE || hOut == INVALID_HANDLE_VALUE) return@memScoped false
            val mode = alloc<UIntVar>()
            GetConsoleMode(hIn, mode.ptr) != 0 && GetConsoleMode(hOut, mode.ptr) != 0
        }

    override val supportsColor: Boolean
        get() {
            if (!isInteractive) return false
            val noColor = getenv("NO_COLOR")?.toKString()
            return noColor.isNullOrEmpty()
        }

    override fun size(): TuiSize = memScoped {
        val hOut = GetStdHandle(STD_OUTPUT_HANDLE)
        val info = alloc<CONSOLE_SCREEN_BUFFER_INFO>()
        if (hOut != INVALID_HANDLE_VALUE && GetConsoleScreenBufferInfo(hOut, info.ptr) != 0) {
            val w = (info.srWindow.Right - info.srWindow.Left + 1).coerceAtLeast(1)
            val h = (info.srWindow.Bottom - info.srWindow.Top + 1).coerceAtLeast(1)
            return@memScoped TuiSize(w, h)
        }
        TuiSize.Default
    }

    override fun enterRawMode() {
        if (inRawMode || !isInteractive) return
        SetConsoleOutputCP(UTF8_CODEPAGE)
        SetConsoleCP(UTF8_CODEPAGE)
        memScoped {
            val hIn = GetStdHandle(STD_INPUT_HANDLE)
            val hOut = GetStdHandle(STD_OUTPUT_HANDLE)
            val inMode = alloc<UIntVar>()
            val outMode = alloc<UIntVar>()
            if (GetConsoleMode(hIn, inMode.ptr) != 0) {
                savedInMode = inMode.value
                val rawIn = (inMode.value and (ENABLE_ECHO_INPUT.toUInt() or ENABLE_LINE_INPUT.toUInt() or ENABLE_PROCESSED_INPUT.toUInt()).inv()) or
                    ENABLE_VIRTUAL_TERMINAL_INPUT.toUInt()
                SetConsoleMode(hIn, rawIn)
            }
            if (GetConsoleMode(hOut, outMode.ptr) != 0) {
                savedOutMode = outMode.value
                SetConsoleMode(hOut, outMode.value or ENABLE_VIRTUAL_TERMINAL_PROCESSING.toUInt())
            }
        }
        lastKnownSize = size()
        inRawMode = true
    }

    override fun exitRawMode() {
        if (!inRawMode) return
        val hIn = GetStdHandle(STD_INPUT_HANDLE)
        val hOut = GetStdHandle(STD_OUTPUT_HANDLE)
        savedInMode?.let { SetConsoleMode(hIn, it) }
        savedOutMode?.let { SetConsoleMode(hOut, it) }
        savedInMode = null
        savedOutMode = null
        inRawMode = false
    }

    override fun write(text: String) {
        writeHandle(STD_OUTPUT_HANDLE, text.encodeToByteArray())
    }

    override fun writeErr(text: String) {
        writeHandle(STD_ERROR_HANDLE, text.encodeToByteArray())
    }

    override fun pollResize(): TuiSize? {
        val current = size()
        if (current != lastKnownSize) {
            lastKnownSize = current
            return current
        }
        return null
    }

    override fun pollEvent(timeoutMs: Int): TuiEvent? {
        pollResize()?.let { return TuiEvent.Resize(it) }
        if (queuedEvents.isNotEmpty()) return queuedEvents.removeFirst()

        val hIn = GetStdHandle(STD_INPUT_HANDLE)
        val waitMs = if (parser.hasPendingBytes()) minOf(timeoutMs, 25) else timeoutMs
        val waited = WaitForSingleObject(hIn, waitMs.coerceAtLeast(0).toUInt())
        if (waited != WAIT_OBJECT_0) {
            pollResize()?.let { return TuiEvent.Resize(it) }
            return parser.flushPendingEscape()
        }
        val buf = ByteArray(128)
        val bytesRead = memScoped {
            val readVar = alloc<UIntVar>()
            buf.usePinned { pinned ->
                if (ReadFile(hIn, pinned.addressOf(0), buf.size.toUInt(), readVar.ptr, null) != 0) {
                    readVar.value.toInt()
                } else {
                    0
                }
            }
        }
        if (bytesRead <= 0) return parser.flushPendingEscape()
        for (ev in parser.feed(buf, bytesRead)) {
            queuedEvents.addLast(ev)
        }
        return queuedEvents.removeFirstOrNull()
    }

    override fun readLine(prompt: String?, secret: Boolean): String? {
        if (!prompt.isNullOrEmpty()) write(prompt)
        if (!secret || !isInteractive) return readlnOrNull()
        return memScoped {
            val hIn = GetStdHandle(STD_INPUT_HANDLE)
            val mode = alloc<UIntVar>()
            val hasMode = GetConsoleMode(hIn, mode.ptr) != 0
            if (hasMode) {
                SetConsoleMode(hIn, mode.value and ENABLE_ECHO_INPUT.toUInt().inv())
            }
            try {
                readlnOrNull().also { write("\n") }
            } finally {
                if (hasMode) SetConsoleMode(hIn, mode.value)
            }
        }
    }

    override fun close() {
        exitRawMode()
    }

    private fun writeHandle(stdHandle: UInt, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val handle = GetStdHandle(stdHandle)
        if (handle == INVALID_HANDLE_VALUE) return
        memScoped {
            val written = alloc<UIntVar>()
            bytes.usePinned { pinned ->
                WriteFile(handle, pinned.addressOf(0), bytes.size.toUInt(), written.ptr, null)
            }
        }
    }
}
