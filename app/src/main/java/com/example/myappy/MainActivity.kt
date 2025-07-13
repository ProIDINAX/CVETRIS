package com.example.myappy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import kotlin.math.abs
import android.os.Build
import android.graphics.Color
import android.view.GestureDetector
import android.widget.RelativeLayout
import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Typeface
import android.widget.FrameLayout
import android.provider.Settings
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.widget.Toast
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Dispatchers

class MainActivity : AppCompatActivity(), GameEventListener {
    private lateinit var gameView: SurfaceView
    private lateinit var game: TetrisGame
    private lateinit var scoreText: TextView
    private lateinit var highScoreText: TextView
    private lateinit var levelText: TextView
    private lateinit var gameOverText: TextView
    private lateinit var pauseMenuLayout: ConstraintLayout
    private lateinit var buttonsContainer: View
    private var isPausedManually = false
    private var wasSystemPaused = false
    private var isFirstLaunch = true  // Добавляем флаг первого запуска
    private var hasShownGameOverDialog = false  // Флаг для предотвращения двойного показа диалога
    private lateinit var soundManager: SoundManager
    private lateinit var prefs: SharedPreferences
    private lateinit var preferenceManager: PreferenceManager
    private lateinit var popupMessage: PopupMessage
    private lateinit var bonusButton: Button
    private lateinit var leaderboardManager: LeaderboardManager
    
    // Для мерцания кнопки BONUS
    private val handler = Handler(Looper.getMainLooper())
    private var bonusBlinkRunnable: Runnable? = null
    private var lastBonusThreshold = 0
    
    // Режим управления (0 - кнопки, 1 - свайпы)
    private var controlMode = 1
    
    // Переменные для обработки свайпов
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastMoveTime = 0L
    private val SWIPE_THRESHOLD = 100
    private val SWIPE_VELOCITY_THRESHOLD = 100
    private val MOVE_THRESHOLD = 50f  // Увеличен порог для горизонтального движения
    private val MOVE_DELAY = 100L     // Максимальная задержка между движениями фигуры (мс)
    private val MIN_MOVE_DELAY = 60L  // Увеличено минимальное время между движениями для большей плавности
    private val VERTICAL_BIAS_THRESHOLD = 2.5f  // Если вертикальное движение в N раз больше горизонтального, считаем свайп вертикальным
    private val SPEED_FACTOR = 0.5f   // Уменьшено влияние скорости на задержку для более плавного движения
    
    // Переменные для управления кораблем в бонусном режиме
    private var initialBonusTouchX: Float = 0f
    private var initialBonusTouchY: Float = 0f
    private var initialShipX: Float = 0f
    private var initialShipY: Float = 0f

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Экран выключен, приостанавливаем игру и останавливаем звуки
                    Log.d("MainActivity", "Экран выключен, приостанавливаем игру")
                    if (!isPausedManually && !game.isGameOver()) {
                        wasSystemPaused = true
                        forcePause()
                    }
                    if (::soundManager.isInitialized) {
                        soundManager.stopAllSounds()
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    // Экран включен, но игра остается на паузе до возвращения в приложение
                    Log.d("MainActivity", "Экран включен, игра остается на паузе")
                    // Здесь не возобновляем игру, это произойдет в onResume
                }
            }
        }
    }

    companion object {
        private const val REQUEST_INSTRUCTION = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Инициализируем PreferenceManager
        preferenceManager = PreferenceManager(this)

        // Проверяем, первый ли это запуск
        if (preferenceManager.isFirstRun()) {
            // Показываем инструкцию с задержкой в 2 секунды
            Handler(Looper.getMainLooper()).postDelayed({
                startActivityForResult(
                    Intent(this, InstructionActivity::class.java),
                    REQUEST_INSTRUCTION
                )
            }, 2000)
            // Флаг isFirstRun будет установлен в false внутри InstructionActivity
        }

        // Устанавливаем флаг, чтобы экран не выключался во время игры
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        
        // Более безопасный метод скрытия системной навигационной панели
        hideSystemUI()

        // Загружаем настройки
        prefs = getSharedPreferences("TetrisPrefs", MODE_PRIVATE)
        controlMode = prefs.getInt("controlMode", 1)

        // Инициализируем SoundManager для звуков
        soundManager = SoundManager(this)
        Log.d("MainActivity", "SoundManager инициализирован")
        
        // Инициализируем LeaderboardManager для работы с рекордами
        leaderboardManager = LeaderboardManager()

        gameView = findViewById(R.id.gameView)
        scoreText = findViewById(R.id.scoreText)
        highScoreText = findViewById(R.id.highScoreText)
        levelText = findViewById(R.id.levelText)
        gameOverText = findViewById(R.id.gameOverText)
        pauseMenuLayout = findViewById(R.id.pauseMenuLayout)
        buttonsContainer = findViewById(R.id.buttonsContainer)
        bonusButton = findViewById(R.id.bonusButton)
        
        val dropButton = findViewById<ImageButton>(R.id.dropButton)
        val rotateButton = findViewById<ImageButton>(R.id.rotateButton)
        val resumeButton = findViewById<Button>(R.id.resumeButton)
        val quitButton = findViewById<Button>(R.id.quitButton)
        val pauseButton = findViewById<ImageButton>(R.id.pauseButton)

        // Если это первый запуск, скрываем меню паузы и устанавливаем флаги
        if (preferenceManager.isFirstRun()) {
            pauseMenuLayout.visibility = View.GONE
            isFirstLaunch = true
            isPausedManually = false
            wasSystemPaused = false
        }

        // Применяем настройки режима управления к UI
        updateControlMode()

        // Инициализация PopupMessage
        popupMessage = PopupMessage(this)
        val popupContainer = findViewById<FrameLayout>(R.id.popupContainer)
        popupContainer.addView(popupMessage)

        game = TetrisGame(gameView, scoreText)
        game.setGameOverTextView(gameOverText)
        game.setHighScoreTextView(highScoreText)
        game.setLevelTextView(levelText)
        game.setActivity(this)
        game.setGameEventListener(this)
        game.setPopupMessage(popupMessage)
        game.onGameOver = { showNameDialogOnGameOver() }

        // Запускаем игру только если это не первый запуск
        if (!isFirstLaunch) {
            hasShownGameOverDialog = false  // Сбрасываем флаг при начале новой игры
            game.startGame()
        }
        
        // Инициализируем превью следующей фигуры
        val nextShapeView = findViewById<com.example.myappy.NextShapeView>(R.id.nextShapeView)
        game.setNextShapeListener { index ->
            nextShapeView.setNextShapeIndex(index)
        }
        
        // Добавляем ТЕСТОВЫЙ запуск бонусного режима при нажатии на уровень
        levelText.setOnClickListener {
            if (!isPausedManually && !wasSystemPaused && !game.isGameOver()) {
                // Запускаем бонусный режим для тестирования
                game.startBonusMode()
                // Показываем тост для подтверждения
                android.widget.Toast.makeText(this, "Запущен бонусный режим!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        
        // Обработчик нажатия на кнопку BONUS
        bonusButton.setOnClickListener {
            if (!isPausedManually && !wasSystemPaused && !game.isGameOver()) {
                // Запускаем бонусный режим
                game.startBonusMode()
                // Скрываем кнопку
                bonusButton.visibility = View.INVISIBLE
                // Останавливаем анимацию мерцания
                stopBonusButtonBlinking()
                // Сбрасываем порог бонуса на текущий, чтобы кнопка снова появилась при достижении следующего порога
                val currentScore = game.getScore()
                lastBonusThreshold = currentScore / 1000
            }
        }
        
        if (savedInstanceState != null) {
            isPausedManually = savedInstanceState.getBoolean("isPausedManually", false)
            wasSystemPaused = savedInstanceState.getBoolean("wasSystemPaused", false)
            if (isPausedManually || wasSystemPaused) {
                pauseMenuLayout.visibility = View.VISIBLE
            }
        }

        val buttonClickListener = View.OnClickListener { view ->
            if (isPausedManually) return@OnClickListener
            
            if (game.isGameOver()) {
                when (view.id) {
                    R.id.dropButton -> finish()
                    R.id.rotateButton -> {
                        isPausedManually = false
                        wasSystemPaused = false
                        pauseMenuLayout.visibility = View.GONE
                        hasShownGameOverDialog = false  // Сбрасываем флаг при начале новой игры
                        game.startGame()
                    }
                }
            } else {
                when (view.id) {
                    R.id.dropButton -> {
                        if (!game.isFastDropping()) {
                            game.dropPiece()
                        }
                    }
                    R.id.rotateButton -> {
                        if (!game.isFastDropping()) {
                            game.rotatePiece()
                        }
                    }
                }
            }
        }

        dropButton.setOnClickListener(buttonClickListener)
        rotateButton.setOnClickListener(buttonClickListener)

        val rootView = findViewById<View>(android.R.id.content)
        rootView.setOnTouchListener { view, event ->
            if (isPausedManually || wasSystemPaused || game.isFastDropping()) return@setOnTouchListener true

            // Сначала проверяем, активен ли бонусный режим
            if (game.bonusGameMode.state != BonusGameMode.State.INACTIVE && 
                game.bonusGameMode.state != BonusGameMode.State.ANIMATING_IN && 
                game.bonusGameMode.state != BonusGameMode.State.ANIMATING_OUT &&
                game.bonusGameMode.state != BonusGameMode.State.SHIP_DISAPPEARING) {
                // Если бонусный режим активен (корабль появился или активен),
                // управляем кораблем напрямую по координатам касания
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        var touchX = event.x
                        var touchY = event.y

                        // Если экран повернут (угол близок к 180), инвертируем координаты
                        if (game.bonusGameMode.getRotationAngle() > 170f && game.bonusGameMode.getRotationAngle() < 190f) { // Проверяем, что угол ~180
                            touchX = view.width - event.x
                            touchY = view.height - event.y
                        }
                        initialBonusTouchX = touchX
                        initialBonusTouchY = touchY
                        initialShipX = game.bonusGameMode.getShipX()
                        initialShipY = game.bonusGameMode.getShipY()
                        // Корабль не двигаем при первом касании, только запоминаем позиции
                        return@setOnTouchListener true // Событие обработано
                    }
                    MotionEvent.ACTION_MOVE -> {
                        var currentTouchX = event.x
                        var currentTouchY = event.y

                        // Если экран повернут (угол близок к 180), инвертируем координаты
                        if (game.bonusGameMode.getRotationAngle() > 170f && game.bonusGameMode.getRotationAngle() < 190f) { // Проверяем, что угол ~180
                            currentTouchX = view.width - event.x
                            currentTouchY = view.height - event.y
                        }

                        val deltaX = currentTouchX - initialBonusTouchX
                        val deltaY = currentTouchY - initialBonusTouchY

                        val newShipX = initialShipX + deltaX
                        val newShipY = initialShipY + deltaY

                        game.bonusGameMode.setShipPosition(newShipX, newShipY)
                        return@setOnTouchListener true // Событие обработано
                    }
                    MotionEvent.ACTION_UP -> {
                        // При отпускании экрана прекращаем стрельбу
                        game.bonusGameMode.stopTouching()
                        return@setOnTouchListener true
                    }
                }
            } else {
                // Если бонусный режим НЕ активен, используем обычную логику управления
            if (controlMode == 0) {
                // Режим кнопок - обработка касаний для левой/правой части экрана
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                        if (game.isGameOver()) {
                            // Если игра окончена, начинаем новую игру при любом нажатии
                            isPausedManually = false
                            wasSystemPaused = false
                            pauseMenuLayout.visibility = View.GONE
                            hasShownGameOverDialog = false  // Сбрасываем флаг при начале новой игры
                            game.startGame()
                        } else {
                        val screenWidth = view.width
                        val touchX = event.x
                            
                        if (touchX < screenWidth / 2) {
                            game.moveLeft()
                        } else {
                            game.moveRight()
                        }
                    }
                            return@setOnTouchListener true // Событие обработано
                }
                        else -> { /* Do nothing for other actions in button mode */ }
                }
            } else {
                // Режим свайпов - обработка свайпов в разных направлениях
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.x
                        startY = event.y
                        lastX = event.x
                        lastMoveTime = System.currentTimeMillis()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        // Обработка горизонтального движения пальцем
                        if (!game.isGameOver()) {
                            val currentX = event.x
                            val currentY = event.y
                            val deltaX = currentX - lastX
                            val deltaY = abs(currentY - startY)  // Измеряем вертикальное смещение от начальной точки
                            val currentTime = System.currentTimeMillis()
                            val timeDiff = currentTime - lastMoveTime
                            
                            // Проверяем, не является ли движение преимущественно вертикальным
                            val isVerticalSwipe = deltaY > abs(deltaX) * VERTICAL_BIAS_THRESHOLD
                            
                            // Расчет "скорости" движения пальца (пикселей в миллисекунду)
                            val moveSpeed = if (timeDiff > 0) abs(deltaX) / timeDiff else 0f
                            
                            // Адаптивная задержка в зависимости от скорости движения пальца
                            // Чем быстрее движется палец, тем меньше задержка
                            val adaptiveDelay = (MOVE_DELAY - (moveSpeed / SPEED_FACTOR)).toLong()
                                .coerceIn(MIN_MOVE_DELAY, MOVE_DELAY)
                            
                            // Проверяем, прошло ли достаточно времени с последнего движения,
                            // достаточно ли сместился палец по горизонтали и не является ли это 
                            // преимущественно вертикальным свайпом
                            if (timeDiff > adaptiveDelay && 
                                abs(deltaX) > MOVE_THRESHOLD && 
                                !isVerticalSwipe) {
                                
                                // Уменьшен коэффициент и максимальное значение для более плавного движения
                                val moveCount = (moveSpeed * 5).toInt().coerceIn(1, 2)
                                
                                // Для еще большей плавности используем только 1 перемещение за раз,
                                // но чаще обновляем позицию для быстрого движения
                                if (deltaX > 0) {
                                    // Движение вправо
                                    game.moveRight()
                                } else {
                                    // Движение влево
                                    game.moveLeft()
                                }
                                
                                // Обновляем время последнего движения и позицию X
                                lastMoveTime = currentTime
                                lastX = currentX
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val endX = event.x
                        val endY = event.y
                        
                        val diffX = endX - startX
                        val diffY = endY - startY
                        
                        if (game.isGameOver()) {
                            // Если игра окончена, начинаем новую игру при любом свайпе
                            isPausedManually = false
                            wasSystemPaused = false
                            pauseMenuLayout.visibility = View.GONE
                            hasShownGameOverDialog = false  // Сбрасываем флаг при начале новой игры
                            game.startGame()
                        } else {
                            // Если это вертикальный свайп
                            if (abs(diffY) > abs(diffX) && abs(diffY) > SWIPE_THRESHOLD) {
                                if (diffY > 0) {
                                    // Вниз - быстрое падение
                                    game.dropPiece()
                                } else {
                                    // Вверх - вращение
                                    game.rotatePiece()
                                }
                            }
                        }
                        true
                    }
                        else -> { /* Do nothing for other actions */ }
                    }
                }
            }
            return@setOnTouchListener true // По умолчанию возвращаем true, если что-то обработали
        }
        
        resumeButton.setOnClickListener {
            wasSystemPaused = false
            isPausedManually = false
            forceResume()
        }

        quitButton.setOnClickListener {
            game.checkAndUpdateHighScore()
            showNameDialogOnGameOver {
                finish()
            }
        }

        pauseButton.setOnClickListener {
            if (!isPausedManually && !game.isGameOver()) {
                isPausedManually = true
                wasSystemPaused = false
                forcePause()
            }
        }
        
        // Регистрируем приемник событий экрана
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
    }
    
    // Обработка возврата из InstructionActivity для возобновления игры
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_INSTRUCTION && resultCode == Activity.RESULT_OK) {
            wasSystemPaused = false
            isPausedManually = false
            isFirstLaunch = false
            pauseMenuLayout.visibility = View.GONE
            hasShownGameOverDialog = false  // Сбрасываем флаг при начале новой игры
            game.startGame()  // Запускаем игру после закрытия инструкции
        }
    }
    
    private fun updateControlMode() {
        // Обновляем видимость кнопок в зависимости от режима управления
        if (controlMode == 0) {
            // Режим кнопок
            buttonsContainer.visibility = View.VISIBLE
        } else {
            // Режим свайпов
            buttonsContainer.visibility = View.GONE
        }
    }
    
    override fun onResume() {
        super.onResume()
        
        // Перезагружаем режим управления на случай, если пользователь изменил настройки
        controlMode = prefs.getInt("controlMode", 1)
        updateControlMode()
        
        // Переинициализируем звуки при возобновлении активности
        try {
            soundManager.release()
            soundManager = SoundManager(this)
        } catch (e: Exception) {
            Log.e("MainActivity", "Ошибка при переинициализации звуков", e)
        }
        
        // Если это была системная пауза (не ручная) и не конец игры
        if (wasSystemPaused && !isPausedManually && !game.isGameOver()) {
            // Оставляем меню паузы видимым
            pauseMenuLayout.visibility = View.VISIBLE
            game.pauseGame()
        } else if (!isPausedManually && !game.isGameOver()) {
            // Это обычный возврат в приложение - снимаем паузу
            pauseMenuLayout.visibility = View.GONE
            game.resumeGame()
        }
    }

    override fun onPause() {
        super.onPause()
        
        // Не обрабатываем паузу при первом запуске
        if (isFirstLaunch) {
            return
        }

        // Ставим игру на паузу при уходе с экрана
        game.pauseGame()

        // Если это не ручная пауза и не конец игры, помечаем как системную паузу
        if (!isPausedManually && !game.isGameOver()) { 
            wasSystemPaused = true
            pauseMenuLayout.visibility = View.VISIBLE
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("isPausedManually", isPausedManually)
        outState.putBoolean("wasSystemPaused", wasSystemPaused)
    }

    // Методы доступа к состоянию паузы для TetrisGame
    fun isPausedManually(): Boolean = isPausedManually
    
    fun wasSystemPaused(): Boolean = wasSystemPaused
    


    private fun saveScoreToLeaderboardAndThen(playerName: String, onComplete: () -> Unit) {
        if (game.isGameOver()) {
            val score = game.getScore()
            val level = game.getLevel()
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    val deviceId = getDeviceIdentifier()
                    leaderboardManager.saveScore(playerName, score, level, deviceId)
                    runOnUiThread {
                        onComplete()
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Ошибка при сохранении рекорда", e)
                    runOnUiThread {
                        onComplete()
                    }
                }
            }
        } else {
            onComplete()
        }
    }

    /**
     * Проверяет, входит ли рекорд в топ-10, и показывает диалог только если да
     */
    private fun showNameDialogOnGameOver(onComplete: (() -> Unit)? = null) {
        if (game.isGameOver() && !hasShownGameOverDialog) {
            hasShownGameOverDialog = true
            val score = game.getScore()
            
            // Проверяем, входит ли рекорд в топ-10
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    val rank = leaderboardManager.getPlayerRank(score)
                    
                    runOnUiThread {
                        if (rank <= 10) {
                            // Рекорд в топ-10 - показываем диалог
                            val dialog = EnterNameDialog(this@MainActivity) { name ->
                                saveScoreToLeaderboardAndThen(name) {
                                    onComplete?.invoke()
                                }
                            }
                            dialog.show()
                        } else {
                            // Рекорд не в топ-10 - просто завершаем
                            onComplete?.invoke()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("MainActivity", "Ошибка при проверке позиции рекорда", e)
                    runOnUiThread {
                        onComplete?.invoke()
                    }
                }
            }
        } else {
            onComplete?.invoke()
        }
    }
    
    private fun getDeviceIdentifier(): String {
        return Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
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
            Log.e("MainActivity", "Ошибка при скрытии системного UI", e)
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        } else if (::game.isInitialized && !isFirstLaunch) {
            // При потере фокуса ставим игру на паузу только если это не первый запуск
            game.pauseGame()
            // Показываем меню паузы
            wasSystemPaused = true
            pauseMenuLayout.visibility = View.VISIBLE
        }
    }

    // Переопределяем обработку нажатия кнопки "назад"
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Если игра окончена, возвращаемся в главное меню
        if (game.isGameOver()) {
            super.onBackPressed()
            return
        }
        
        // Если меню паузы видимо, возвращаемся в главное меню
        if (pauseMenuLayout.visibility == View.VISIBLE) {
            game.checkAndUpdateHighScore()
            showNameDialogOnGameOver {
                super.onBackPressed()
            }
            return
        }
        
        // Иначе показываем меню паузы
        isPausedManually = true
        wasSystemPaused = false
        forcePause()
    }

    private fun forcePause() {
        pauseMenuLayout.visibility = View.VISIBLE
        try {
            game.pauseGame()
        } catch (e: Exception) {
            Log.e("MainActivity", "Ошибка при постановке игры на паузу", e)
        }
    }
    
    private fun forceResume() {
        pauseMenuLayout.visibility = View.GONE
        try {
            // Переинициализируем звуки при возобновлении игры
            soundManager.release()
            soundManager = SoundManager(this)
            
            // Задержка перед возобновлением игры для загрузки звуков
            Handler(Looper.getMainLooper()).postDelayed({
                game.resumeGame()
            }, 300)
        } catch (e: Exception) {
            Log.e("MainActivity", "Ошибка при возобновлении игры", e)
        }
    }

    override fun onPopupMessage(text: String) {
        runOnUiThread {
            if (::popupMessage.isInitialized) {
                popupMessage.show(text)
            }
        }
    }

    // Метод для обновления счета, вызывается из TetrisGame
    override fun onScoreUpdated(score: Int) {
        // Проверяем, достигли ли мы нового порога в 1000 очков
        val currentThreshold = score / 1000
        if (currentThreshold > lastBonusThreshold) {
            lastBonusThreshold = currentThreshold
            // Показываем и анимируем кнопку BONUS
            showAndAnimateBonusButton()
        }
    }
    
    // Показываем и запускаем анимацию кнопки BONUS
    private fun showAndAnimateBonusButton() {
        bonusButton.visibility = View.VISIBLE
        startBonusButtonBlinking()
    }
    
    // Запускаем мерцание кнопки BONUS
    private fun startBonusButtonBlinking() {
        // Останавливаем предыдущую анимацию, если она была
        stopBonusButtonBlinking()
        
        // Счетчик миганий
        val maxBlinks = 3
        var blinkCount = 0
        
        // Создаем новый Runnable для мерцания
        bonusBlinkRunnable = object : Runnable {
            var isVisible = true
            
            override fun run() {
                isVisible = !isVisible
                bonusButton.visibility = if (isVisible) View.VISIBLE else View.INVISIBLE
                
                // Увеличиваем счетчик, когда кнопка снова становится видимой
                if (isVisible) {
                    blinkCount++
                }
                
                // Если не достигли максимального количества миганий, продолжаем
                if (blinkCount < maxBlinks) {
                    handler.postDelayed(this, 500) // Мерцание каждые 500 мс
                } else {
                    // После достижения максимального количества миганий оставляем кнопку видимой
                    bonusButton.visibility = View.VISIBLE
                }
            }
        }
        
        // Запускаем анимацию и делаем кнопку видимой
        bonusButton.visibility = View.VISIBLE
        handler.post(bonusBlinkRunnable!!)
    }
    
    // Останавливаем мерцание кнопки BONUS
    private fun stopBonusButtonBlinking() {
        bonusBlinkRunnable?.let {
            handler.removeCallbacks(it)
            bonusBlinkRunnable = null
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Останавливаем все анимации
        stopBonusButtonBlinking()
        // ... existing code ...
    }
}

interface GameEventListener {
    fun onPopupMessage(text: String)
    fun onScoreUpdated(score: Int)
} 