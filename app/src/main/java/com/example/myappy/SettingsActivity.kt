package com.example.myappy

import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class SettingsActivity : AppCompatActivity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var speedSeekBar: SeekBar
    private lateinit var speedText: TextView
    private lateinit var controlModeSwitch: SwitchCompat
    private lateinit var controlDescriptionText: TextView
    private lateinit var blockStyleSwitch: SwitchCompat
    private lateinit var blockStyleDescriptionText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        
        // Скрываем системную навигационную панель
        hideSystemUI()

        prefs = getSharedPreferences("TetrisPrefs", MODE_PRIVATE)
        
        speedSeekBar = findViewById(R.id.speedSeekBar)
        speedText = findViewById(R.id.speedText)
        controlModeSwitch = findViewById(R.id.controlModeSwitch)
        controlDescriptionText = findViewById(R.id.controlDescriptionText)
        blockStyleSwitch = findViewById(R.id.blockStyleSwitch)
        blockStyleDescriptionText = findViewById(R.id.blockStyleDescriptionText)
        
        // Загрузка сохраненной скорости
        val savedSpeed = prefs.getInt("gameSpeed", 5)
        speedSeekBar.progress = savedSpeed
        updateSpeedText(savedSpeed)

        // Загрузка сохраненного режима управления (0 - кнопки, 1 - свайпы)
        val controlMode = prefs.getInt("controlMode", 1)
        controlModeSwitch.isChecked = controlMode == 1
        updateControlDescription(controlMode)
        
        // Загрузка сохраненного стиля блоков (0 - простые, 1 - оформленные)
        val blockStyle = prefs.getInt("blockStyle", 1)
        blockStyleSwitch.isChecked = blockStyle == 1
        updateBlockStyleDescription(blockStyle)

        speedSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                // Убедимся, что скорость не меньше 1
                val safeProgress = if (progress < 1) 1 else progress
                if (safeProgress != progress && fromUser) {
                    seekBar?.progress = safeProgress
                }
                updateSpeedText(safeProgress)
                prefs.edit().putInt("gameSpeed", safeProgress).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        
        controlModeSwitch.setOnCheckedChangeListener { _, isChecked ->
            val mode = if (isChecked) 1 else 0
            updateControlDescription(mode)
            prefs.edit().putInt("controlMode", mode).apply()
        }
        
        blockStyleSwitch.setOnCheckedChangeListener { _, isChecked ->
            val style = if (isChecked) 1 else 0
            updateBlockStyleDescription(style)
            prefs.edit().putInt("blockStyle", style).apply()
        }

        findViewById<Button>(R.id.backButton).setOnClickListener {
            finish()
        }
    }

    private fun updateSpeedText(speed: Int) {
        speedText.text = "Скорость: $speed"
    }
    
    private fun updateControlDescription(mode: Int) {
        controlDescriptionText.text = when (mode) {
            0 -> "Кнопки (стандартно)"
            1 -> "Свайпы (по экрану)"
            else -> "Кнопки (стандартно)"
        }
    }
    
    private fun updateBlockStyleDescription(style: Int) {
        blockStyleDescriptionText.text = when (style) {
            0 -> "Простые блоки"
            1 -> "Оформленные блоки"
            else -> "Простые блоки"
        }
    }

    // Безопасный метод скрытия системного UI
    private fun hideSystemUI() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.let { controller ->
                    // Скрываем как статусбар, так и навигационную панель
                    controller.hide(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
                    controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                
                // Устанавливаем черный цвет для навигационной панели
                window.navigationBarColor = Color.BLACK
                
                // Делаем контент видимым за границами отступов
                window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
                
                // Устанавливаем черный цвет для навигационной панели
                window.navigationBarColor = Color.BLACK
            }
            
            // Устанавливаем флаги для полноэкранного режима
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        } catch (e: Exception) {
            // Игнорируем ошибки при скрытии UI
            Log.e("SettingsActivity", "Ошибка при скрытии системного UI", e)
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }
} 