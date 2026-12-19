package com.sshtool.ui.terminal

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import com.sshtool.databinding.ItemExtraKeyBinding
import kotlin.math.roundToInt

/** Fixed geometry shared by the live terminal and the non-sending settings preview. */
class ExtraKeyBar(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val buttons = mutableListOf<AppCompatButton>()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        val gap = (5 * resources.displayMetrics.density).roundToInt()
        val inflater = LayoutInflater.from(context)
        repeat(ExtraKeyLayout.SIZE / ExtraKeyLayout.COLUMNS) { rowIndex ->
            val row = LinearLayout(context)
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                if (rowIndex > 0) topMargin = gap
            })
            repeat(ExtraKeyLayout.COLUMNS) { column ->
                val button = ItemExtraKeyBinding.inflate(inflater, row, false).root
                if (column > 0) (button.layoutParams as LayoutParams).marginStart = gap
                row.addView(button)
                buttons.add(button)
            }
        }
    }

    fun render(layout: ExtraKeyLayout, preview: Boolean, bind: (Int, View, ExtraKey) -> Unit) {
        buttons.forEachIndexed { index, button ->
            val key = layout.keys[index]
            button.text = key.label(context)
            button.contentDescription = key.description(context)
            button.visibility = if (!preview && key === ExtraKey.Empty) INVISIBLE else VISIBLE
            bind(index, button, key)
        }
    }

    fun setInputEnabled(enabled: Boolean) {
        buttons.forEach { it.isEnabled = enabled }
    }

    fun showModifiers(layout: ExtraKeyLayout, modifiers: ExtraKeyModifiers) {
        layout.keys.forEachIndexed { index, key ->
            if (key is ExtraKey.Modifier) {
                val button = buttons[index]
                button.isSelected = modifiers.isArmed(key)
                button.alpha = if (button.isSelected) 1f else 0.75f
            }
        }
    }
}
