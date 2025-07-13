package com.example.myappy

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.PowerManager
import android.os.Build
import android.graphics.Color
import android.view.WindowManager
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.UpdateAppearance
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.Spannable
import android.graphics.Rect
import android.view.ViewGroup
import android.graphics.Canvas
import android.view.SurfaceHolder
import android.view.SurfaceView

class MenuActivity : AppCompatActivity(), SurfaceHolder.Callback {
    private lateinit var soundManager: SoundManager
    private val handler = Handler(Looper.getMainLooper())
    private var soundLoadedCheck: Runnable? = null
    private var menuSoundPlayed = false
    private lateinit var starBackground: MenuStarBackground
    private var isDrawing = false
    private var drawingThread: Thread? = null
    
    // Приемник событий для отслеживания состояния экрана
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Экран выключен, останавливаем музыку
                    Log.d("MenuActivity", "Экран выключен, останавливаем музыку")
                    if (::soundManager.isInitialized) {
                        soundManager.stopSound(SoundManager.MENU)
                    }
                    // Убираем все ожидающие проверки
                    soundLoadedCheck?.let {
                        handler.removeCallbacks(it)
                        soundLoadedCheck = null
                    }
                    stopDrawing()
                }
                Intent.ACTION_SCREEN_ON -> {
                    // Экран включен, проверяем нужно ли возобновить звук
                    Log.d("MenuActivity", "Экран включен, проверяем необходимость воспроизведения звука")
                    if (::soundManager.isInitialized && hasWindowFocus()) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            setupSoundPlayback()
                        }, 300)
                    }
                    startDrawing()
                }
            }
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_menu)
        
        // Скрываем системную навигационную панель
        hideSystemUI()

        // Инициализируем SoundManager для звуков меню
        soundManager = SoundManager(this)
        Log.d("MenuActivity", "SoundManager инициализирован")
        
        // Инициализируем звездный фон
        val starBackgroundView = findViewById<SurfaceView>(R.id.starBackgroundView)
        starBackgroundView.holder.addCallback(this)
        starBackground = MenuStarBackground(starBackgroundView)
        
        // Устанавливаем версию приложения
        val versionText = findViewById<TextView>(R.id.versionText)
        try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            versionText.text = "Версия ${packageInfo.versionName}"
        } catch (e: PackageManager.NameNotFoundException) {
            versionText.text = "Версия 1.2" // Резервный вариант
        }
        
        // Добавляем разноцветный текст для названия "ЦВЕТРИС"
        setColorfulTitle()

        findViewById<Button>(R.id.startButton).setOnClickListener {
            Log.d("MenuActivity", "Нажата кнопка СТАРТ, выводим диагностику звуков:")
            Log.d("MenuActivity", soundManager.getLoadedSoundsInfo())
            
            // Останавливаем звук меню перед запуском игры
            soundManager.stopSound(SoundManager.MENU)
            Log.d("MenuActivity", "Звук меню остановлен перед запуском игры")
            
            // Воспроизводим звук старта игры прямо здесь с небольшой задержкой
            if (soundManager.isSoundLoaded(SoundManager.LEVEL_UP)) {
                soundManager.playSound(SoundManager.LEVEL_UP)
                Log.d("MenuActivity", "Звук старта игры воспроизведен из меню")
            } else {
                Log.d("MenuActivity", "Звук старта игры не загружен")
            }
            
            // Добавляем задержку, чтобы звук успел начать воспроизводиться
            Handler(Looper.getMainLooper()).postDelayed({
                startActivity(Intent(this, MainActivity::class.java))
            }, 300) // Небольшая задержка для воспроизведения звука
        }

        findViewById<Button>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        findViewById<Button>(R.id.leaderboardButton).setOnClickListener {
            startActivity(Intent(this, LeaderboardActivity::class.java))
        }

        findViewById<Button>(R.id.exitButton).setOnClickListener {
            finish()
            System.exit(0)
        }
        
        // Регистрируем приемник для отслеживания состояния экрана
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
        
        // Настраиваем периодическую проверку загрузки звука меню
        setupSoundPlayback()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        startDrawing()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // Обновляем размеры звездного фона при изменении размера поверхности
        starBackground = MenuStarBackground(findViewById(R.id.starBackgroundView))
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stopDrawing()
    }

    private fun startDrawing() {
        if (isDrawing) return
        isDrawing = true
        
        drawingThread = Thread {
            while (isDrawing) {
                val canvas = findViewById<SurfaceView>(R.id.starBackgroundView).holder.lockCanvas()
                if (canvas != null) {
                    try {
                        starBackground.update()
                        starBackground.draw(canvas)
                    } finally {
                        findViewById<SurfaceView>(R.id.starBackgroundView).holder.unlockCanvasAndPost(canvas)
                    }
                }
                Thread.sleep(16) // ~60 FPS
            }
        }
        drawingThread?.start()
    }

    private fun stopDrawing() {
        isDrawing = false
        drawingThread?.join()
        drawingThread = null
    }
    
    // Добавляем метод для проверки, включен ли экран
    private fun isScreenOn(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT_WATCH) {
            powerManager.isInteractive
        } else {
            @Suppress("DEPRECATION")
            powerManager.isScreenOn
        }
    }
    
    private fun setupSoundPlayback() {
        // Останавливаем предыдущую проверку если она была
        soundLoadedCheck?.let {
            handler.removeCallbacks(it)
            soundLoadedCheck = null
        }
        
        // Если экран выключен, не воспроизводим звук
        if (!isScreenOn()) {
            Log.d("MenuActivity", "Экран выключен, звук меню не будет воспроизведен")
            return
        }
        
        // Сбрасываем флаг - мы хотим воспроизвести звук заново
        menuSoundPlayed = false
        
        try {
            // Создаем Runnable для периодической проверки загрузки звуков
            soundLoadedCheck = object : Runnable {
                override fun run() {
                    // Проверяем состояние экрана при каждой попытке воспроизведения
                    if (!isScreenOn()) {
                        Log.d("MenuActivity", "Экран выключен, прекращаем попытки воспроизведения звука")
                        soundLoadedCheck = null
                        return
                    }
                    
                    if (soundManager.isSoundLoaded(SoundManager.MENU)) {
                        // Звук загружен, воспроизводим его
                        soundManager.playSound(SoundManager.MENU)
                        menuSoundPlayed = true
                        Log.d("MenuActivity", "Звук MENU успешно воспроизведен")
                        // Больше не проверяем
                        soundLoadedCheck = null
                    } else {
                        // Звук еще не загружен, продолжаем проверять
                        Log.d("MenuActivity", "Звук MENU еще не загружен, проверим снова через 100мс")
                        handler.postDelayed(this, 100)
                    }
                }
            }
            
            // Запускаем первую проверку
            soundLoadedCheck?.let {
                handler.post(it)
            }
        } catch (e: Exception) {
            Log.e("MenuActivity", "Ошибка при настройке воспроизведения звука", e)
        }
    }
    
    override fun onResume() {
        super.onResume()
        
        // Полностью пересоздаем SoundManager при каждом возобновлении активности
        // для решения проблемы с пропаданием звуков на разных устройствах
        try {
            Log.d("MenuActivity", "onResume: Переинициализация SoundManager")
            soundManager.release()
            soundManager = SoundManager(this)
            Log.d("MenuActivity", "onResume: SoundManager пересоздан")
            
            // Обновляем цветной текст на случай, если он был изменен
            setColorfulTitle()
            
            // Воспроизводим звук меню с небольшой задержкой для загрузки звуков
            Handler(Looper.getMainLooper()).postDelayed({
                if (isScreenOn()) {
                    setupSoundPlayback()
                }
            }, 300)
        } catch (e: Exception) {
            Log.e("MenuActivity", "Ошибка при пересоздании SoundManager", e)
        }
    }
    
    override fun onPause() {
        super.onPause()
        // Убираем ожидающие проверки при уходе с экрана
        soundLoadedCheck?.let {
            handler.removeCallbacks(it)
            soundLoadedCheck = null
        }
        
        // Останавливаем звук при выходе из активности
        try {
            if (::soundManager.isInitialized) {
                Log.d("MenuActivity", "onPause: Останавливаем музыку")
                soundManager.stopSound(SoundManager.MENU)
            }
        } catch (e: Exception) {
            Log.e("MenuActivity", "Ошибка при остановке звука в onPause", e)
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        try {
            // Отписываемся от получения событий экрана
            unregisterReceiver(screenStateReceiver)
            
            // Освобождаем ресурсы звука
            if (::soundManager.isInitialized) {
                soundManager.release()
            }
            
            // Убираем все ожидающие проверки
            soundLoadedCheck?.let {
                handler.removeCallbacks(it)
                soundLoadedCheck = null
            }
        } catch (e: Exception) {
            Log.e("MenuActivity", "Ошибка при очистке ресурсов", e)
        }
    }

    // Метод для установки разноцветного текста "ЦВЕТРИС"
    private fun setColorfulTitle() {
        val titleText = findViewById<TextView>(R.id.titleText)
        val title = "ЦВЕТРИС"
        
        // Устанавливаем разные цвета для каждой буквы
        val colors = arrayOf(
            android.graphics.Color.parseColor("#9C27B0"), // Ц - пурпурный
            android.graphics.Color.parseColor("#2196F3"), // В - голубой
            android.graphics.Color.parseColor("#4CAF50"), // Е - зеленый
            android.graphics.Color.parseColor("#FFC107"), // Т - желтый
            android.graphics.Color.parseColor("#FF5722"), // Р - оранжевый
            android.graphics.Color.parseColor("#E91E63"), // И - розовый
            android.graphics.Color.parseColor("#3F51B5")  // С - синий
        )
        
        // Делаем текст жирным для лучшей видимости
        titleText.setTypeface(titleText.typeface, Typeface.BOLD)
        
        // Включаем интервал между буквами
        titleText.letterSpacing = 0.05f
        
        // ПРОСТОЙ подход: используем стандартный метод setShadowLayer 
        // для создания теней вокруг текста
        titleText.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        
        // Устанавливаем толстую белую тень с размытием = 0 для имитации обводки
        titleText.setShadowLayer(10f, 0f, 0f, Color.WHITE)
        
        // Создаем spannable строку для раскраски текста
        val spannableString = SpannableString(title)
        for (i in title.indices) {
            spannableString.setSpan(
                ForegroundColorSpan(colors[i]),
                i, i + 1,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        
        // Устанавливаем разноцветный текст
        titleText.setText(spannableString, TextView.BufferType.SPANNABLE)
        
        // Запускаем анимацию переливающегося блика
        startShimmerAnimation(titleText, colors)
    }
    
    // Функция для создания анимации переливающегося блика с паузой
    private fun startShimmerAnimation(textView: TextView, colors: Array<Int>) {
        // Создаем анимацию градиента для эффекта "блика" с паузой
        val animator = android.animation.ValueAnimator.ofFloat(-1f, 3f)
        animator.repeatCount = android.animation.ValueAnimator.INFINITE
        animator.duration = 1000 // Общая длительность анимации (1 секунда)
        animator.repeatMode = android.animation.ValueAnimator.RESTART
        animator.interpolator = android.view.animation.LinearInterpolator()
        
        animator.addUpdateListener { animation ->
            val value = animation.animatedValue as Float
            
            if (textView.width <= 0) return@addUpdateListener
            
            val title = "ЦВЕТРИС"
            val spannableString = SpannableString(title)
            
            // Эффект блика применяется только когда value находится в диапазоне [-1, 1]
            if (value <= 1f) {
                val width = textView.width.toFloat()
                val blikPosition = width * (value + 1) / 2
                
                for (i in spannableString.indices) {
                    // Получаем базовый цвет буквы
                    var color = colors[i]
                    
                    // Вычисляем позицию текущей буквы
                    val letterWidth = width / spannableString.length
                    val letterPosition = letterWidth * (i + 0.5f) // центр буквы
                    
                    // Вычисляем расстояние от блика до буквы
                    val distance = Math.abs(blikPosition - letterPosition)
                    val maxDistance = width / 4
                    
                    // Если буква попадает в зону блика, сделаем ее светлее
                    if (distance < maxDistance) {
                        // Чем ближе буква к центру блика, тем светлее она будет
                        val factor = 1.0f - distance / maxDistance
                        val brightnessFactor = factor * 0.6f // 0.6 - интенсивность блика (60%)
                        
                        // Осветляем базовый цвет буквы
                        val red = android.graphics.Color.red(color)
                        val green = android.graphics.Color.green(color)
                        val blue = android.graphics.Color.blue(color)
                        
                        // Рассчитываем новые значения цветов с учетом блика
                        val newRed = (red + (255 - red) * brightnessFactor).toInt().coerceIn(0, 255)
                        val newGreen = (green + (255 - green) * brightnessFactor).toInt().coerceIn(0, 255)
                        val newBlue = (blue + (255 - blue) * brightnessFactor).toInt().coerceIn(0, 255)
                        
                        color = android.graphics.Color.rgb(newRed, newGreen, newBlue)
                    }
                    
                    // Применяем цвет к букве
                    spannableString.setSpan(
                        ForegroundColorSpan(color),
                        i, i + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            } else {
                // Если блик за пределами текста, просто применяем базовые цвета
                for (i in spannableString.indices) {
                    spannableString.setSpan(
                        ForegroundColorSpan(colors[i]),
                        i, i + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
            
            // Обновляем текст с новыми цветами
            textView.setText(spannableString, TextView.BufferType.SPANNABLE)
            
            // Важно: после обновления текста восстанавливаем тень
            textView.setShadowLayer(10f, 0f, 0f, Color.WHITE)
        }
        
        // Запускаем анимацию
        animator.start()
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
            Log.e("MenuActivity", "Ошибка при скрытии системного UI", e)
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }
} 