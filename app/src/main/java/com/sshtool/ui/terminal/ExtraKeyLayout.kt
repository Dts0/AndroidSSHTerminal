package com.sshtool.ui.terminal

import android.content.Context
import java.util.Collections

class ExtraKeyLayout private constructor(val keys: List<ExtraKey>) {
    fun replace(index: Int, key: ExtraKey) = ExtraKeyLayout(keys.toMutableList().apply { set(index, key) })
    fun swap(from: Int, to: Int) = ExtraKeyLayout(keys.toMutableList().apply { Collections.swap(this, from, to) })

    // A newline cannot occur in a key ID, including any of the punctuation keys.
    fun encode() = keys.joinToString("\n") { it.id }

    companion object {
        const val COLUMNS = 7
        const val SIZE = COLUMNS * 2
        val DEFAULT = ExtraKeyLayout(ExtraKeys.defaults)

        fun decode(value: String?): ExtraKeyLayout {
            val ids = value?.split('\n') ?: return DEFAULT
            if (ids.size != SIZE) return DEFAULT
            return ExtraKeyLayout(ids.map { ExtraKeys.byId[it] ?: return DEFAULT })
        }
    }
}

class ExtraKeyPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("terminal_keys", Context.MODE_PRIVATE)

    fun load() = ExtraKeyLayout.decode(prefs.all["layout"] as? String)
    fun save(layout: ExtraKeyLayout) = prefs.edit().putString("layout", layout.encode()).apply()
}
