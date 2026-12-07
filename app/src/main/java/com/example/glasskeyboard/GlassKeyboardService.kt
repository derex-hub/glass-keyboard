package com.example.glasskeyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

class GlassKeyboardService : InputMethodService() {

    private enum class Lang { RU, EN }
    private enum class Layer { LETTERS, SYMBOLS }
    private enum class Panel { KEYS, EMOJI, CLIPBOARD, SETTINGS }

    private var currentLang = Lang.RU
    private var currentLayer = Layer.LETTERS
    private var currentPanel = Panel.KEYS
    private var isShift = false
    private var isCaps = false

    private lateinit var rootFrame: FrameLayout
    private lateinit var bgImageView: ImageView
    private lateinit var bgOverlay: View
    private lateinit var mainVertical: LinearLayout
    private lateinit var toolbarLayout: LinearLayout
    private lateinit var contentContainer: FrameLayout

    private var previewPopup: PopupWindow? = null
    private var previewText: TextView? = null

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isDeleting = false

    private val ruRows = listOf(
        listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х", "ъ"),
        listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э"),
        listOf("SHIFT", "я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "DEL"),
        listOf("SYM", "LANG", ",", "SPACE", ".", "ENTER")
    )

    private val enRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"),
        listOf("SYM", "LANG", ",", "SPACE", ".", "ENTER")
    )

    private val symRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "₽", "_", "&", "-", "+", "(", ")", "/"),
        listOf("ABC", "*", "\"", "'", ":", ";", "!", "?", "DEL"),
        listOf("ABC", ",", "SPACE", ".", "ENTER")
    )

    private val emojiList = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
        "🙂", "🙃", "🫠", "😉", "😊", "😇", "🥰", "😍",
        "🤩", "😘", "😗", "😚", "😋", "😛", "😜", "🤪",
        "😎", "🥳", "😏", "😒", "😔", "😢", "😭", "😤",
        "😡", "🤯", "😳", "🥺", "🤗", "🤔", "🤭", "🤫",
        "👍", "👎", "👏", "🙌", "🤝", "🙏", "❤️", "🔥",
        "✨", "💯", "🎉", "🚀", "👀", "💀", "👑", "💎"
    )

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreate() {
        super.onCreate()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.addPrimaryClipChangedListener {
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val txt = clip.getItemAt(0).coerceToText(this)?.toString() ?: ""
                PrefsManager.addClipboardItem(this, txt)
            }
        }
    }

    override fun onCreateInputView(): View {
        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                getKeyboardTotalHeight()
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

        mainVertical = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        rootFrame.addView(mainVertical)

        toolbarLayout = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(42)
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(4))
        }
        mainVertical.addView(toolbarLayout)

        contentContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        mainVertical.addView(contentContainer)

        setupPreviewPopup()
        renderAll(animatePanel = false)
        return rootFrame
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentPanel = Panel.KEYS
        renderAll(animatePanel = false)
    }

    private fun getKeyboardTotalHeight(): Int {
        val bodyHeight = when (PrefsManager.getKeySize(this)) {
            PrefsManager.SIZE_MINI -> 205
            PrefsManager.SIZE_SMALL -> 225
            PrefsManager.SIZE_LARGE -> 285
            else -> 252
        }
        return dp(bodyHeight + 50)
    }

    private fun setupPreviewPopup() {
        previewText = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 26f
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        previewPopup = PopupWindow(previewText, dp(52), dp(62)).apply {
            isTouchable = false
            isClippingEnabled = false
        }
    }

    private fun showKeyPreview(anchor: View, label: String) {
        val tv = previewText ?: return
        val popup = previewPopup ?: return
        val accent = PrefsManager.getAccentColor(this)
        tv.text = label
        tv.typeface = PrefsManager.getTypeface(this)
        tv.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(235, 36, 40, 52))
            setStroke(dp(2), accent)
        }
        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val x = loc[0] + anchor.width / 2 - dp(26)
        val y = loc[1] - dp(68)
        if (popup.isShowing) {
            popup.update(x, y, dp(52), dp(62))
        } else {
            popup.showAtLocation(rootFrame, Gravity.NO_GRAVITY, x, y)
        }
    }

    private fun hideKeyPreview() {
        previewPopup?.dismiss()
    }

    private fun renderAll(animatePanel: Boolean) {
        if (!::contentContainer.isInitialized) return

        rootFrame.layoutParams = rootFrame.layoutParams?.apply {
            height = getKeyboardTotalHeight()
        }

        val style = PrefsManager.getStyle(this)
        val isDark = PrefsManager.isDarkMode(this)
        val dimPercent = PrefsManager.getBgDim(this)
        val hasBg = PrefsManager.hasBgImage(this)

        if (hasBg) {
            val bitmap = BitmapFactory.decodeFile(PrefsManager.getBgFile(this).absolutePath)
            bgImageView.setImageBitmap(bitmap)
            bgImageView.visibility = View.VISIBLE
            val alpha = (dimPercent * 2.1f).toInt().coerceIn(0, 225)
            bgOverlay.setBackgroundColor(
                if (isDark) Color.argb(alpha, 12, 16, 26)
                else Color.argb(alpha, 240, 244, 250)
            )
        } else {
            bgImageView.setImageDrawable(null)
            bgImageView.visibility = View.GONE
            val bgColor = when {
                style == PrefsManager.STYLE_LIQUID_GLASS -> Color.parseColor("#D9181D2B")
                isDark -> Color.parseColor("#1B1E24")
                else -> Color.parseColor("#ECEFF4")
            }
            bgOverlay.setBackgroundColor(bgColor)
        }

        buildToolbar()
        contentContainer.removeAllViews()

        val viewToShow: View = when (currentPanel) {
            Panel.KEYS -> buildKeysPanel()
            Panel.EMOJI -> buildEmojiPanel()
            Panel.CLIPBOARD -> buildClipboardPanel()
            Panel.SETTINGS -> buildSettingsPanel()
        }

        if (animatePanel) {
            viewToShow.alpha = 0f
            viewToShow.translationY = dp(18).toFloat()
            contentContainer.addView(viewToShow)
            viewToShow.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(190)
                .setInterpolator(OvershootInterpolator(1.1f))
                .start()
        } else {
            contentContainer.addView(viewToShow)
        }
    }

    private fun buildToolbar() {
        toolbarLayout.removeAllViews()
        val accent = PrefsManager.getAccentColor(this)
        val isDark = PrefsManager.isDarkMode(this) || PrefsManager.hasBgImage(this)

        fun addToolBtn(icon: String, target: Panel) {
            val active = currentPanel == target
            val btn = TextView(this).apply {
                val lp = LinearLayout.LayoutParams(dp(36), dp(36))
                lp.setMargins(0, 0, dp(8), 0)
                layoutParams = lp
                gravity = Gravity.CENTER
                text = icon
                textSize = 16f
                setTextColor(if (active) Color.parseColor("#111318") else if (isDark) Color.WHITE else Color.parseColor("#202124"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        if (active) accent
                        else if (isDark) Color.argb(120, 48, 54, 66)
                        else Color.argb(200, 225, 230, 238)
                    )
                }
                setOnClickListener {
                    vibrate()
                    it.animate().scaleX(0.85f).scaleY(0.85f).setDuration(70).withEndAction {
                        it.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    }.start()
                    currentPanel = if (currentPanel == target) Panel.KEYS else target
                    renderAll(animatePanel = true)
                }
            }
            toolbarLayout.addView(btn)
        }

        addToolBtn("📋", Panel.CLIPBOARD)
        addToolBtn("😊", Panel.EMOJI)
        addToolBtn("⚙", Panel.SETTINGS)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        toolbarLayout.addView(spacer)

        val langBadge = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(32)
            )
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            text = if (currentLang == Lang.RU) "Русский" else "English"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111318"))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(accent)
            }
            setOnClickListener {
                vibrate()
                currentLang = if (currentLang == Lang.RU) Lang.EN else Lang.RU
                currentLayer = Layer.LETTERS
                currentPanel = Panel.KEYS
                renderAll(animatePanel = true)
            }
        }
        toolbarLayout.addView(langBadge)
    }

    private fun buildKeysPanel(): View {
        val container = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
        }

        val style = PrefsManager.getStyle(this)
        val typeface = PrefsManager.getTypeface(this)
        val accent = PrefsManager.getAccentColor(this)
        val isDark = PrefsManager.isDarkMode(this) || PrefsManager.hasBgImage(this) || style == PrefsManager.STYLE_LIQUID_GLASS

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
                    "SPACE" -> 4.0f
                    "SHIFT", "DEL", "ENTER", "SYM", "ABC" -> 1.45f
                    "LANG" -> 1.15f
                    else -> 1f
                }

                val isSpecial = keyCode in listOf("SHIFT", "DEL", "ENTER", "SYM", "ABC", "LANG")
                val isAccent = keyCode == "ENTER" || (keyCode == "SHIFT" && (isShift || isCaps))

                val keyView = TextView(this).apply {
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight)
                    lp.setMargins(dp(3), dp(3), dp(3), dp(3))
                    layoutParams = lp
                    gravity = Gravity.CENTER
                    setTypeface(typeface)
                    textSize = if (isSpecial && keyCode != "LANG") 14f else 18f
                    text = getKeyLabel(keyCode)

                    background = createKeyDrawable(style, isDark, isSpecial, isAccent, accent, isPressed = false)

                    if (isAccent) {
                        setTextColor(Color.parseColor("#111318"))
                    } else if (isDark || style == PrefsManager.STYLE_LIQUID_GLASS) {
                        setTextColor(Color.WHITE)
                        setShadowLayer(2f, 0f, 1f, Color.argb(130, 0, 0, 0))
                    } else {
                        setTextColor(Color.parseColor("#202124"))
                    }
                }

                setupKeyTouch(keyView, keyCode, style, isDark, isSpecial, isAccent, accent)
                rowLayout.addView(keyView)
            }
            container.addView(rowLayout)
        }
        return container
    }

    private fun createKeyDrawable(
        style: String,
        isDark: Boolean,
        isSpecial: Boolean,
        isAccent: Boolean,
        accent: Int,
        isPressed: Boolean
    ): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(if (style == PrefsManager.STYLE_LIQUID_GLASS) 12 else 9).toFloat()
            when (style) {
                PrefsManager.STYLE_LIQUID_GLASS -> {
                    if (isAccent) {
                        setColor(if (isPressed) Color.WHITE else accent)
                        setStroke(dp(1), Color.argb(180, 255, 255, 255))
                    } else {
                        val top = if (isPressed) Color.argb(175, 255, 255, 255)
                        else if (isSpecial) Color.argb(75, 255, 255, 255)
                        else Color.argb(105, 255, 255, 255)
                        val bottom = if (isPressed) Color.argb(135, 255, 255, 255)
                        else Color.argb(50, 255, 255, 255)
                        colors = intArrayOf(top, bottom)
                        orientation = GradientDrawable.Orientation.TOP_BOTTOM
                        setStroke(dp(1), Color.argb(145, 255, 255, 255))
                    }
                }
                PrefsManager.STYLE_FROSTED -> {
                    val fill = when {
                        isAccent -> accent
                        isPressed -> Color.argb(190, 255, 255, 255)
                        isDark -> if (isSpecial) Color.argb(150, 42, 46, 56) else Color.argb(175, 58, 64, 78)
                        else -> if (isSpecial) Color.argb(195, 212, 218, 228) else Color.argb(225, 255, 255, 255)
                    }
                    setColor(fill)
                    setStroke(1, Color.argb(65, 255, 255, 255))
                }
                else -> {
                    val fill = when {
                        isAccent -> accent
                        isPressed -> Color.parseColor("#8899AA")
                        isDark -> if (isSpecial) Color.parseColor("#2B303A") else Color.parseColor("#3B414E")
                        else -> if (isSpecial) Color.parseColor("#D8DEE9") else Color.parseColor("#FFFFFF")
                    }
                    setColor(fill)
                }
            }
        }
    }

    private fun setupKeyTouch(
        view: TextView,
        keyCode: String,
        style: String,
        isDark: Boolean,
        isSpecial: Boolean,
        isAccent: Boolean,
        accent: Int
    ) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = createKeyDrawable(style, isDark, isSpecial, isAccent, accent, isPressed = true)
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(55).start()
                    vibrate()
                    if (!isSpecial && keyCode != "SPACE") {
                        showKeyPreview(v, getKeyLabel(keyCode))
                    }
                    if (keyCode == "DEL") {
                        performBackspace()
                        startDeleteRepeat()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = createKeyDrawable(style, isDark, isSpecial, isAccent, accent, isPressed = false)
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140)
                        .setInterpolator(OvershootInterpolator(2.0f))
                        .start()
                    hideKeyPreview()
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

    private fun buildEmojiPanel(): View {
        val wrapper = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val grid = GridLayout(this).apply {
            columnCount = 8
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        for (emoji in emojiList) {
            val tv = TextView(this).apply {
                text = emoji
                textSize = 24f
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                layoutParams = lp
                setOnClickListener {
                    vibrate()
                    it.animate().scaleX(1.25f).scaleY(1.25f).setDuration(80).withEndAction {
                        it.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                    }.start()
                    currentInputConnection?.commitText(emoji, 1)
                }
            }
            grid.addView(tv)
        }
        scroll.addView(grid)
        wrapper.addView(scroll)

        val bottomBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(40)
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val backBtn = makePillButton("ABC", true) {
            currentPanel = Panel.KEYS
            renderAll(animatePanel = true)
        }
        val delBtn = makePillButton("⌫", false) {
            performBackspace()
        }
        bottomBar.addView(backBtn)
        bottomBar.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        bottomBar.addView(delBtn)
        wrapper.addView(bottomBar)
        return wrapper
    }

    private fun buildClipboardPanel(): View {
        val wrapper = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val header = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(36)
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Буфер обмена"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(makePillButton("Очистить", false) {
            PrefsManager.clearClipboard(this)
            renderAll(animatePanel = false)
        })
        wrapper.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val items = PrefsManager.getClipboardItems(this)
        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Скопированный текст появится здесь"
                textSize = 13f
                setTextColor(Color.argb(180, 255, 255, 255))
                setPadding(dp(8), dp(24), dp(8), dp(8))
                gravity = Gravity.CENTER
            })
        } else {
            for (item in items) {
                val card = TextView(this).apply {
                    text = item
                    textSize = 13f
                    maxLines = 2
                    setTextColor(Color.WHITE)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.setMargins(0, dp(4), 0, dp(4))
                    layoutParams = lp
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.argb(95, 255, 255, 255))
                    }
                    setOnClickListener {
                        vibrate()
                        currentInputConnection?.commitText(item, 1)
                        currentPanel = Panel.KEYS
                        renderAll(animatePanel = true)
                    }
                }
                list.addView(card)
            }
        }
        scroll.addView(list)
        wrapper.addView(scroll)
        return wrapper
    }

    private fun buildSettingsPanel(): View {
        val scroll = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }

        fun addLabel(title: String) {
            list.addView(TextView(this).apply {
                text = title
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.argb(210, 255, 255, 255))
                setPadding(dp(4), dp(8), dp(4), dp(4))
            })
        }

        addLabel("Стиль")
        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val curStyle = PrefsManager.getStyle(this)
        styleRow.addView(makeChip("Expressive", curStyle == PrefsManager.STYLE_EXPRESSIVE) {
            PrefsManager.setStyle(this, PrefsManager.STYLE_EXPRESSIVE)
            renderAll(animatePanel = false)
        })
        styleRow.addView(makeChip("Матовый", curStyle == PrefsManager.STYLE_FROSTED) {
            PrefsManager.setStyle(this, PrefsManager.STYLE_FROSTED)
            renderAll(animatePanel = false)
        })
        styleRow.addView(makeChip("Liquid Glass", curStyle == PrefsManager.STYLE_LIQUID_GLASS) {
            PrefsManager.setStyle(this, PrefsManager.STYLE_LIQUID_GLASS)
            renderAll(animatePanel = false)
        })
        list.addView(styleRow)

        addLabel("Фон")
        val bgRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bgRow.addView(makeChip("Сменить фото", false) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("open_photo_picker", true)
            }
            startActivity(intent)
        })
        bgRow.addView(makeChip("Убрать", false) {
            PrefsManager.clearBgImage(this)
            renderAll(animatePanel = false)
        })
        list.addView(bgRow)

        addLabel("Цвет")
        val colorScroll = HorizontalScrollView(this)
        val colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val curAccent = PrefsManager.getAccentColor(this)
        for (color in PrefsManager.ACCENT_PALETTE) {
            val dot = View(this).apply {
                val lp = LinearLayout.LayoutParams(dp(30), dp(30))
                lp.setMargins(dp(4), dp(2), dp(4), dp(2))
                layoutParams = lp
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (color == curAccent) setStroke(dp(2), Color.WHITE)
                }
                setOnClickListener {
                    vibrate()
                    PrefsManager.setAccentColor(this@GlassKeyboardService, color)
                    renderAll(animatePanel = false)
                }
            }
            colorRow.addView(dot)
        }
        colorScroll.addView(colorRow)
        list.addView(colorScroll)

        addLabel("Тема")
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val isDark = PrefsManager.isDarkMode(this)
        themeRow.addView(makeChip("Светлая", !isDark) {
            PrefsManager.setDarkMode(this, false)
            renderAll(animatePanel = false)
        })
        themeRow.addView(makeChip("Тёмная", isDark) {
            PrefsManager.setDarkMode(this, true)
            renderAll(animatePanel = false)
        })
        list.addView(themeRow)

        addLabel("Размер клавиш")
        val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val curSize = PrefsManager.getKeySize(this)
        sizeRow.addView(makeChip("Мини", curSize == PrefsManager.SIZE_MINI) {
            PrefsManager.setKeySize(this, PrefsManager.SIZE_MINI)
            renderAll(animatePanel = false)
        })
        sizeRow.addView(makeChip("Малые", curSize == PrefsManager.SIZE_SMALL) {
            PrefsManager.setKeySize(this, PrefsManager.SIZE_SMALL)
            renderAll(animatePanel = false)
        })
        sizeRow.addView(makeChip("Обычные", curSize == PrefsManager.SIZE_NORMAL) {
            PrefsManager.setKeySize(this, PrefsManager.SIZE_NORMAL)
            renderAll(animatePanel = false)
        })
        sizeRow.addView(makeChip("Большие", curSize == PrefsManager.SIZE_LARGE) {
            PrefsManager.setKeySize(this, PrefsManager.SIZE_LARGE)
            renderAll(animatePanel = false)
        })
        list.addView(sizeRow)

        addLabel("Шрифт")
        val fontScroll = HorizontalScrollView(this)
        val fontRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val curFont = PrefsManager.getFont(this)
        val fonts = listOf(
            "Системный" to PrefsManager.FONT_DEFAULT,
            "Nunito" to PrefsManager.FONT_MEDIUM,
            "Unbounded" to PrefsManager.FONT_BOLD,
            "Mono" to PrefsManager.FONT_MONO,
            "Caveat" to PrefsManager.FONT_CASUAL,
            "Serif" to PrefsManager.FONT_SERIF
        )
        for ((name, id) in fonts) {
            fontRow.addView(makeChip(name, curFont == id) {
                PrefsManager.setFont(this, id)
                renderAll(animatePanel = false)
            })
        }
        fontScroll.addView(fontRow)
        list.addView(fontScroll)

        scroll.addView(list)
        return scroll
    }

    private fun makeChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val accent = PrefsManager.getAccentColor(this)
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(dp(3), dp(2), dp(3), dp(2))
            layoutParams = lp
            setTextColor(if (selected) Color.parseColor("#111318") else Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (selected) accent else Color.argb(120, 45, 50, 62))
            }
            setOnClickListener {
                vibrate()
                onClick()
            }
        }
    }

    private fun makePillButton(label: String, accentBg: Boolean, onClick: () -> Unit): TextView {
        val accent = PrefsManager.getAccentColor(this)
        return TextView(this).apply {
            text = label
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setTextColor(if (accentBg) Color.parseColor("#111318") else Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (accentBg) accent else Color.argb(130, 50, 55, 68))
            }
            setOnClickListener {
                vibrate()
                onClick()
            }
        }
    }

    private fun getKeyLabel(keyCode: String): String {
        return when (keyCode) {
            "SHIFT" -> if (isCaps) "⇪" else if (isShift) "⬆" else "⇧"
            "DEL" -> "⌫"
            "ENTER" -> "↵"
            "SYM" -> "?123"
            "ABC" -> if (currentLang == Lang.RU) "АБВ" else "ABC"
            "LANG" -> "🌐"
            "SPACE" -> if (currentLang == Lang.RU) "Русский" else "English"
            else -> if (currentLayer == Layer.LETTERS && (isShift || isCaps)) {
                keyCode.uppercase()
            } else {
                keyCode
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
                renderAll(animatePanel = false)
            }
            "SYM" -> {
                currentLayer = Layer.SYMBOLS
                renderAll(animatePanel = false)
            }
            "ABC" -> {
                currentLayer = Layer.LETTERS
                renderAll(animatePanel = false)
            }
            "LANG" -> {
                currentLang = if (currentLang == Lang.RU) Lang.EN else Lang.RU
                currentLayer = Layer.LETTERS
                renderAll(animatePanel = false)
            }
            "SPACE" -> ic.commitText(" ", 1)
            "ENTER" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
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
                    renderAll(animatePanel = false)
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
                repeatHandler.postDelayed(this, 60)
            }
        }
    }

    private fun startDeleteRepeat() {
        isDeleting = true
        repeatHandler.postDelayed(deleteRunnable, 360)
    }

    private fun stopDeleteRepeat() {
        isDeleting = false
        repeatHandler.removeCallbacks(deleteRunnable)
    }

    private fun vibrate() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(16, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(16)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
