package com.sshtool.ui.terminal

import android.view.KeyEvent
import com.termux.terminal.KeyHandler
import org.junit.Assert.assertEquals
import org.junit.Test

class ExtraKeyEncodingTest {
    @Test
    fun `Del sends forward delete and Enter sends carriage return`() {
        assertEquals("\u001B[3~", KeyHandler.getCode(KeyEvent.KEYCODE_FORWARD_DEL, 0, false, false))
        assertEquals("\r", KeyHandler.getCode(KeyEvent.KEYCODE_ENTER, 0, false, false))
    }

    @Test
    fun `arrows continue respecting application cursor mode`() {
        val keys = listOf(
            KeyEvent.KEYCODE_DPAD_UP to "A",
            KeyEvent.KEYCODE_DPAD_DOWN to "B",
            KeyEvent.KEYCODE_DPAD_RIGHT to "C",
            KeyEvent.KEYCODE_DPAD_LEFT to "D"
        )
        keys.forEach { (key, suffix) ->
            assertEquals("\u001B[$suffix", KeyHandler.getCode(key, 0, false, false))
            assertEquals("\u001BO$suffix", KeyHandler.getCode(key, 0, true, false))
        }
    }

    @Test
    fun `Ctrl is encoded by Termux for arrow and delete keys`() {
        assertEquals(
            "\u001B[1;5A",
            KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, KeyHandler.KEYMOD_CTRL, true, false)
        )
        assertEquals(
            "\u001B[3;5~",
            KeyHandler.getCode(KeyEvent.KEYCODE_FORWARD_DEL, KeyHandler.KEYMOD_CTRL, false, false)
        )
    }

    private fun code(id: String, mask: Int = 0): String? {
        val key = ExtraKeys.byId.getValue(id) as ExtraKey.Code
        return KeyHandler.getCode(key.keyCode, mask, false, false)
    }

    @Test fun `Shift Tab sends back-tab then the next Tab is plain`() {
        val modifiers = ExtraKeyModifiers()
        modifiers.toggle(ExtraKeys.shift)
        assertEquals("\u001B[Z", code("Tab", modifiers.mask))
        modifiers.clear()
        assertEquals("\t", code("Tab", modifiers.mask))
        assertEquals("\u001B", code("Esc"))
    }

    @Test fun `modifiers combine and toggle independently`() {
        val modifiers = ExtraKeyModifiers()
        modifiers.toggle(ExtraKeys.shift)
        assertEquals("\u001B[1;2A", code("Up", modifiers.mask))
        modifiers.toggle(ExtraKeys.ctrl)
        assertEquals("\u001B[1;6A", code("Up", modifiers.mask))
        modifiers.toggle(ExtraKeys.alt)
        assertEquals("\u001B[1;8A", code("Up", modifiers.mask))
        modifiers.toggle(ExtraKeys.shift)
        modifiers.toggle(ExtraKeys.ctrl)
        assertEquals("\u001B[1;3D", code("Left", modifiers.mask))
        modifiers.clear()
        assertEquals(0, modifiers.mask)
    }

    @Test fun `catalog maps function and editing keys to Termux sequences`() {
        val expected = listOf("OP", "OQ", "OR", "OS", "[15~", "[17~", "[18~", "[19~", "[20~", "[21~", "[23~", "[24~")
        expected.forEachIndexed { index, sequence ->
            assertEquals("\u001B$sequence", code("F${index + 1}"))
        }
        assertEquals("\u001B[2~", code("Ins"))
        assertEquals("\u001B[3~", code("Del"))
        assertEquals("\u007f", code("Backspace"))
        assertEquals("\u0008", code("Backspace", KeyHandler.KEYMOD_CTRL))
        assertEquals("\u001B[32~", code("PrtSc"))
        assertEquals("\u001B[34~", code("Pause"))
    }
}
