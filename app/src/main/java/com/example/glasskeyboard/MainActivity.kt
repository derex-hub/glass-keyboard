package com.example.glasskeyboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvBgStatus: TextView
    private lateinit var rgTheme: RadioGroup
    private lateinit var rgFont: RadioGroup
    private lateinit var sbDim: SeekBar

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            saveBackgroundImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvBgStatus = findViewById(R.id.tvBgStatus)
        rgTheme = findViewById(R.id.rgTheme)
        rgFont = findViewById(R.id.rgFont)
        sbDim = findViewById(R.id.sbDim)

        findViewById<Button>(R.id.btnEnableKeyboard).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<Button>(R.id.btnSelectKeyboard).setOnClickListener {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<Button>(R.id.btnPickPhoto).setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        findViewById<Button>(R.id.btnClearPhoto).setOnClickListener {
            PrefsManager.clearBgImage(this)
            updateBgStatus()
            Toast.makeText(this, "Фон убран", Toast.LENGTH_SHORT).show()
        }

        if (intent?.getBooleanExtra("open_photo_picker", false) == true) {
            pickImageLauncher.launch("image/*")
        }

        syncRadios()

        rgTheme.setOnCheckedChangeListener { _, checkedId ->
            val style = when (checkedId) {
                R.id.rbThemeNormal -> PrefsManager.STYLE_EXPRESSIVE
                R.id.rbThemeFrosted -> PrefsManager.STYLE_FROSTED
                else -> PrefsManager.STYLE_LIQUID_GLASS
            }
            PrefsManager.setStyle(this, style)
        }

        rgFont.setOnCheckedChangeListener { _, checkedId ->
            val font = when (checkedId) {
                R.id.rbFontMedium -> PrefsManager.FONT_MEDIUM
                R.id.rbFontBold -> PrefsManager.FONT_BOLD
                R.id.rbFontMono -> PrefsManager.FONT_MONO
                R.id.rbFontCasual -> PrefsManager.FONT_CASUAL
                R.id.rbFontSerif -> PrefsManager.FONT_SERIF
                else -> PrefsManager.FONT_DEFAULT
            }
            PrefsManager.setFont(this, font)
        }

        sbDim.progress = PrefsManager.getBgDim(this)
        sbDim.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    PrefsManager.setBgDim(this@MainActivity, progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        updateBgStatus()
    }

    override fun onResume() {
        super.onResume()
        updateKeyboardStatus()
        syncRadios()
        updateBgStatus()
    }

    private fun syncRadios() {
        when (PrefsManager.getStyle(this)) {
            PrefsManager.STYLE_EXPRESSIVE -> findViewById<RadioButton>(R.id.rbThemeNormal).isChecked = true
            PrefsManager.STYLE_FROSTED -> findViewById<RadioButton>(R.id.rbThemeFrosted).isChecked = true
            else -> findViewById<RadioButton>(R.id.rbThemeGlass).isChecked = true
        }
        when (PrefsManager.getFont(this)) {
            PrefsManager.FONT_MEDIUM -> findViewById<RadioButton>(R.id.rbFontMedium).isChecked = true
            PrefsManager.FONT_BOLD -> findViewById<RadioButton>(R.id.rbFontBold).isChecked = true
            PrefsManager.FONT_MONO -> findViewById<RadioButton>(R.id.rbFontMono).isChecked = true
            PrefsManager.FONT_CASUAL -> findViewById<RadioButton>(R.id.rbFontCasual).isChecked = true
            PrefsManager.FONT_SERIF -> findViewById<RadioButton>(R.id.rbFontSerif).isChecked = true
            else -> findViewById<RadioButton>(R.id.rbFontDefault).isChecked = true
        }
    }

    private fun updateKeyboardStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any {
            it.packageName == packageName
        }
        val defaultIme = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: ""
        val isDefault = defaultIme.startsWith(packageName)

        tvStatus.text = when {
            isDefault -> "Статус: Включена и выбрана главной"
            isEnabled -> "Статус: Включена (нажмите шаг 2, чтобы сделать главной)"
            else -> "Статус: Не включена (нажмите шаг 1)"
        }
    }

    private fun updateBgStatus() {
        tvBgStatus.text = if (PrefsManager.hasBgImage(this)) {
            "Фото фона установлено"
        } else {
            "Фон не выбран (используется стандартный)"
        }
    }

    private fun saveBackgroundImage(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(PrefsManager.getBgFile(this)).use { output ->
                    input.copyTo(output)
                }
            }
            updateBgStatus()
            Toast.makeText(this, "Фото установлено на фон!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
        }
    }
}
