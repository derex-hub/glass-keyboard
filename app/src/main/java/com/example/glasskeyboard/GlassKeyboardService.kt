package com.example.glasskeyboard

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class GlassKeyboardService : InputMethodService() {

    private enum class Lang { RU, EN }
    private enum class Layer { LETTERS, SYMBOLS }

    private var currentLang = Lang.RU
    private var currentLayer = Layer.LETTERS
    private var isShift = false
    private var isCaps = false

    private lateinit var rootFrame: FrameLayout
    private lateinit var bgImageView: ImageView
    private lateinit var bgOverlay: View
    private lateinit var rowsContainer: LinearLayout

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isDeleting = false

    private val ruRows = listOf(
        listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х", "ъ"),
        listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э"),
        listOf("SHIFT", "я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "DEL"),
        listOf("SYM", "LANG", "SPACE", ".", "ENTER")
    )

    private val enRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"),
        listOf("SYM", "LANG", "SPACE", ".", "ENTER")
    )

    private val symRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "₽", "_", "&", "-", "+", "(", ")", "/"),
        listOf("ABC", "*", "\"", "'", ":", ";", "!", "?", "DEL"),
        listOf("ABC", ",", "SPACE", ".", "ENTER")
    )

    override fun onCreateInputView(): View {
        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(276)
            )
        }

        bgImageView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        rootFrame.addView(bgImageView)

        bgOverlay = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootFrame.addView(bgOverlay)

        rowsContainer = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        rootFrame.addView(rowsContainer)

        applyAppearanceAndBuildKeys()
        return rootFrame
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applyAppearanceAndBuildKeys()
    }

    private fun applyAppearanceAndBuildKeys() {
        if (!::rowsContainer.isInitialized) return

        val theme = PrefsManager.getTheme(this)
        val isGlass = theme == PrefsManager.THEME_GLASS
        val dimPercent = PrefsManager.getBgDim(this)
        val hasBg = PrefsManager.hasBgImage(this)

        if (hasBg) {
            val bitmap = BitmapFactory.decodeFile(PrefsManager.getBgFile(this).absolutePath)
            bgImageView.setImageBitmap(bitmap)
            bgImageView.visibility = View.VISIBLE
            val alpha = (dimPercent * 2.2f).toInt().coerceIn(0, 230)
            bgOverlay.setBackgroundColor(Color.argb(alpha, 12, 16, 28))
        } else {
            bgImageView.setImageDrawable(null)
            bgImageView.visibility = View.GONE
            if (isGlass) {
                bgOverlay.setBackgroundColor(Color.parseColor("#CC1B2030"))
            } else {
                bgOverlay.setBackgroundColor(Color.parseColor("#ECEFF4"))
            }
        }

        buildKeys(isGlass)
    }

    private fun buildKeys(isGlass: Boolean) {
        rowsContainer.removeAllViews()
        val typeface = PrefsManager.getTypeface(this)

        val rows = when (currentLayer) {
            Layer.SYMBOLS -> symRows
            Layer.LETTERS -> if (currentLang == Lang.RU) ruRows else enRows
        }

        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            for (keyCode in row) {
                val weight = when (keyCode) {
                    "SPACE" -> 4.2f
                    "SHIFT", "DEL", "ENTER", "SYM", "ABC" -> 1.45f
                    "LANG" -> 1.2f
                    else -> 1f
                }

                val isSpecial = keyCode in listOf("SHIFT", "DEL", "ENTER", "SYM", "ABC", "LANG")
                val isAccent = keyCode == "ENTER"

                val keyView = TextView(this).apply {
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight)
                    lp.setMargins(dp(3), dp(4), dp(3), dp(4))
                    layoutParams = lp
                    gravity = Gravity.CENTER
                    setTypeface(typeface)
                    textSize = if (isSpecial && keyCode != "LANG") 14f else 18f
                    text = getKeyLabel(keyCode)

                    background = createKeyDrawable(isGlass, isSpecial, isAccent, isPressed = false)

                    if (isGlass) {
                        setTextColor(Color.WHITE)
                        setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
                    } else {
                        setTextColor(
                            if (isAccent) Color.WHITE else Color.parseColor("#202124")
                        )
                    }
                }

                setupKeyTouch(keyView, keyCode, isGlass, isSpecial, isAccent)
                rowLayout.addView(keyView)
            }
            rowsContainer.addView(rowLayout)
        }
    }

    private fun getKeyLabel(keyCode: String): String {
        return when (keyCode) {
            "SHIFT" -> if (isCaps) "⇪" else if (isShift) "⬆" else "⇧"
            "DEL" -> "⌫"
            "ENTER" -> "↵"
            "SYM" -> "?123"
            "ABC" -> if (currentLang == Lang.RU) "АБВ" else "ABC"
            "LANG" -> if (currentLang == Lang.RU) "RU" else "EN"
            "SPACE" -> if (currentLang == Lang.RU) "Пробел" else "Space"
            else -> if (currentLayer == Layer.LETTERS && (isShift || isCaps)) {
                keyCode.uppercase()
            } else {
                keyCode
            }
        }
    }

    private fun createKeyDrawable(
        isGlass: Boolean,
        isSpecial: Boolean,
        isAccent: Boolean,
        isPressed: Boolean
    ): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(if (isGlass) 10 else 7).toFloat()
            if (isGlass) {
                val fill = when {
                    isPressed -> Color.argb(140, 255, 255, 255)
                    isAccent -> Color.argb(115, 66, 133, 244)
                    isSpecial -> Color.argb(55, 255, 255, 255)
                    else -> Color.argb(85, 255, 255, 255)
                }
                setColor(fill)
                setStroke(dp(1), Color.argb(135, 255, 255, 255))
            } else {
                val fill = when {
                    isPressed -> Color.parseColor("#CFD8DC")
                    isAccent -> Color.parseColor("#1A73E8")
                    isSpecial -> Color.parseColor("#D8DEE9")
                    else -> Color.parseColor("#FFFFFF")
                }
                setColor(fill)
            }
        }
    }

    private fun setupKeyTouch(
        view: TextView,
        keyCode: String,
        isGlass: Boolean,
        isSpecial: Boolean,
        isAccent: Boolean
    ) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = createKeyDrawable(isGlass, isSpecial, isAccent, isPressed = true)
                    vibrate()
                    if (keyCode == "DEL") {
                        performBackspace()
                        startDeleteRepeat()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = createKeyDrawable(isGlass, isSpecial, isAccent, isPressed = false)
                    stopDeleteRepeat()
                    if (event.action == MotionEvent.ACTION_UP && keyCode != "DEL") {
                        handleKeyPress(keyCode)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun handleKeyPress(keyCode: String) {
        val ic = currentInputConnection ?: return
        when (keyCode) {
            "SHIFT" -> {
                if (isShift) {
                    isShift = false
                    isCaps = true
                } else if (isCaps) {
                    isCaps = false
                } else {
                    isShift = true
                }
                buildKeys(PrefsManager.getTheme(this) == PrefsManager.THEME_GLASS)
            }
            "SYM" -> {
                currentLayer = Layer.SYMBOLS
                buildKeys(PrefsManager.getTheme(this) == PrefsManager.THEME_GLASS)
            }
            "ABC" -> {
                currentLayer = Layer.LETTERS
                buildKeys(PrefsManager.getTheme(this) == PrefsManager.THEME_GLASS)
            }
            "LANG" -> {
                currentLang = if (currentLang == Lang.RU) Lang.EN else Lang.RU
                currentLayer = Layer.LETTERS
                buildKeys(PrefsManager.getTheme(this) == PrefsManager.THEME_GLASS)
            }
            "SPACE" -> {
                ic.commitText(" ", 1)
            }
            "ENTER" -> {
                ic.sendKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_ENTER
                    )
                )
                ic.sendKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_ENTER
                    )
                )
            }
            else -> {
                val out = if (currentLayer == Layer.LETTERS && (isShift || isCaps)) {
                    keyCode.uppercase()
                } else {
                    keyCode
                }
                ic.commitText(out, 1)
                if (isShift && !isCaps) {
                    isShift = false
                    buildKeys(PrefsManager.getTheme(this) == PrefsManager.THEME_GLASS)
                }
            }
        }
    }

    private fun performBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected != null && selected.isNotEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (isDeleting) {
                performBackspace()
                repeatHandler.postDelayed(this, 65)
            }
        }
    }

    private fun startDeleteRepeat() {
        isDeleting = true
        repeatHandler.postDelayed(deleteRunnable, 380)
    }

    private fun stopDeleteRepeat() {
        isDeleting = false
        repeatHandler.removeCallbacks(deleteRunnable)
    }

    private fun vibrate() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(18)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
