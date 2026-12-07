package com.example.glasskeyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import java.io.File

object PrefsManager {
    private const val PREFS_NAME = "glass_keyboard_prefs"
    private const val KEY_STYLE = "style"
    private const val KEY_FONT = "font"
    private const val KEY_BG_DIM = "bg_dim"
    private const val KEY_SIZE = "key_size"
    private const val KEY_ACCENT = "accent_color"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_CLIPBOARD = "clipboard_items"

    const val STYLE_EXPRESSIVE = "expressive"
    const val STYLE_FROSTED = "frosted"
    const val STYLE_LIQUID_GLASS = "liquid_glass"

    const val FONT_DEFAULT = "default"
    const val FONT_MEDIUM = "medium"
    const val FONT_BOLD = "bold"
    const val FONT_MONO = "mono"
    const val FONT_CASUAL = "casual"
    const val FONT_SERIF = "serif"

    const val SIZE_MINI = 0
    const val SIZE_SMALL = 1
    const val SIZE_NORMAL = 2
    const val SIZE_LARGE = 3

    val ACCENT_PALETTE = listOf(
        Color.parseColor("#80CBC4"), // Mint
        Color.parseColor("#B39DDB"), // Lavender
        Color.parseColor("#F48FB1"), // Pink
        Color.parseColor("#EF9A9A"), // Coral
        Color.parseColor("#FFCC80"), // Peach
        Color.parseColor("#80DEEA"), // Cyan
        Color.parseColor("#90CAF9")  // Sky Blue
    )

    private const val BG_FILENAME = "keyboard_bg.jpg"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getStyle(context: Context): String =
        prefs(context).getString(KEY_STYLE, STYLE_LIQUID_GLASS) ?: STYLE_LIQUID_GLASS

    fun setStyle(context: Context, style: String) {
        prefs(context).edit().putString(KEY_STYLE, style).apply()
    }

    fun getFont(context: Context): String =
        prefs(context).getString(KEY_FONT, FONT_DEFAULT) ?: FONT_DEFAULT

    fun setFont(context: Context, font: String) {
        prefs(context).edit().putString(KEY_FONT, font).apply()
    }

    fun getTypeface(context: Context): Typeface {
        return when (getFont(context)) {
            FONT_MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            FONT_BOLD -> Typeface.create("sans-serif-black", Typeface.BOLD)
            FONT_MONO -> Typeface.MONOSPACE
            FONT_CASUAL -> Typeface.create("casual", Typeface.NORMAL)
            FONT_SERIF -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
    }

    fun getKeySize(context: Context): Int =
        prefs(context).getInt(KEY_SIZE, SIZE_NORMAL)

    fun setKeySize(context: Context, size: Int) {
        prefs(context).edit().putInt(KEY_SIZE, size.coerceIn(0, 3)).apply()
    }

    fun getAccentColor(context: Context): Int =
        prefs(context).getInt(KEY_ACCENT, ACCENT_PALETTE[0])

    fun setAccentColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_ACCENT, color).apply()
    }

    fun isDarkMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_MODE, true)

    fun setDarkMode(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_MODE, dark).apply()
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

    fun addClipboardItem(context: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val current = getClipboardItems(context).toMutableList()
        current.remove(clean)
        current.add(0, clean)
        val trimmed = current.take(12)
        prefs(context).edit().putString(KEY_CLIPBOARD, trimmed.joinToString("\u001F")).apply()
    }

    fun getClipboardItems(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_CLIPBOARD, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return raw.split("\u001F").filter { it.isNotBlank() }
    }

    fun clearClipboard(context: Context) {
        prefs(context).edit().remove(KEY_CLIPBOARD).apply()
    }
}
