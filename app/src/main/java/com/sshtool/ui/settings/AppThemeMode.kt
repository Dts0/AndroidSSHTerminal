package com.sshtool.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import com.sshtool.R

enum class AppThemeMode(
    val storageKey: String,
    val nightMode: Int,
    @StringRes val labelRes: Int
) {
    SYSTEM("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, R.string.theme_system),
    LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO, R.string.theme_light),
    DARK("dark", AppCompatDelegate.MODE_NIGHT_YES, R.string.theme_dark);

    companion object {
        private const val PREFS_NAME = "app_theme_settings"
        private const val KEY_THEME_MODE = "theme_mode"

        fun fromStorageKey(key: String?): AppThemeMode =
            values().firstOrNull { it.storageKey == key } ?: SYSTEM

        fun load(context: Context): AppThemeMode {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return fromStorageKey(prefs.getString(KEY_THEME_MODE, null))
        }

        fun saveAndApply(context: Context, mode: AppThemeMode) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_THEME_MODE, mode.storageKey).apply()
            apply(mode)
        }

        fun applySaved(context: Context) {
            apply(load(context))
        }

        fun apply(mode: AppThemeMode) {
            if (AppCompatDelegate.getDefaultNightMode() != mode.nightMode) {
                AppCompatDelegate.setDefaultNightMode(mode.nightMode)
            }
        }
    }
}
