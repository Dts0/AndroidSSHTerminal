package com.sshtool.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ExtraKeyLayoutTest {
    private val defaults = ExtraKeyLayout.DEFAULT

    @Test fun `two rows put Shift directly below Ctrl and keep Enter above Del`() {
        assertEquals(7, ExtraKeyLayout.COLUMNS)
        assertEquals(14, defaults.keys.size)
        assertEquals(
            listOf("Ctrl", "Tab", "Esc", "Enter", "PgUp", "Up", "PgDn",
                "Shift", "Home", "End", "Del", "Left", "Down", "Right"),
            defaults.keys.map { it.id }
        )
    }

    @Test fun `swap across rows only changes endpoints and editing never mutates defaults`() {
        val edited = defaults.swap(0, 13).replace(5, ExtraKey.Empty).replace(8, ExtraKeys.ctrl)
        assertEquals(defaults.keys.subList(1, 5), edited.keys.subList(1, 5))
        assertSame(defaults.keys.last(), edited.keys.first())
        assertSame(ExtraKey.Empty, edited.keys[5])
        assertSame(ExtraKeys.ctrl, edited.keys[8])
        assertSame(ExtraKeys.ctrl, edited.keys.last())
        assertSame(ExtraKeys.ctrl, defaults.keys.first())
        assertEquals(edited.keys, ExtraKeyLayout.decode(edited.encode()).keys)
        assertEquals(defaults.keys, defaults.swap(0, 13).swap(13, 0).keys)
    }

    @Test fun `all selectable keys including punctuation and paste have unique round tripping IDs`() {
        val catalog = ExtraKeys.groups.flatMap { it.second }
        assertEquals(catalog.size, ExtraKeys.byId.size)
        catalog.forEach { key ->
            val draft = defaults.replace(0, key)
            assertEquals(key.id, draft.keys, ExtraKeyLayout.decode(draft.encode()).keys)
        }
        assertEquals(' ', (ExtraKeys.byId.getValue("Space") as ExtraKey.Character).char)
        assertSame(ExtraKey.Paste, ExtraKeys.byId["Paste"])
        assertEquals(setOf("Up", "Down", "Left", "Right"),
            catalog.filterIsInstance<ExtraKey.Code>().filter { it.repeats }.map { it.id }.toSet())
    }

    @Test fun `missing malformed or unknown layouts restore all fourteen defaults`() {
        val valid = defaults.encode()
        listOf(null, "", "Tab", "$valid\nAlt", valid.replace("Tab", "Unknown"),
            valid.replace("Tab", "")).forEach { assertSame(defaults, ExtraKeyLayout.decode(it)) }
    }
}
