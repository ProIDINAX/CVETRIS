package com.example.myappy

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.MediaPlayer // РАСКОММЕНТИРОВАНО
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import com.example.myappy.SoundManager
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.content.ContextCompat
import android.graphics.Typeface
import kotlin.random.Random

/**
 * Класс для реализации бонусного режима в игре
 */
class BonusGameMode(
    private val context: Context,
    private val surfaceView: SurfaceView,
    private val gameGrid: Array<Array<Int?>>,
    private val gridWidth: Int,
    private val gridHeight: Int,
    private var gridOffsetX: Double,
    private var gridOffsetY: Double,
    private var blockSize: Double
) {
    companion object {
        private const val TAG = "BonusGameMode"
    }
    
    // Типы бонусов
    enum class BonusType {
        SPEED,      // Быстрая стрельба и движение
        CLEAR,      // Очистка большей области при попадании
        SCORE       // Увеличенные очки за попадание
    }
    
    // Состояние бонусного режима
    enum class State {
        INACTIVE,           // Бонусный режим неактивен
        ANIMATING_IN,       // Анимация входа - поворот экрана
        SHIP_APPEARING,     // Анимация появления корабля
        ACTIVE,             // Бонусный режим активен - можно стрелять
        SHIP_DISAPPEARING,  // Анимация исчезновения корабля
        ANIMATING_OUT       // Анимация выхода - поворот экрана назад
    }
    
    var state = State.INACTIVE
    private var currentBonusType = BonusType.SPEED // Текущий тип бонуса
    private var bonusMultiplier = 1.0f // Множитель эффектов бонуса
    private var rotationAngle = 0f
    private var targetRotationAngle = 180f
    private var shipX = 0f
    private var shipY = 0f
    private var targetShipY = 0f  // Целевая позиция для корабля
    private var remainingTime = 10000 // 10 секунд в миллисекундах
    private var lastUpdateTime = 0L
    private var lastPositionUpdateTime = 0L // Время последнего обновления позиции корабля
    private val bullets = mutableListOf<Bullet>()
    private val clearedBlocks = mutableSetOf<Pair<Int, Int>>() // Координаты очищенных блоков
    private var canShoot = false  // Флаг разрешения стрельбы
    private var isTouching = false // Флаг касания экрана для управления стрельбой
    private val soundManager = SoundManager(context) // Менеджер звуков
    private var bonusMediaPlayer: MediaPlayer? = null // РАСКОММЕНТИРОВАНО // MediaPlayer для фоновой музыки
    private var isPaused = false
    
    // Настройки анимации
    private val ROTATION_SPEED = 6f            // Градусов в кадр (ускорено)
    private val SHIP_SPEED = 50f              // Пикселей в кадр для движения (было 3f)
    private val SHIP_APPEAR_SPEED = 18f         // Пикселей в кадр для появления корабля (было 12f)
    private var BULLET_SPEED = 80f             // Пикселей в кадр
    // Авто-стрельба
    private var lastShotTime = 0L
    private var SHOT_INTERVAL = 100L          // Интервал между выстрелами (мс)
    
    // Цвета и кисти
    private val shipPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    
    private val bulletPaint = Paint().apply {
        color = Color.RED
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    
    private val timerPaint = Paint().apply {
        color = Color.YELLOW
        textSize = 60f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setShadowLayer(5f, 2f, 2f, Color.BLACK) // Тень для лучшей видимости
    }
    
    // Переменные для контроля прозрачности сетки и фона стакана
    private var gridAlpha = 255 // Прозрачность сетки (255 = полностью видима)
    private var backgroundAlpha = 0 // Прозрачность фона стакана (0 = прозрачный)
    private val ALPHA_CHANGE_SPEED = 15 // Скорость изменения альфа канала за кадр
    
    // Цвет фона стакана во время бонусного режима
    private val backgroundPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
        alpha = backgroundAlpha
    }
    
    // Загружаем VectorDrawable корабля из res/drawable/ship.xml
    private val shipDrawable by lazy {
        ContextCompat.getDrawable(context, R.drawable.ship)!!
    }
    
    // Объектный пул для многократного переиспользования объектов Paint
    private val outlinePaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }

    private val trailPaint = Paint().apply {
        color = Color.rgb(255, 200, 200)
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    // Объектный пул для частиц взрыва
    private val particlePool = mutableListOf<ExplosionParticle>()
    private val MAX_PARTICLES = 50 // Ограничиваем максимальное количество активных частиц
    
    // Объектный пул для частиц струй
    private val jetParticlePool = mutableListOf<JetParticle>()
    private val MAX_JET_PARTICLES = 80 // Ограничиваем максимальное количество частиц струй
    
    // Добавляем переменные для SPEED бонуса
    private var clearedBlocksCount = 0
    private var speedReductionFactor = 0f
    
    // Класс для представления пуль
    private inner class Bullet(var x: Float, var y: Float) {
        val size = 15f  // Увеличен размер пули для лучшей видимости
        
        fun update(): Boolean {
            // В перевернутом мире пули должны лететь вниз
            y += BULLET_SPEED
            
            // Проверяем столкновение с блоками
            val gridX = ((x - gridOffsetX) / blockSize).toInt()
            val gridY = ((y - gridOffsetY) / blockSize).toInt()
            
            if (gridY >= 0 && gridY < gridHeight && gridX >= 0 && gridX < gridWidth) {
                if (gameGrid[gridY][gridX] != null) {
                    // Помечаем блок как очищенный
                    clearedBlocks.add(Pair(gridX, gridY))
                    
                    // Удаляем блок сразу при попадании
                    gameGrid[gridY][gridX] = null
                    
                    // Уменьшаем количество логов
                    // android.util.Log.d(TAG, "Попадание пули в блок: x=$gridX, y=$gridY, блок удалён")
                    
                    // Воспроизводим звук попадания
                    soundManager.playSound(SoundManager.BOOM)
                    
                    // Добавляем анимацию исчезновения блока
                    createBlockExplosion(gridX, gridY)
                    
                    return false // Удаляем пулю
                }
            }
            
            // Удаляем пулю, если она вышла за пределы экрана
            return y < surfaceView.height
        }
        
        fun draw(canvas: Canvas) {
            // Рисуем пулю как яркий красный круг с обводкой для лучшей видимости
            canvas.drawCircle(x, y, size, bulletPaint)
            canvas.drawCircle(x, y, size, outlinePaint)
            
            // Добавляем "трейл" (след) для пули
            // Рисуем несколько кругов позади пули с уменьшающимся размером и прозрачностью
            for (i in 1..3) {
                trailPaint.alpha = 150 - i * 40
                canvas.drawCircle(x, y - i * 8, size - i * 2, trailPaint)
            }
        }
    }
    
    // Класс для частиц эффекта взрыва блоков
    private inner class ExplosionParticle {
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var size: Float = 0f
        var color: Int = 0
        var lifespan: Int = 0
        var alpha: Int = 255
        private val paint = Paint()
        
        fun init(x: Float, y: Float, vx: Float, vy: Float, size: Float, color: Int, lifespan: Int) {
            this.x = x
            this.y = y
            this.vx = vx
            this.vy = vy
            this.size = size
            this.color = color
            this.lifespan = lifespan
            this.alpha = 255
        }
        
        fun update(): Boolean {
            x += vx
            y += vy
            vy += 0.5f // Гравитация
            size *= 0.95f // Уменьшение размера
            lifespan--
            alpha = (255 * lifespan / 20).coerceIn(0, 255) // Постепенное исчезновение
            
            return lifespan > 0
        }
        
        fun draw(canvas: Canvas) {
            paint.color = color
            paint.alpha = alpha
            canvas.drawCircle(x, y, size, paint)
        }
    }
    
    // Класс для частиц реактивных струй
    private inner class JetParticle {
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var size: Float = 0f
        var lifespan: Int = 0
        var alpha: Int = 180 // Больше прозрачности
        private val paint = Paint()
        private var maxLifespan: Int = 0
        
        fun init(x: Float, y: Float, vx: Float, vy: Float, size: Float, lifespan: Int) {
            this.x = x
            this.y = y
            this.vx = vx
            this.vy = vy
            this.size = size * 0.8f // чуть меньше размер
            this.lifespan = lifespan
            this.maxLifespan = lifespan
            this.alpha = 180
        }
        
        fun update(): Boolean {
            x += vx
            y += vy
            size *= 0.92f // Быстрое уменьшение размера
            lifespan--
            alpha = ((180 * lifespan) / maxLifespan.coerceAtLeast(1)).coerceIn(0, 180)
            return lifespan > 0
        }
        
        fun draw(canvas: Canvas) {
            // Градиент от жёлтого к оранжевому
            val t = 1f - (lifespan / (maxLifespan.coerceAtLeast(1)).toFloat())
            val r = 255
            val g = (255 * (1 - t) + 120 * t).toInt()
            val b = (80 * (1 - t) + 0 * t).toInt()
            paint.color = Color.rgb(r, g, b)
            paint.alpha = alpha
            canvas.drawCircle(x, y, size, paint)
        }
    }

    // Список активных частиц взрыва
    private val explosionParticles = mutableListOf<ExplosionParticle>()
    
    // Список активных частиц реактивных струй
    private val jetParticles = mutableListOf<JetParticle>()
    
    // Добавляем переменные для хранения callback-функций
    private var completionCallback: ((Set<Pair<Int, Int>>) -> Unit)? = null
    private var shapeClearCallback: (() -> Unit)? = null
    
    // После объявления классов Bullet и ExplosionParticle добавляем класс Star
    private inner class Star(
        var x: Float,
        var y: Float,
        var size: Float,
        var speed: Float,
        var alpha: Int
    ) {
        // Обновляет позицию звезды
        fun update(): Boolean {
            // Звезды движутся вверх (на перевернутом экране это выглядит как движение от корабля)
            y -= speed
            
            // Если звезда вышла за верхний край экрана, возвращаем ее в нижнюю часть
            if (y < 0) {
                y = surfaceView.height + 10f
                x = Random.nextFloat() * surfaceView.width
                return true
            }
            return true
        }
        
        // Рисует звезду
        fun draw(canvas: Canvas) {
            val starPaint = Paint().apply {
                color = Color.WHITE
                alpha = this@Star.alpha
                isAntiAlias = true
            }
            canvas.drawCircle(x, y, size, starPaint)
        }
    }

    // Добавляем список для хранения звезд
    private val stars = mutableListOf<Star>()
    private val STAR_COUNT = 30 // Количество звезд
    private var previousBonusType: BonusType? = null
    init {
        // Предварительно создаем небольшой пул частиц, чтобы избежать 
        // создания объектов во время игры
        for (i in 0 until 20) {
            particlePool.add(ExplosionParticle())
        }
        
        // Предварительно создаем пул частиц струй
        for (i in 0 until 15) {
            jetParticlePool.add(JetParticle())
        }
        
        // Инициализируем lastShotTime при создании класса
        lastShotTime = System.currentTimeMillis()
        
        // Инициализируем звезды
        initStars()
    }
    
    // Метод для инициализации звезд
    private fun initStars() {
        stars.clear()
        for (i in 0 until STAR_COUNT) {
            stars.add(
                Star(
                    Random.nextFloat() * surfaceView.width,
                    Random.nextFloat() * surfaceView.height,
                    Random.nextFloat() * 3f + 1f, // Размер звезды
                    15f + Random.nextFloat() * 30f, // Скорость звезды
                    Random.nextInt(150, 256) // Яркость звезды
                )
            )
        }
    }
    
    /**
     * Создаёт эффект взрыва блока
     */
    private fun createBlockExplosion(gridX: Int, gridY: Int) {
        val blockCenterX = (gridOffsetX + gridX * blockSize + blockSize / 2).toFloat()
        val blockCenterY = (gridOffsetY + gridY * blockSize + blockSize / 2).toFloat()
        
        // Увеличиваем счетчик выбитых блоков для SPEED бонуса
        if (currentBonusType == BonusType.SPEED) {
            clearedBlocksCount++
            // Каждые 5 блоков уменьшают скорость на 5% (0.05)
            speedReductionFactor = (clearedBlocksCount / 5) * 0.05f
            speedReductionFactor = speedReductionFactor.coerceAtMost(0.5f) // Максимум 50% замедления
        }
        
        // Количество частиц зависит от типа бонуса
        val numParticles = when (currentBonusType) {
            BonusType.SPEED -> 12 // Увеличиваем количество частиц для эффектности
            BonusType.CLEAR -> 20 // Больше частиц для эффекта очистки
            BonusType.SCORE -> 15 // Средне для эффекта очков
        }
        
        for (i in 0 until numParticles) {
            val particle = particlePool.removeLastOrNull() ?: ExplosionParticle()
            val angle = Random.nextFloat() * 360f
            
            // Скорость частиц зависит от типа бонуса
            val baseSpeed = when (currentBonusType) {
                BonusType.SPEED -> Random.nextFloat() * 8f + 4f
                BonusType.CLEAR -> Random.nextFloat() * 6f + 3f
                BonusType.SCORE -> Random.nextFloat() * 4f + 2f
            }
            
            val vx = cos(Math.toRadians(angle.toDouble())).toFloat() * baseSpeed
            val vy = sin(Math.toRadians(angle.toDouble())).toFloat() * baseSpeed
            
            // Размер частиц зависит от типа бонуса
            val size = when (currentBonusType) {
                BonusType.CLEAR -> Random.nextFloat() * 15f + 8f
                BonusType.SCORE -> Random.nextFloat() * 12f + 6f
                BonusType.SPEED -> Random.nextFloat() * 8f + 4f
            }
            
            // Цвет частиц зависит от типа бонуса
            val color = when (currentBonusType) {
                BonusType.SPEED -> Color.CYAN
                BonusType.CLEAR -> Color.GREEN
                BonusType.SCORE -> Color.YELLOW
            }
            
            // Время жизни частиц зависит от типа бонуса
            val lifespan = when (currentBonusType) {
                BonusType.SPEED -> 15
                BonusType.CLEAR -> 25
                BonusType.SCORE -> 20
            }
            
            particle.init(blockCenterX, blockCenterY, vx, vy, size, color, lifespan)
            
            // Проверяем, не превышен ли лимит активных частиц
            if (explosionParticles.size < MAX_PARTICLES) {
                explosionParticles.add(particle)
            }
        }
    }
    
    /**
    * Выбирает случайный тип бонуса, не повторяя предыдущий
     */
    private fun selectRandomBonusType(): BonusType {
        val allTypes = BonusType.values().toList()
        val filtered = previousBonusType?.let { allTypes.filter { it != previousBonusType } } ?: allTypes
        val selected = filtered[Random.nextInt(filtered.size)]
        previousBonusType = selected
        return selected
    }
    
    /**
     * Настраивает параметры в зависимости от типа бонуса
     */
    private fun setupBonusParameters() {
        // Сбрасываем счетчики при начале нового бонуса
        clearedBlocksCount = 0
        speedReductionFactor = 0f

        when (currentBonusType) {
            BonusType.SPEED -> {
                BULLET_SPEED = 80f
                SHOT_INTERVAL = 100L
                bonusMultiplier = 1.0f
            }
            BonusType.CLEAR -> {
                BULLET_SPEED = 80f
                SHOT_INTERVAL = 200L
                bonusMultiplier = 2.0f // Увеличенная область очистки
            }
            BonusType.SCORE -> {
                BULLET_SPEED = 80f
                SHOT_INTERVAL = 150L
                bonusMultiplier = 3.0f // Утроенные очки
            }
        }
    }

    /**
     * Возвращает цвет для текущего типа бонуса
     */
    private fun getCurrentBonusColor(): Int {
        return when (currentBonusType) {
            BonusType.SPEED -> Color.CYAN
            BonusType.CLEAR -> Color.GREEN
            BonusType.SCORE -> Color.YELLOW
        }
    }

    /**
     * Возвращает текст для отображения типа бонуса
     */
    fun getBonusTypeText(): String {
        return when (currentBonusType) {
            BonusType.SPEED -> {
                if (clearedBlocksCount > 0) {
                    val reduction = (speedReductionFactor * 100).toInt()
                    "SPEED BONUS!\nSLOW DOWN ${reduction}%"
                } else {
                    "SPEED BONUS!\nSHOOT TO SLOW GAME!"
                }
            }
            BonusType.CLEAR -> "CLEAR BONUS!"
            BonusType.SCORE -> "SCORE BONUS!"
        }
    }

    /**
     * Активирует бонусный режим
     * @param onComplete - коллбэк, вызываемый при завершении бонусного режима
     */
    fun activate(onComplete: (Set<Pair<Int, Int>>) -> Unit, clearCurrentShape: () -> Unit) {
        // Останавливаем и освобождаем предыдущий MediaPlayer, если он был
        stopAndReleaseMusic()

        // Выбираем случайный тип бонуса
        currentBonusType = selectRandomBonusType()
        
        // Настраиваем параметры в зависимости от типа бонуса
        setupBonusParameters()

        // Удаляем активную фигуру перед активацией бонусного режима
        clearCurrentShape()
        
        // Воспроизводим звук начала бонусного режима сразу
        soundManager.playSound(SoundManager.BONUS_ON)
        
        // Инициализируем звезды для нового сеанса
        initStars()
        
        // Сбрасываем переменные для эффектов затемнения сетки и фона
        gridAlpha = 255
        backgroundAlpha = 0
        backgroundPaint.alpha = backgroundAlpha
        
        state = State.ANIMATING_IN
        rotationAngle = 0f
        lastUpdateTime = System.currentTimeMillis()
        lastShotTime = System.currentTimeMillis()
        canShoot = false
        isTouching = false
        remainingTime = 10000 // 10 секунд
        bullets.clear()
        
        // Скрываем корабль во время анимации поворота
        shipX = -1000f
        shipY = -1000f
        
        // Очищаем все активные частицы и возвращаем их в пул
        particlePool.addAll(explosionParticles)
        explosionParticles.clear()
        
        // Очищаем все активные частицы струй и возвращаем их в пул
        jetParticlePool.addAll(jetParticles)
        jetParticles.clear()
        
        // Обновляем цвета в зависимости от типа бонуса
        shipPaint.color = getCurrentBonusColor()
        bulletPaint.color = getCurrentBonusColor()
        
        completionCallback = onComplete
        shapeClearCallback = clearCurrentShape
    }
    
    /**
     * Обновляет состояние бонусного режима
     */
    fun update() {
        if (state == State.INACTIVE || isPaused) return
        
        val currentTime = System.currentTimeMillis()
        val deltaTime = currentTime - lastUpdateTime
        lastUpdateTime = currentTime
        
        // Обновляем звезды всегда, когда режим активен
        if (state != State.INACTIVE) {
            for (star in stars) {
                star.update()
            }
        }
        
        // Обновление прозрачности сетки и фона стакана в зависимости от стадии бонусного режима
        when (state) {
            State.ANIMATING_IN, State.SHIP_APPEARING -> {
                // Плавное скрытие сетки
                if (gridAlpha > 0) {
                    gridAlpha = (gridAlpha - ALPHA_CHANGE_SPEED).coerceAtLeast(0)
                }
                // Плавное затемнение фона стакана
                if (backgroundAlpha < 255) {
                    backgroundAlpha = (backgroundAlpha + ALPHA_CHANGE_SPEED).coerceAtMost(255)
                    backgroundPaint.alpha = backgroundAlpha
                }
            }
            State.SHIP_DISAPPEARING, State.ANIMATING_OUT -> {
                // Плавное восстановление сетки
                if (gridAlpha < 255) {
                    gridAlpha = (gridAlpha + ALPHA_CHANGE_SPEED).coerceAtMost(255)
                }
                // Плавное восстановление прозрачности фона стакана
                if (backgroundAlpha > 0) {
                    backgroundAlpha = (backgroundAlpha - ALPHA_CHANGE_SPEED).coerceAtLeast(0)
                    backgroundPaint.alpha = backgroundAlpha
                }
            }
            else -> {} // Для других состояний оставляем текущие значения
        }
        
        when (state) {
            State.ANIMATING_IN -> {
                // Анимируем поворот экрана
                if (rotationAngle < targetRotationAngle) {
                    rotationAngle += ROTATION_SPEED
                    if (rotationAngle >= targetRotationAngle) {
                        rotationAngle = targetRotationAngle
                        state = State.SHIP_APPEARING
                        
                        // Центрируем корабль по горизонтали по пикселям экрана, а не по сетке
                        shipX = surfaceView.width / 2f
                        shipY = -50f // Начинаем за пределами экрана сверху
                        
                        // На перевернутом экране "выше" означает большее значение Y
                        // Увеличиваем позицию Y до 450f
                        targetShipY = 450f
                        
                        android.util.Log.d(TAG, "Экран перевернут, корабль появится на позиции X: $shipX, Y: $targetShipY")
                    }
                }
            }
            State.SHIP_APPEARING -> {
                // В перевернутом мире корабль должен двигаться вниз от верхнего края
                if (shipY < targetShipY) {
                    shipY += SHIP_APPEAR_SPEED
                    if (shipY >= targetShipY) {
                        shipY = targetShipY
                        state = State.ACTIVE
                        canShoot = true // Теперь можно стрелять
                        lastShotTime = currentTime // Сбрасываем таймер стрельбы при активации
                        android.util.Log.d(TAG, "Корабль появился, разрешение стрелять установлено")
                        // Запускаем фоновую музыку
                        // РАСКОММЕНТИРОВАНО
                        try {
                            bonusMediaPlayer = MediaPlayer.create(context, R.raw.bonus_music)
                            bonusMediaPlayer?.isLooping = true
                            bonusMediaPlayer?.start()
                        } catch (e: Exception) {
                            android.util.Log.e(TAG, "Ошибка запуска фоновой музыки бонуса", e)
                            bonusMediaPlayer = null // Сбрасываем, если ошибка
                        }
                    }
                }
            }
            State.ACTIVE -> {
                // Обновляем таймер
                remainingTime -= deltaTime.toInt()
                
                // Когда таймер достигает 0, переходим к исчезновению корабля
                if (remainingTime <= 0) {
                    remainingTime = 0
                    state = State.SHIP_DISAPPEARING
                    stopAndReleaseMusic() // РАСКОММЕНТИРОВАНО // Останавливаем музыку
                    android.util.Log.d(TAG, "Время вышло! Корабль начинает исчезать")
                    // Удаляем звук отсюда, чтобы воспроизвести его при начале обратного поворота
                }
                
                // Автоматическая стрельба только при касании экрана
                if (isTouching && currentTime - lastShotTime >= SHOT_INTERVAL) {
                    // Убираем двойную проверку интервала - здесь просто вызываем shoot()
                    bullets.add(Bullet(shipX, shipY + 20f))
                    lastShotTime = currentTime
                    soundManager.playSound(SoundManager.SHOT)
                    
                    android.util.Log.d(TAG, "Произведен выстрел! Всего пуль: ${bullets.size}")
                }
                
                // Обновляем пули
                val oldSize = bullets.size
                bullets.removeAll { !it.update() }
                
                // Уменьшаем логирование
                // if (oldSize != bullets.size) {
                //     android.util.Log.d(TAG, "Пули обновлены: было $oldSize, стало ${bullets.size}")
                // }
                
                // Обновляем частицы взрыва и возвращаем неактивные в пул
                val iterator = explosionParticles.iterator()
                while (iterator.hasNext()) {
                    val particle = iterator.next()
                    if (!particle.update()) {
                        iterator.remove()
                        particlePool.add(particle) // Возвращаем в пул
                    }
                }
                
                // Обновляем частицы реактивных струй и возвращаем неактивные в пул
                val jetIterator = jetParticles.iterator()
                while (jetIterator.hasNext()) {
                    val jetParticle = jetIterator.next()
                    if (!jetParticle.update()) {
                        jetIterator.remove()
                        jetParticlePool.add(jetParticle) // Возвращаем в пул
                    }
                }
            }
            State.SHIP_DISAPPEARING -> {
                // Анимируем исчезновение корабля за верхнюю границу экрана
                // В перевернутом мире "выше" означает большее значение Y
                if (shipY < surfaceView.height + 500f) { // Гарантированно улетит за пределы экрана
                    shipY += SHIP_SPEED // Двигаем корабль вниз (в перевернутом мире это уход вверх)
                    if (shipY >= surfaceView.height + 500f) {
                        shipY = surfaceView.height + 500f
                        state = State.ANIMATING_OUT
                        // Воспроизводим звук конца бонусного режима здесь, когда начинается обратный поворот
                        soundManager.playSound(SoundManager.BONUS_OFF)
                        stopAndReleaseMusic() // РАСКОММЕНТИРОВАНО // Дополнительная проверка остановки музыки
                        android.util.Log.d(TAG, "Корабль исчез, начинается обратный поворот экрана")
                    }
                }
            }
            State.ANIMATING_OUT -> {
                // Анимируем поворот экрана обратно
                if (rotationAngle > 0f) {
                    rotationAngle -= ROTATION_SPEED
                    if (rotationAngle <= 0f) {
                        rotationAngle = 0f
                        state = State.INACTIVE
                        completionCallback?.invoke(clearedBlocks.toSet()) // Возвращаем копию множества
                        clearedBlocks.clear() // Очищаем для следующего раза
                        stopAndReleaseMusic() // РАСКОММЕНТИРОВАНО // Окончательная остановка музыки
                        android.util.Log.d(TAG, "Бонусный режим завершен, экран повернут обратно")
                    }
                }
                
                // Продолжаем обновлять частицы взрыва
                val iterator = explosionParticles.iterator()
                while (iterator.hasNext()) {
                    val particle = iterator.next()
                    if (!particle.update()) {
                        iterator.remove()
                        particlePool.add(particle) // Возвращаем в пул
                    }
                }
                
                // Продолжаем обновлять частицы реактивных струй
                val jetIterator = jetParticles.iterator()
                while (jetIterator.hasNext()) {
                    val jetParticle = jetIterator.next()
                    if (!jetParticle.update()) {
                        jetIterator.remove()
                        jetParticlePool.add(jetParticle) // Возвращаем в пул
                    }
                }
                // Очищаем струи, когда корабль полностью исчез
                if (rotationAngle <= 0f) {
                    jetParticlePool.addAll(jetParticles)
                    jetParticles.clear()
                }
            }
            State.INACTIVE -> {
                jetParticlePool.addAll(jetParticles)
                jetParticles.clear()
            }
            else -> {}
        }
    }
    
    /**
     * Рисует бонусный режим
     */
    fun draw(canvas: Canvas) {
        if (state == State.INACTIVE) return
        
        // Рисуем только корабль и элементы бонусного режима (без поворота)
        // Основной поворот всего экрана выполняется в TetrisGame
        
        // Рисуем звезды первыми, чтобы они были на заднем плане
        if (state != State.INACTIVE && state != State.ANIMATING_OUT) {
            for (star in stars) {
                star.draw(canvas)
            }
        }
        
        // Рисуем частицы взрыва
        val particleCount = explosionParticles.size
        for (i in 0 until particleCount) {
            explosionParticles[i].draw(canvas)
        }
        
        // Рисуем частицы реактивных струй ВСЕГДА, если корабль хоть как-то виден
        if (state == State.SHIP_APPEARING || state == State.ACTIVE || state == State.SHIP_DISAPPEARING) {
            val jetParticleCount = jetParticles.size
            for (i in 0 until jetParticleCount) {
                jetParticles[i].draw(canvas)
            }
        }
        
        // Рисуем корабль только в состояниях SHIP_APPEARING и ACTIVE и SHIP_DISAPPEARING
        if (state == State.SHIP_APPEARING || state == State.ACTIVE || state == State.SHIP_DISAPPEARING) {
            drawShip(canvas)
        }
        
        // Рисуем пули только в активном состоянии и при появлении корабля
        if ((state == State.ACTIVE || state == State.SHIP_APPEARING) && bullets.isNotEmpty()) {
            val bulletCount = bullets.size
            for (i in 0 until bulletCount) {
                bullets[i].draw(canvas)
            }
        }
        
        // Рисуем таймер только когда корабль полностью появился и режим активен
        if (state == State.ACTIVE) {
            // Показываем оставшиеся секунды (без +1, чтобы было видно 0)
            val secondsLeft = remainingTime / 1000
            val pivotX = surfaceView.width / 2f
            
            // Перевернутый таймер для соответствия повороту игрового поля
            canvas.save()
            // Перемещаем canvas в точку, где будем рисовать текст
            canvas.translate(pivotX, 150f)
            // Поворачиваем на 180 градусов вокруг этой точки
            canvas.rotate(180f)
            
            // Увеличиваем размер и делаем более заметным таймер
            timerPaint.textSize = 60f
            timerPaint.color = Color.rgb(255, 255, 0) // Яркий желтый цвет
            
            // Цвет таймера меняется на красный в последние 5 секунд
            if (secondsLeft <= 5) {
                timerPaint.color = Color.rgb(255, 0, 0) // Красный цвет
                // Мигание в последние секунды
                if (secondsLeft <= 3 && (System.currentTimeMillis() / 300) % 2 == 0L) {
                    timerPaint.color = Color.rgb(255, 255, 0) // Мигание желтым
                }
            }
            
            timerPaint.setShadowLayer(5f, 2f, 2f, Color.BLACK) // Добавляем тень для лучшей видимости
            
            // Рисуем текст в повернутом canvas (0,0 теперь - это позиция pivotX,150f)
            canvas.drawText("$secondsLeft", 0f, 0f, timerPaint)
            canvas.restore()
            
            // Отладочный лог для проверки отрисовки таймера
            if (secondsLeft % 5 == 0 || secondsLeft <= 3) { // Логируем каждые 5 секунд и последние 3 секунды
                android.util.Log.d(TAG, "Отрисовка таймера: $secondsLeft секунд осталось")
            }
        }
    }
    
    /**
     * Рисует корабль
     */
    private fun drawShip(canvas: Canvas) {
        // Сохраняем положение корабля
        val shipCenterX = shipX
        val shipCenterY = shipY
        val w = shipDrawable.intrinsicWidth / 2f
        val h = shipDrawable.intrinsicHeight / 2f
        val scale = 0.5f

        // Рисуем корабль
        canvas.save()
        canvas.translate(shipCenterX, shipCenterY)
        canvas.rotate(180f)
        canvas.scale(scale, scale)
        shipDrawable.setBounds(-w.toInt(), -h.toInt(), w.toInt(), h.toInt())
        shipDrawable.draw(canvas)
        canvas.restore()

        // Создаём реактивные струи из двигателей (глобальные координаты)
        if (state == State.ACTIVE || state == State.SHIP_APPEARING || state == State.SHIP_DISAPPEARING) {
            createJetStreams(shipCenterX, shipCenterY)
        }
    }

    /**
     * Создаёт реактивные струи из двигателей корабля (глобальные координаты)
     */
    private fun createJetStreams(centerX: Float, centerY: Float) {
        val scale = 0.5f
        val w = shipDrawable.intrinsicWidth * scale
        val h = shipDrawable.intrinsicHeight * scale
        // Центральный двигатель — чуть ниже корпуса
        val engineX = centerX
        val engineY = centerY - h * 0.45f + 18f

        val particlesPerEngine = when (state) {
            State.SHIP_APPEARING, State.SHIP_DISAPPEARING -> 12
            State.ACTIVE -> 4
            else -> 0
        }
        val lifespan = when (state) {
            State.SHIP_APPEARING, State.SHIP_DISAPPEARING -> 24
            State.ACTIVE -> 14
            else -> 0
        }
        val minVy = -16f
        val maxVy = -8f

        if (jetParticles.size < MAX_JET_PARTICLES - particlesPerEngine) {
            for (i in 0 until particlesPerEngine) {
                val particle = jetParticlePool.removeLastOrNull() ?: JetParticle()
                val offsetX = Random.nextFloat() * 6f - 3f // Уже
                val offsetY = Random.nextFloat() * 4f
                val vy = minVy + Random.nextFloat() * (maxVy - minVy)
                particle.init(
                    engineX + offsetX,
                    engineY + offsetY,
                    Random.nextFloat() * 1.2f - 0.6f, // чуть меньше разброс по X-скорости
                    vy,
                    Random.nextFloat() * 18f + 18f,
                    lifespan
                )
                jetParticles.add(particle)
            }
        }
    }

    // Вспомогательный data class для распаковки кортежа
    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    
    /**
     * Перемещает корабль влево (пиксели)
     */
    fun moveShipRight() {
        // Запрещаем управление кораблем в состояниях, кроме ACTIVE
        if (state != State.ACTIVE) return

        // Пиксельное смещение корабля влево
        shipX += SHIP_SPEED

        // Ограничиваем движение по всему полю сетки
        val halfW = shipDrawable.intrinsicWidth * 1f/3f / 2f
        val minX = (gridOffsetX + halfW).toFloat()
        val maxX = (gridOffsetX + gridWidth * blockSize - halfW).toFloat()
        shipX = shipX.coerceIn(minX, maxX)

        android.util.Log.d(TAG, "Корабль влево на ${SHIP_SPEED} пикселей, позиция X: $shipX")
    }
    
    /**
     * Перемещает корабль вправо (пиксели)
     */
    fun moveShipLeft() {
        // Запрещаем управление кораблем в состояниях, кроме ACTIVE
        if (state != State.ACTIVE) return

        // Пиксельное смещение корабля вправо
        shipX -= SHIP_SPEED

        // Ограничиваем движение по всему полю сетки
        val halfW = shipDrawable.intrinsicWidth * 1f/3f / 2f
        val minX = (gridOffsetX + halfW).toFloat()
        val maxX = (gridOffsetX + gridWidth * blockSize - halfW).toFloat()
        shipX = shipX.coerceIn(minX, maxX)

        android.util.Log.d(TAG, "Корабль влево на ${SHIP_SPEED} пикселей, позиция X: $shipX")
    }
    
    /**
     * Перемещает корабль вверх (пиксели)
     */
    fun moveShipUp() {
        // Запрещаем управление кораблем в состояниях, кроме ACTIVE
        if (state != State.ACTIVE) return

        // Пиксельное смещение корабля вверх
        shipY -= SHIP_SPEED

        // Ограничиваем движение по всему полю сетки
        val halfH = shipDrawable.intrinsicHeight * 1f/3f / 2f
        val minY = (gridOffsetY + halfH).toFloat()
        val maxY = (gridOffsetY + gridHeight * blockSize - halfH).toFloat()
        shipY = shipY.coerceIn(minY, maxY)

        android.util.Log.d(TAG, "Корабль вверх на ${SHIP_SPEED} пикселей, позиция Y: $shipY")
    }
    
    /**
     * Перемещает корабль вниз (пиксели)
     */
    fun moveShipDown() {
        // Запрещаем управление кораблем в состояниях, кроме ACTIVE
        if (state != State.ACTIVE) return

        // Пиксельное смещение корабля вниз
        shipY += SHIP_SPEED

        // Ограничиваем движение по всему полю сетки
        val halfH = shipDrawable.intrinsicHeight * 1f/3f / 2f
        val minY = (gridOffsetY + halfH).toFloat()
        val maxY = (gridOffsetY + gridHeight * blockSize - halfH).toFloat()
        shipY = shipY.coerceIn(minY, maxY)

        android.util.Log.d(TAG, "Корабль вниз на ${SHIP_SPEED} пикселей, позиция Y: $shipY")
    }
    
    /**
     * Стреляет из корабля
     */
    fun shoot() {
        // Этот метод теперь используется только для ручной стрельбы (не автоматической)
        // Разрешаем стрельбу только в ACTIVE состоянии
        if (state == State.ACTIVE && canShoot) {
            // Проверяем, прошло ли достаточно времени с последнего выстрела
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastShotTime >= SHOT_INTERVAL) {
                // В перевернутом мире пули должны вылетать из нижней части корабля
                bullets.add(Bullet(shipX, shipY + 20f))
                lastShotTime = currentTime
                
                // Воспроизводим звук выстрела
                soundManager.playSound(SoundManager.SHOT)
                
                android.util.Log.d(TAG, "Ручной выстрел произведен!")
            }
        }
    }
    
    /**
     * Проверяет, заполнен ли стакан на 80% и набрано ли достаточно очков
     */
    fun shouldActivate(score: Int): Boolean {
        if (state != State.INACTIVE || score < 1000) return false
        
        // Считаем заполненность стакана
        var filledCells = 0
        var totalCells = 0
        
        // Учитываем только нижние 80% стакана
        val rowsToCheck = (gridHeight * 0.8).toInt()
        for (y in 0 until rowsToCheck) {
            for (x in 0 until gridWidth) {
                totalCells++
                if (gameGrid[y][x] != null) {
                    filledCells++
                }
            }
        }
        
        // Проверяем, заполнено ли 80% клеток
        return filledCells >= totalCells * 0.8
    }
    
    /**
     * Возвращает текущий угол поворота экрана
     */
    fun getRotationAngle(): Float {
        return rotationAngle
    }
    
    /**
     * Проверяет, можно ли стрелять в данный момент
     */
    fun canShoot(): Boolean {
        return state == State.ACTIVE && canShoot
    }

    /**
     * Устанавливает позицию корабля по координатам касания.
     * Корабль будет центрирован относительно точки касания.
     * Также активирует флаг касания экрана для стрельбы.
     */
    fun setShipPosition(targetX: Float, targetY: Float) {
        // Запрещаем управление кораблем в состояниях, кроме ACTIVE
        if (state != State.ACTIVE) return

        // Обновляем время последнего изменения позиции
        lastPositionUpdateTime = System.currentTimeMillis()

        // Размеры корабля с учетом масштабирования
        val scaledShipWidth = shipDrawable.intrinsicWidth * (1f / 3f)
        val scaledShipHeight = shipDrawable.intrinsicHeight * (1f / 3f)

        // Разрешаем кораблю достигать крайних блоков сетки
        val minX = gridOffsetX.toFloat()
        val maxX = (gridOffsetX + gridWidth * blockSize).toFloat()

        shipX = targetX.coerceIn(minX, maxX)

        // Для Y разрешаем свободное перемещение в пределах видимости SurfaceView
        val minYRestricted = scaledShipHeight / 2f
        val maxYRestricted = surfaceView.height - scaledShipHeight / 2f

        shipY = targetY.coerceIn(minYRestricted, maxYRestricted)
        
        // Активируем флаг касания для стрельбы
        isTouching = true
        
        // Отладочный лог при значительном изменении позиции
        // android.util.Log.d(TAG, "Корабль перемещен в позицию: x=$shipX, y=$shipY, касание активно")
    }

    /**
     * Метод вызывается при отпускании экрана
     * Отключает флаг касания для прекращения стрельбы
     */
    fun stopTouching() {
        isTouching = false
    }

    /**
     * Возвращает текущую X-координату корабля.
     */
    fun getShipX(): Float {
        return shipX
    }

    /**
     * Возвращает текущую Y-координату корабля.
     */
    fun getShipY(): Float {
        return shipY
    }

    /**
     * Возвращает время последнего обновления позиции корабля
     */
    fun getLastPositionUpdateTime(): Long {
        return lastPositionUpdateTime
    }

    private fun applyGravity() {
        for (x in 0 until gridWidth) {
            var emptyRow = gridHeight - 1
            for (y in gridHeight - 1 downTo 0) {
                // Проверяем, есть ли блок в текущей ячейке
                if (gameGrid[y][x] != null) {
                    // Если это не фигура, то перемещаем его вниз
                    if (y < emptyRow) {
                        gameGrid[emptyRow][x] = gameGrid[y][x]
                        gameGrid[y][x] = null
                    }
                    emptyRow-- // Переходим к следующей пустой строке
                }
            }
        }
    }

    /**
     * Останавливает и освобождает MediaPlayer для фоновой музыки бонуса.
     */
    // РАСКОММЕНТИРОВАНО
    private fun stopAndReleaseMusic() {
        try {
            if (bonusMediaPlayer?.isPlaying == true) {
                bonusMediaPlayer?.stop()
            }
            bonusMediaPlayer?.release()
            bonusMediaPlayer = null
            android.util.Log.d(TAG, "Фоновая музыка бонусного режима остановлена и ресурсы освобождены")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Ошибка при остановке фоновой музыки бонуса", e)
            bonusMediaPlayer = null // Убедимся, что ссылка сброшена
        }
    }

    /**
     * Вызывается при уничтожении или завершении контекста для очистки ресурсов.
     */
    fun onDestroy() {
        stopAndReleaseMusic() // РАСКОММЕНТИРОВАНО
        // Здесь также можно освободить другие ресурсы, если они есть, например, soundManager
        // soundManager.release() // Если SoundManager используется только здесь
        android.util.Log.d(TAG, "BonusGameMode onDestroy: ресурсы освобождены")
    }

    /**
     * Устанавливает состояние паузы
     */
    fun setPaused(paused: Boolean) {
        isPaused = paused
        if (paused) {
            stopAndReleaseMusic()
        } else if (state == State.ACTIVE) {
            // Возобновляем музыку только если бонусный режим активен
            try {
                bonusMediaPlayer = MediaPlayer.create(context, R.raw.bonus_music)
                bonusMediaPlayer?.isLooping = true
                bonusMediaPlayer?.start()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Ошибка запуска фоновой музыки бонуса", e)
                bonusMediaPlayer = null
            }
        }
    }

    /**
     * Возвращает текущую прозрачность сетки для использования в TetrisGame
     */
    fun getGridAlpha(): Int {
        return gridAlpha
    }
    
    /**
     * Возвращает прозрачность затемнения фона для использования в TetrisGame
     */
    fun getBackgroundAlpha(): Int {
        return backgroundAlpha
    }

    /**
     * Возвращает текущий тип бонуса
     */
    fun getCurrentBonusType(): BonusType {
        return currentBonusType
    }

    /**
     * Возвращает множитель уменьшения скорости для SPEED бонуса
     */
    fun getSpeedReductionFactor(): Float {
        return speedReductionFactor
    }

    /**
     * Возвращает количество выбитых блоков
     */
    fun getClearedBlocksCount(): Int {
        return clearedBlocksCount
    }
} 