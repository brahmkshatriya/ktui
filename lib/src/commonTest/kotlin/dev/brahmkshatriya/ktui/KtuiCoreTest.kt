package dev.brahmkshatriya.ktui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.brahmkshatriya.ktui.cli.CliChoice
import dev.brahmkshatriya.ktui.cli.CliConsole
import dev.brahmkshatriya.ktui.compose.Column
import dev.brahmkshatriya.ktui.compose.KtuiModifier
import dev.brahmkshatriya.ktui.compose.LazyColumn
import dev.brahmkshatriya.ktui.compose.LocalKtuiExit
import dev.brahmkshatriya.ktui.compose.Modal
import dev.brahmkshatriya.ktui.compose.ProgressBar
import dev.brahmkshatriya.ktui.compose.Row
import dev.brahmkshatriya.ktui.compose.SpectrumBars
import dev.brahmkshatriya.ktui.compose.Tabs
import dev.brahmkshatriya.ktui.compose.Text
import dev.brahmkshatriya.ktui.compose.renderKtuiSnapshot
import dev.brahmkshatriya.ktui.compose.runKtuiApplication
import dev.brahmkshatriya.ktui.input.AnsiInputParser
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiKey
import dev.brahmkshatriya.ktui.input.TuiModifiers
import dev.brahmkshatriya.ktui.input.TuiMouseButton
import dev.brahmkshatriya.ktui.input.TuiMouseKind
import dev.brahmkshatriya.ktui.input.TuiSize
import dev.brahmkshatriya.ktui.render.AnsiDiffRenderer
import dev.brahmkshatriya.ktui.render.ScreenBuffer
import dev.brahmkshatriya.ktui.style.TuiBorderStyle
import dev.brahmkshatriya.ktui.style.UnicodeWidth
import dev.brahmkshatriya.ktui.terminal.VirtualTerminalBackend
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KtuiCoreTest {
    @Test
    fun ansiParserDecodesArrowsCtrlKeysKittyAndSgrMouse() {
        val parser = AnsiInputParser()
        val seq = ("\u001b[A\u001b[1;5C\u001b[Z\u0003\u001b[<0;12;5M\u001b[27u").encodeToByteArray()
        val events = parser.feed(seq)
        assertEquals(6, events.size)
        assertEquals(TuiEvent.Key(TuiKey.Up), events[0])
        assertEquals(TuiEvent.Key(TuiKey.Right, TuiModifiers(ctrl = true)), events[1])
        assertEquals(TuiEvent.Key(TuiKey.BackTab, TuiModifiers(shift = true)), events[2])
        assertTrue((events[3] as TuiEvent.Key).isCtrlC)
        assertEquals(
            TuiEvent.Mouse(x = 11, y = 4, button = TuiMouseButton.Left, kind = TuiMouseKind.Press),
            events[4],
        )
        assertEquals(TuiEvent.Key(TuiKey.Escape), events[5])
    }

    @Test
    fun unicodeWidthHandlesAsciiWideCharsAndTruncation() {
        assertEquals(5, UnicodeWidth.stringWidth("hello"))
        assertEquals(4, UnicodeWidth.stringWidth("音楽"))
        assertEquals("hel…", UnicodeWidth.truncate("hello world", 4))
    }

    @Test
    fun diffRendererEmitsMinimalDeltaAfterFirstFrame() {
        val renderer = AnsiDiffRenderer()
        val frame1 = ScreenBuffer(20, 4)
        frame1.drawText(0, 0, "Hello Echo")
        val first = renderer.render(frame1)
        assertTrue(first.contains(AnsiDiffRenderer.SYNC_START))
        assertTrue(first.contains("Hello Echo"))

        val same = renderer.render(frame1)
        assertEquals("", same)

        val frame2 = ScreenBuffer(20, 4)
        frame2.drawText(0, 0, "Hello Echo")
        frame2.drawText(0, 1, "Playing")
        val delta = renderer.render(frame2)
        assertTrue(delta.contains("Playing"))
        assertFalse(delta.contains("Hello Echo"))
    }

    @Test
    fun composeRuntimeRendersLayoutTabsProgressAndModal() = runTest {
        val buf = renderKtuiSnapshot(size = TuiSize(50, 12)) {
            Column(modifier = KtuiModifier.Empty.fillMaxSize()) {
                Tabs(titles = listOf("Home", "Queue"), selectedIndex = 0, onSelect = {})
                Row(modifier = KtuiModifier.Empty.fillMaxWidth().weight(1f), gap = 1) {
                    Column(
                        modifier = KtuiModifier.Empty
                            .weight(1f)
                            .fillMaxHeight()
                            .border(TuiBorderStyle.Rounded, title = "Tracks"),
                    ) {
                        Text("Track A")
                        Text("Track B")
                    }
                }
                ProgressBar(progress = 0.5f, label = "1:30 / 3:00", modifier = KtuiModifier.Empty.fillMaxWidth())
                SpectrumBars(levels = listOf(0.2f, 0.8f, 1.0f))
                Modal(title = "Confirm", width = 26, height = 5) {
                    Text("Are you sure?")
                }
            }
        }
        val plain = buf.toPlainText()
        assertTrue(plain.contains("Home"))
        assertTrue(plain.contains("Tracks"))
        assertTrue(plain.contains("1:30 / 3:00"))
        assertTrue(plain.contains("Confirm"))
        assertTrue(plain.contains("Are you sure?"))
    }

    @Test
    fun runKtuiApplicationHandlesInteractiveNavigationAndExit() = runTest {
        val backend = VirtualTerminalBackend(initialSize = TuiSize(40, 10))
        backend.pushEvent(TuiEvent.Key(TuiKey.Down))
        backend.pushEvent(TuiEvent.Key(TuiKey.Enter))
        var activated = ""

        runKtuiApplication(backend = backend, fps = 60, enableMouse = false) {
            val exit = LocalKtuiExit.current
            var selected by remember { mutableIntStateOf(0) }
            LazyColumn(
                items = listOf("Alpha", "Beta", "Gamma"),
                selectedIndex = selected,
                onSelect = { selected = it },
                onActivate = { _, item ->
                    activated = item
                    exit()
                },
                modifier = KtuiModifier.Empty.fillMaxSize(),
            ) { _, item, isSel ->
                Text(if (isSel) "> $item" else "  $item")
            }
        }

        assertEquals("Beta", activated)
        assertFalse(backend.isRawMode)
        assertTrue(backend.stdout().contains(AnsiDiffRenderer.ALT_SCREEN_EXIT))
    }

    @Test
    fun cliConsoleSupportsInteractiveChoosePromptConfirmAndTable() {
        val backend = VirtualTerminalBackend(isInteractive = true, supportsColor = false)
        backend.pushLine("My Playlist")
        backend.pushLine("y")
        backend.pushEvent(TuiEvent.Key(TuiKey.Down))
        backend.pushEvent(TuiEvent.Key(TuiKey.Enter))

        val console = CliConsole(backend)
        assertEquals("My Playlist", console.prompt("Name"))
        assertTrue(console.confirm("Create?"))
        val picked = console.choose(
            "Select folder",
            listOf(
                CliChoice("a", "Music", "/home/u/Music"),
                CliChoice("b", "Downloads", "/home/u/Downloads"),
            ),
        )
        assertEquals("b", picked)
        console.printTable(listOf("ID", "Name"), listOf(listOf("1", "Echo")))
        assertTrue(backend.stdout().contains("Echo"))
    }
}
