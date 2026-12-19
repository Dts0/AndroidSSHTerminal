package com.sshtool.ui.terminal

import android.content.Context
import android.view.KeyEvent
import androidx.annotation.StringRes
import com.sshtool.R
import com.termux.terminal.KeyHandler

/** IDs are persisted, never translated. Standard key names double as their labels. */
sealed class ExtraKey(
    val id: String,
    @StringRes val labelRes: Int = 0,
    @StringRes val descriptionRes: Int = 0
) {
    class Modifier(id: String, val mask: Int, @StringRes label: Int = 0) : ExtraKey(id, label)
    class Code(
        id: String, val keyCode: Int, @StringRes label: Int = 0,
        @StringRes description: Int = 0, val repeats: Boolean = false
    ) : ExtraKey(id, label, description)
    class Character(val char: Char, id: String = char.toString()) : ExtraKey(id)
    object Paste : ExtraKey("Paste", R.string.key_paste)
    object Empty : ExtraKey("Empty", R.string.key_empty)

    fun label(context: Context): String = if (labelRes == 0) id else context.getString(labelRes)
    fun description(context: Context): String =
        if (descriptionRes == 0) label(context) else context.getString(descriptionRes)
}

object ExtraKeys {
    val ctrl = ExtraKey.Modifier("Ctrl", KeyHandler.KEYMOD_CTRL, R.string.key_ctrl)
    val shift = ExtraKey.Modifier("Shift", KeyHandler.KEYMOD_SHIFT)
    val alt = ExtraKey.Modifier("Alt", KeyHandler.KEYMOD_ALT)
    private val tab = ExtraKey.Code("Tab", KeyEvent.KEYCODE_TAB, R.string.key_tab)
    private val esc = ExtraKey.Code("Esc", KeyEvent.KEYCODE_ESCAPE, R.string.key_esc)
    private val enter = ExtraKey.Code("Enter", KeyEvent.KEYCODE_ENTER, R.string.key_enter, R.string.key_enter_desc)
    private val home = ExtraKey.Code("Home", KeyEvent.KEYCODE_MOVE_HOME, R.string.key_home)
    private val end = ExtraKey.Code("End", KeyEvent.KEYCODE_MOVE_END, R.string.key_end)
    private val del = ExtraKey.Code("Del", KeyEvent.KEYCODE_FORWARD_DEL, R.string.key_del, R.string.key_del_desc)
    private val pgUp = ExtraKey.Code("PgUp", KeyEvent.KEYCODE_PAGE_UP, R.string.key_pgup)
    private val pgDown = ExtraKey.Code("PgDn", KeyEvent.KEYCODE_PAGE_DOWN, R.string.key_pgdn)
    private val up = ExtraKey.Code("Up", KeyEvent.KEYCODE_DPAD_UP, R.string.key_up, R.string.key_up_desc, true)
    private val down = ExtraKey.Code("Down", KeyEvent.KEYCODE_DPAD_DOWN, R.string.key_down, R.string.key_down_desc, true)
    private val left = ExtraKey.Code("Left", KeyEvent.KEYCODE_DPAD_LEFT, R.string.key_left, R.string.key_left_desc, true)
    private val right = ExtraKey.Code("Right", KeyEvent.KEYCODE_DPAD_RIGHT, R.string.key_right, R.string.key_right_desc, true)

    val defaults = listOf(
        ctrl, tab, esc, enter, pgUp, up, pgDown,
        shift, home, end, del, left, down, right
    )
    val groups = listOf(
        R.string.keys_modifiers to listOf(ctrl, shift, alt),
        R.string.keys_function to (1..12).map { ExtraKey.Code("F$it", KeyEvent.KEYCODE_F1 + it - 1) },
        R.string.keys_navigation to listOf(
            tab, esc, enter, home, end, pgUp, pgDown, del,
            ExtraKey.Code("Ins", KeyEvent.KEYCODE_INSERT),
            ExtraKey.Code("Backspace", KeyEvent.KEYCODE_DEL, R.string.key_backspace, R.string.key_backspace_desc),
            ExtraKey.Character(' ', "Space"), left, up, down, right,
            ExtraKey.Code("PrtSc", KeyEvent.KEYCODE_SYSRQ), ExtraKey.Code("Pause", KeyEvent.KEYCODE_BREAK)
        ),
        R.string.keys_symbols to "/\\~.|><&$#!;:@`'\"()[]{}-_=+*?%^".map { ExtraKey.Character(it) },
        R.string.keys_actions to listOf(ExtraKey.Paste, ExtraKey.Empty)
    )
    val byId = groups.flatMap { it.second }.associateBy { it.id }
}

/** One-shot modifiers are shared by all slots, including duplicate keys. */
class ExtraKeyModifiers {
    var mask: Int = 0
        private set

    fun isArmed(key: ExtraKey.Modifier) = mask and key.mask != 0
    fun toggle(key: ExtraKey.Modifier) { mask = mask xor key.mask }
    fun clear() { mask = 0 }
}
