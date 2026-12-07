package com.example.glasskeyboard

import android.content.Context
import android.graphics.Typeface
import java.io.File

object PrefsManager {
    private const val PREFS_NAME = "glass_keyboard_prefs"
    private const val KEY_THEME = "theme"
    private const val KEY_FONT = "font"
    private const val KEY_BG_DIM = "bg_dim"

    const val THEME_NORMAL = "normal"
    const val THEME_GLASS = "glass"

    const val FONT_DEFAULT = "default"
    const val FONT_BOLD = "bold"
    const val FONT_SERIF = "serif"
    const val FONT_MONO = "mono"
    const val FONT_ITALIC = "italic"

    private const val BG_FILENAME = "keyboard_bg.jpg"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(context: Context): String =
        prefs(context).getString(KEY_THEME, THEME_GLASS) ?: THEME_GLASS

    fun setTheme(context: Context, theme: String) {
        prefs(context).edit().putString(KEY_THEME, theme).apply()
    }

    fun getFont(context: Context): String =
        prefs(context).getString(KEY_FONT, FONT_DEFAULT) ?: FONT_DEFAULT

    fun setFont(context: Context, font: String) {
        prefs(context).edit().putString(KEY_FONT, font).apply()
    }

    fun getTypeface(context: Context): Typeface {
        return when (getFont(context)) {
            FONT_BOLD -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            FONT_SERIF -> Typeface.SERIF
            FONT_MONO -> Typeface.MONOSPACE
            FONT_ITALIC -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            else -> Typeface.DEFAULT
        }
    }

    fun getBgDim(context: Context): Int =
        prefs(context).getInt(KEY_BG_DIM, 35)

    fun setBgDim(context: Context, dim: Int) {
        prefs(context).edit().putInt(KEY_BG_DIM, dim.coerceIn(0, 100)).apply()
    }

    fun getBgFile(context: Context): File = File(context.filesDir, BG_FILENAME)

    fun hasBgImage(context: Context): Boolean = getBgFile(context).exists()

    fun clearBgImage(context: Context) {
        val f = getBgFile(context)
        if (f.exists()) f.delete()
    }
}
