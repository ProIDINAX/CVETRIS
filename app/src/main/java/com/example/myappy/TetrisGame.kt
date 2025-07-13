package com.example.myappy

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.myappy.SoundManager
import com.example.myappy.SoundManager.Companion.MOVE
import com.example.myappy.SoundManager.Companion.LINE_CLEAR
import com.example.myappy.SoundManager.Companion.GAME_OVER
import com.example.myappy.SoundManager.Companion.GROUP_CLEAR
import com.example.myappy.SoundManager.Companion.ROTATE
import com.example.myappy.SoundManager.Companion.FALL
import com.example.myappy.SoundManager.Companion.LEVEL_UP
import kotlin.random.Random
import java.util.ArrayDeque
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.sin
import android.os.Handler
import android.os.Looper

class TetrisGame(private val surfaceView: SurfaceView, private val scoreTextView: TextView) : SurfaceHolder.Callback {
    private var gameThread: GameThread? = null
    private var currentShape: TetrisShape? = null
    private var nextShape: TetrisShape? = null
    private var nextShapeListener: ((Int) -> Unit)? = null
    private var gameOverTextView: TextView? = null
    private var highScoreTextView: TextView? = null
    private var activity: AppCompatActivity? = null
    private var gameEventListener: GameEventListener? = null
    
    // Добавляем бонусный режим
    lateinit var bonusGameMode: BonusGameMode // Сделал публичным для доступа из MainActivity
    private var bonusModeActivated = false
    private var popupMessage: PopupMessage? = null
    
    // Переносим константы размера сетки сюда
    private val GRID_WIDTH = 12
    private val GRID_HEIGHT = 26
    
    private var gameGrid: Array<Array<Int?>> = Array(GRID_HEIGHT) { Array(GRID_WIDTH) { null } }
    private var score = 0
    private var isGameOver = false
    private var gameSpeed = 5f
    private var fallTime = 0.0
    private val soundManager: SoundManager
    private var highScore = 0
    
    // Переменные для системы уровней сложности
    private var level = 1
    private var fallenPieces = 0
    private var levelTextView: TextView? = null
    private val PIECES_PER_LEVEL = 10       // Количество фигур для перехода на следующий уровень
    private val SPEED_INCREASE_PER_LEVEL = 0.3f  // Уменьшаем увеличение скорости на каждом уровне
    private val MAX_SPEED = 30f             // Максимальная скорость игры (увеличена с 20f)

    // Добавляем переменные для защиты от частых нажатий
    private var lastDropTime = 0L
    private val DROP_COOLDOWN = 150L // Минимальный интервал между падениями (в миллисекундах)

    // Добавим базовый интервал падения (в секундах) для самой медленной скорости (например, 1)
    private val BASE_FALL_INTERVAL = 1.2 

    private val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val gridPaint = Paint().apply {
        style = Paint.Style.STROKE
        color = Color.GRAY
        strokeWidth = 1f
    }

    // Добавляем переменную для хранения настройки стиля блоков
    private var blockStyle = 0

    // Убираем дубликаты отсюда
    // private val GRID_WIDTH = 12
    // private val GRID_HEIGHT = 26
    private var blockSize: Double = 0.0
    private var gridOffsetX: Double = 0.0
    private var gridOffsetY: Double = 0.0

    private var isFastDropping = false // Флаг быстрого падения
    private val FAST_DROP_SPEED = 100.0 // Скорость быстрого падения (блоков в секунду)

    private var currentY = 0.0 // Текущая точная позиция по Y
    private var targetY = 0.0  // Целевая позиция по Y
    private val SMOOTH_SPEED = 5.0 // Уменьшаем скорость для большей плавности

    private var visualY = 0.0  // Визуальная позиция для плавного движения
    private val BASE_FALL_SPEED = 2.0  // Базовая скорость падения
    private val BASE_FAST_FALL_SPEED = 50.0 // Базовая скорость быстрого падения
    
    // Улучшаем расчет скорости падения для более плавного движения
    private val fallSpeed: Double
        get() {
            // Преобразуем настройку скорости (1-15) в реальную скорость (7-20)
            var transformedSpeed = 7f + (gameSpeed - 1f) * (20f - 7f) / (15f - 1f)
            
            // Применяем замедление от SPEED бонуса, если он активен
            if (bonusGameMode.getCurrentBonusType() == BonusGameMode.BonusType.SPEED) {
                transformedSpeed *= (1f - bonusGameMode.getSpeedReductionFactor())
            }
            
            // Применяем новую скорость к существующей формуле
            val factor = if (transformedSpeed <= 5f) 
                transformedSpeed / 5.0 
            else 
                1.0 + (transformedSpeed - 5f) / 5.0 * 1.5
            
            // Делим на 1.0 вместо 1.5 для более плавного движения при низком FPS
            return BASE_FALL_SPEED * factor / 1.0
        }
    
    // Изменяем скорость быстрого падения, чтобы она не зависела от настроек скорости
    private val fastFallSpeed: Double
        get() = BASE_FAST_FALL_SPEED // Теперь скорость не зависит от gameSpeed

    // Объект для хранения состояния игры
    data class GameState(
        val grid: Array<Array<Int?>>,
        val score: Int,
        val level: Int,
        val fallenPieces: Int,
        val gameSpeed: Float,
        val currentShapeIndex: Int?,
        val currentShapeX: Double?,
        val currentShapeY: Double?,
        val visualY: Double
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is GameState) return false
            return grid.contentDeepEquals(other.grid) &&
                   score == other.score &&
                   level == other.level &&
                   fallenPieces == other.fallenPieces &&
                   gameSpeed == other.gameSpeed &&
                   currentShapeIndex == other.currentShapeIndex &&
                   currentShapeX == other.currentShapeX &&
                   currentShapeY == other.currentShapeY &&
                   visualY == other.visualY
        }

        override fun hashCode(): Int {
            var result = grid.contentDeepHashCode()
            result = 31 * result + score
            result = 31 * result + level
            result = 31 * result + fallenPieces
            result = 31 * result + gameSpeed.hashCode()
            result = 31 * result + (currentShapeIndex ?: 0)
            result = 31 * result + (currentShapeX?.hashCode() ?: 0)
            result = 31 * result + (currentShapeY?.hashCode() ?: 0)
            result = 31 * result + visualY.hashCode()
            return result
        }
    }

    // Сохраняем текущее состояние игры
    private var savedGameState: GameState? = null

    // Переменные для системы отложенной фиксации
    private var isShapeLanded = false         // Флаг, указывающий, что фигура "приземлилась"
    private var lockDelayTimer = 0.0          // Таймер задержки фиксации
    private val LOCK_DELAY = 0.5              // Задержка фиксации в секундах
    private var lockDelayMoves = 0            // Количество сделанных перемещений во время задержки
    private val MAX_LOCK_DELAY_MOVES = 15     // Максимальное количество смещений до принудительной фиксации

    // Класс для представления разлетающегося блока с анимацией
    private inner class ExplodingBlock(
        val color: Int,
        var x: Float,
        var y: Float,
        var size: Float,
        var velocityX: Float,
        var velocityY: Float,
        var rotation: Float,
        var rotationSpeed: Float,
        var alpha: Int,
        var shrinkFactor: Float
    ) {
        fun update(): Boolean {
            x += velocityX
            y += velocityY
            velocityY += 0.5f
            velocityX *= 0.95f
            rotation += rotationSpeed
            size *= shrinkFactor
            alpha = (alpha * 0.95f).toInt().coerceIn(0, 255)
            return size > 1f && alpha > 5
        }
        
        // Рисуем частицу необходимого цвета и прозрачности
        fun draw(canvas: Canvas) {
            val paint = Paint().apply {
                color = this@ExplodingBlock.color
                alpha = this@ExplodingBlock.alpha
                isAntiAlias = true
                style = Paint.Style.FILL
            }
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(rotation)
            val rect = RectF(-size/2, -size/2, size/2, size/2)
            canvas.drawRect(rect, paint)
            canvas.restore()
        }
    }
    
    // Список активных разлетающихся блоков
    private val explodingBlocks = mutableListOf<ExplodingBlock>()

    // В начале класса TetrisGame добавляем счетчик кадров
    private var frameCounter = 0

    var onGameOver: (() -> Unit)? = null

    init {
        surfaceView.holder.addCallback(this)
        soundManager = SoundManager(surfaceView.context)
        loadSettings()
        
        // Инициализируем бонусный режим (полные параметры будут установлены после расчета размеров)
        bonusGameMode = BonusGameMode(
            surfaceView.context,
            surfaceView,
            gameGrid,
            GRID_WIDTH,
            GRID_HEIGHT,
            0.0, // gridOffsetX будет обновлено позже
            0.0, // gridOffsetY будет обновлено позже
            0.0  // blockSize будет обновлено позже
        )
    }

    fun start() {
        startGame()
    }

    private fun loadSettings() {
        val prefs = surfaceView.context.getSharedPreferences("TetrisPrefs", Context.MODE_PRIVATE)
        gameSpeed = prefs.getInt("gameSpeed", 5).toFloat()
        
        // Загружаем настройку стиля блоков
        blockStyle = prefs.getInt("blockStyle", 1) // Изменено на 1 (оформленные блоки по умолчанию)
        
        // Проверка минимальной скорости (никогда не должна быть меньше 1)
        if (gameSpeed < 1f) {
            gameSpeed = 1f
            // Сохраняем исправленное значение
            prefs.edit().putInt("gameSpeed", 1).apply()
        }
    }

    fun setGameOverTextView(textView: TextView) {
        gameOverTextView = textView
    }

    fun setHighScoreTextView(textView: TextView) {
        highScoreTextView = textView
        loadHighScore()
    }

    fun setLevelTextView(textView: TextView) {
        try {
            android.util.Log.d("TetrisGame", "Установка TextView для уровня")
            levelTextView = textView
            updateLevelText()
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка при установке TextView для уровня", e)
        }
    }

    /**
     * Устанавливает PopupMessage для отображения сообщений
     */
    fun setPopupMessage(popup: PopupMessage) {
        popupMessage = popup
    }

    fun setActivity(activity: AppCompatActivity) {
        this.activity = activity
    }

    private fun showGameOver() {
        activity?.runOnUiThread {
            gameOverTextView?.visibility = TextView.VISIBLE
        }
        onGameOver?.invoke()
    }

    private fun hideGameOver() {
        activity?.runOnUiThread {
            gameOverTextView?.visibility = TextView.GONE
        }
    }

    fun isGameOver(): Boolean {
        return isGameOver
    }

    private fun loadHighScore() {
        val prefs = surfaceView.context.getSharedPreferences("TetrisPrefs", Context.MODE_PRIVATE)
        highScore = prefs.getInt("highScore", 0)
        updateHighScore()
    }

    private fun saveHighScore() {
        val prefs = surfaceView.context.getSharedPreferences("TetrisPrefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("highScore", highScore).apply()
    }

    private fun updateHighScore() {
        activity?.runOnUiThread {
            highScoreTextView?.text = "$highScore"
        }
    }

    fun checkAndUpdateHighScore() {
        if (score > highScore) {
            highScore = score
            saveHighScore()
            updateHighScore()
        }
    }

    fun startGame() {
        loadSettings() // Загружаем настройки (включая скорость) при старте игры
        loadHighScore() // Загружаем рекорд при старте игры
        score = 0
        level = 1
        fallenPieces = 0
        isGameOver = false
        hideGameOver()
        gameGrid = Array(GRID_HEIGHT) { Array(GRID_WIDTH) { null } }

        // Пересоздаем BonusGameMode с актуальной ссылкой на gameGrid
        // и текущими значениями gridOffsetX, gridOffsetY, blockSize
        bonusGameMode = BonusGameMode(
            surfaceView.context,
            surfaceView,
            gameGrid, // Передаем обновленный gameGrid
            GRID_WIDTH,
            GRID_HEIGHT,
            gridOffsetX, // Используем текущие значения
            gridOffsetY, // Используем текущие значения
            blockSize    // Используем текущие значения
        )

        spawnNewShape()
        updateScore()
        updateLevelText()
        gameThread?.stopGame()
        gameThread = GameThread(this, surfaceView.holder)
        gameThread?.start()
        
        // Звук начала игры теперь воспроизводится в MainActivity
    }

    private fun spawnNewShape() {
        currentShape = nextShape ?: TetrisShape()
        currentShape?.setBlockSize(blockSize)
        
        val centerGridX = GRID_WIDTH / 2 - 2
        val startX = gridOffsetX + centerGridX * blockSize
        val startY = gridOffsetY
        
        visualY = startY
        targetY = startY
        
        currentShape?.setPosition(startX, startY)
        
        currentShape?.let { shape ->
            if (checkCollisionAt(shape, startX, startY, shape.getShapeDefinition())) {
                isGameOver = true
                checkAndUpdateHighScore()
                showGameOver()
                soundManager.playSound(GAME_OVER)
            }
        }
        
        nextShape = TetrisShape()
        nextShape?.let { shape ->
            nextShapeListener?.invoke(shape.getShapeIndex())
        }
    }

    private fun checkCollisionWithFixedBlocks(): Boolean {
        /*
        currentShape?.getBlocks()?.forEach { block ->
            fixedBlocks.forEach { (fixedBlock, _) ->
                if (RectF.intersects(block, fixedBlock)) return true
            }
        }*/
        return false // Заглушка
    }

    private fun calculateGridSize() {
        val screenWidth = surfaceView.width.toDouble()
        val screenHeight = surfaceView.height.toDouble()
        
        blockSize = min(
            screenWidth / GRID_WIDTH,
            screenHeight / GRID_HEIGHT
        )
        
        gridOffsetX = (screenWidth - GRID_WIDTH * blockSize) / 2.0
        // Поднимаем стакан выше (раньше смещали на -10, теперь поднимаем на половину блока)
        gridOffsetY = (screenHeight - GRID_HEIGHT * blockSize) / 2.0 - blockSize / 2.0
        
        // Обновляем параметры бонусного режима с актуальным gameGrid
        bonusGameMode = BonusGameMode(
            surfaceView.context,
            surfaceView,
            gameGrid, // Убедимся, что и здесь используется актуальный gameGrid
            GRID_WIDTH,
            GRID_HEIGHT,
            gridOffsetX,
            gridOffsetY,
            blockSize
        )
    }

    // Улучшенный метод checkCollisionAt для более точного определения коллизий
    private fun checkCollisionAt(shape: TetrisShape, newX: Double, newY: Double, shapeDefinition: List<Pair<Int, Int>>): Boolean {
        // Определяем базовую логическую ячейку сетки с округлением
        val baseGridX = ((newX - gridOffsetX) / blockSize).roundToInt()
        val baseGridY = ((newY - gridOffsetY) / blockSize).roundToInt()
        
        // Проверяем каждый блок фигуры с учетом смещений
        for ((dx, dy) in shapeDefinition) {
            val logicalGridX = baseGridX + dx
            val logicalGridY = baseGridY + dy
            
            // Проверка выхода за границы сетки
            if (logicalGridX < 0 || logicalGridX >= GRID_WIDTH || 
                logicalGridY >= GRID_HEIGHT) { // Разрешаем выходить за верхнюю границу
                return true
            }
            
            // Проверка коллизии с существующими блоками
            if (logicalGridY >= 0 && gameGrid[logicalGridY][logicalGridX] != null) {
                return true
            }
        }
        return false
    }

    // Старый метод checkCollision(), основанный на getBlocks(), больше не нужен в этой логике.
    // Оставим его пока закомментированным, если понадобится отладка.
    /*
    private fun checkCollision(): Boolean {
        currentShape?.getBlocks()?.forEach { block ->
            // ... (старая логика) ...
        }
        return false
    }
    */

    // Обновляем методы движения и update для использования checkCollisionAt

    fun moveLeft() {
        if (isGameOver) return
        
        // Если активен бонусный режим, управляем кораблем
        if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
            bonusGameMode.moveShipLeft()
            return
        }
        
        if (currentShape == null) return
        
        val shape = currentShape!!
        
        // Используем visualY для проверки коллизий
        if (!checkCollisionAt(shape, shape.getX() - blockSize, visualY, shape.getShapeDefinition())) {
            shape.move(-blockSize, 0.0)
            soundManager.playSound(MOVE)
            
            // Сбрасываем таймер задержки фиксации, если фигура приземлилась и двигается
            if (isShapeLanded) {
                resetLockDelayPartially()
            }
        }
    }

    fun moveRight() {
        if (isGameOver) return
        
        // Если активен бонусный режим, управляем кораблем
        if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
            bonusGameMode.moveShipRight()
            return
        }
        
        if (currentShape == null) return
        
        val shape = currentShape!!
        
        // Используем visualY для проверки коллизий
        if (!checkCollisionAt(shape, shape.getX() + blockSize, visualY, shape.getShapeDefinition())) {
            shape.move(blockSize, 0.0)
            soundManager.playSound(MOVE)
            
            // Сбрасываем таймер задержки фиксации, если фигура приземлилась и двигается
            if (isShapeLanded) {
                resetLockDelayPartially()
            }
        }
    }

    fun rotatePiece() {
        if (isGameOver) return
        
        // Если активен бонусный режим, стреляем из корабля
        if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
            bonusGameMode.shoot()
            return
        }
        
        if (currentShape == null) return
        
        val shape = currentShape!!
        
        if (shape.getShapeIndex() == 4) {
            return // O-блок не вращается
        }

        val rotatedDefinition = shape.simulateRotate()
        val currentX = shape.getX()
        // Используем visualY для проверки коллизий
        val currentY = visualY

        val testOffsets = listOf(
            Pair(0.0, 0.0),         
            Pair(-blockSize, 0.0),  
            Pair(blockSize, 0.0)    
        )

        for ((offsetX, offsetY) in testOffsets) {
            val testX = currentX + offsetX
            val testY = currentY + offsetY 

            if (!checkCollisionAt(shape, testX, testY, rotatedDefinition)) {
                if (offsetX != 0.0 || offsetY != 0.0) {
                   shape.setPosition(testX, visualY) // Обновляем позицию с visualY
                }
                shape.applyRotation(rotatedDefinition)
                
                soundManager.playSound(ROTATE)
                
                // Сбрасываем таймер задержки фиксации, если фигура приземлилась и вращается
                if (isShapeLanded) {
                    resetLockDelayPartially()
                }
                
                return 
            }
        }
    }

    fun dropPiece() {
        if (isGameOver) return
        
        // Если активен бонусный режим, стреляем из корабля
        if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
            bonusGameMode.shoot()
            return
        }
        
        if (currentShape == null || isFastDropping) return
        
        // Проверяем, прошло ли достаточно времени с последнего падения
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastDropTime < DROP_COOLDOWN) {
            return
        }
        lastDropTime = currentTime
        
        // Включаем режим быстрого падения
        isFastDropping = true
    }

    @SuppressLint("SuspiciousIndentation")
    fun update() {
        if (isGameOver || currentShape == null) return
        
        if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
            updateExplodingBlocks()
            return
        }
        
        val shape = currentShape!!
        updateExplodingBlocks()

        if (isFastDropping) {
            handleFastDropping(shape)
        } else {
            handleNormalDropping(shape)
        }
    }

    private fun handleFastDropping(shape: TetrisShape) {
        var testY = shape.getY()
        while (!checkCollisionAt(shape, shape.getX(), testY + blockSize, shape.getShapeDefinition())) {
            testY += blockSize
        }
        
        if (testY > shape.getY()) {
            testY -= blockSize
        }
        
        if (visualY < testY) {
            visualY = minOf(testY, visualY + fastFallSpeed * 1.2)
            shape.setPosition(shape.getX(), shape.getY())
        } else {
            isFastDropping = false
            shape.setPosition(shape.getX(), testY)
            
            if (checkCollisionAt(shape, shape.getX(), testY + blockSize, shape.getShapeDefinition())) {
                soundManager.playSound(FALL)
                isShapeLanded = true
                lockDelayTimer = 0.0
                lockDelayMoves = 0
            }
        }
    }

    private fun handleNormalDropping(shape: TetrisShape) {
        if (isShapeLanded) {
            handleLandedShape(shape)
        } else {
            handleFallingShape(shape)
        }
    }

    private fun handleLandedShape(shape: TetrisShape) {
        lockDelayTimer += 1.0 / 60.0
        
        if (lockDelayTimer >= LOCK_DELAY) {
            lockShape()
            return
        }
        
        if (!checkCollisionAt(shape, shape.getX(), shape.getY() + blockSize, shape.getShapeDefinition())) {
            isShapeLanded = false
        }
    }

    private fun handleFallingShape(shape: TetrisShape) {
        fallTime += 1.0 / 60.0
        val currentX = shape.getX()
        val currentY = shape.getY()
        val nextY = currentY + blockSize
        
        if (checkCollisionAt(shape, currentX, nextY, shape.getShapeDefinition())) {
            if (!isShapeLanded) {
                soundManager.playSound(FALL)
            }
            isShapeLanded = true
            lockDelayTimer = 0.0
            lockDelayMoves = 0
        } else {
            visualY += fallSpeed / 1.5
            
            if (visualY >= nextY) {
                shape.setPosition(currentX, nextY)
                
                if (checkCollisionAt(shape, shape.getX(), shape.getY() + blockSize, shape.getShapeDefinition())) {
                    soundManager.playSound(FALL)
                    isShapeLanded = true
                }
            } else {
                shape.setPosition(currentX, currentY)
            }
        }
    }

    private fun updateScore() {
        activity?.runOnUiThread {
            scoreTextView.text = "$score"
            // Уведомляем слушателя об изменении счета
            gameEventListener?.onScoreUpdated(score)
        }
    }

    // --- Новые методы для механики групп блоков ---

    /**
     * Метод для проверки и удаления групп блоков одного цвета.
     */
    private fun checkGroups() {
        val blocksChecked = mutableSetOf<Pair<Int, Int>>()
        val blocksToRemove = mutableSetOf<Pair<Int, Int>>()

        currentShape?.let { shape ->
            shape.getBlocks().forEach { block ->
                val gridX = ((block.left - gridOffsetX) / blockSize).roundToInt()
                val gridY = ((block.top - gridOffsetY) / blockSize).roundToInt()

                if (gridY >= 0 && gridY < GRID_HEIGHT && gridX >= 0 && gridX < GRID_WIDTH) {
                    val currentCoord = Pair(gridX, gridY)
                    if (!blocksChecked.contains(currentCoord) && gameGrid[gridY][gridX] != null) {
                        val color = gameGrid[gridY][gridX]!!
                        val group = findConnectedBlocks(gridX, gridY, color)
                        
                        blocksChecked.addAll(group)
                        
                        if (group.size >= 20) {
                            blocksToRemove.addAll(group)
                        }
                    }
                }
            }
        }

        if (blocksToRemove.isNotEmpty()) {
            // Создаем эффект разлетающихся блоков перед удалением
            createExplodingEffect(blocksToRemove)
            
            // Удаляем блоки из сетки
            removeBlocks(blocksToRemove)
            applyGravity()
            
            // Обновляем счет
            score += blocksToRemove.size * 10
            updateScore()
            
            // Показываем всплывающее сообщение в зависимости от числа удаленных блоков
            when {
                blocksToRemove.size >= 40 -> gameEventListener?.onPopupMessage("AWESOME")
                blocksToRemove.size >= 30 -> gameEventListener?.onPopupMessage("EXCELLENT")
                blocksToRemove.size >= 20 -> gameEventListener?.onPopupMessage("NICE")
            }
            
            // Определяем какой звук воспроизвести в зависимости от количества блоков
            if (blocksToRemove.size >= 30) {
                // Много блоков - особый звук
                soundManager.playSound(SoundManager.MULTI_CLEAR)
                // Добавляем вибрацию для особого эффекта
                vibrate(300)
            } else {
                // Обычный звук
                soundManager.playSound(SoundManager.GROUP_CLEAR)
            }
        }
    }

    /**
     * Поиск в ширину (BFS) для нахождения всех смежных блоков одного цвета.
     * @param startX Начальная X координата в сетке.
     * @param startY Начальная Y координата в сетке.
     * @param color Цвет искомой группы.
     * @return Множество пар координат (X, Y) блоков в найденной группе.
     */
    private fun findConnectedBlocks(startX: Int, startY: Int, color: Int): Set<Pair<Int, Int>> {
        val connectedBlocks = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        val visited = mutableSetOf<Pair<Int, Int>>()

        val startNode = Pair(startX, startY)
        queue.add(startNode)
        visited.add(startNode)

        while (queue.isNotEmpty()) {
            val (x, y) = queue.removeFirst()

            if (y >= 0 && y < GRID_HEIGHT && x >= 0 && x < GRID_WIDTH && gameGrid[y][x] == color) {
                 connectedBlocks.add(Pair(x, y))

                val neighbors = listOf(Pair(x, y - 1), Pair(x, y + 1), Pair(x - 1, y), Pair(x + 1, y))
                for ((nx, ny) in neighbors) {
                    val neighborNode = Pair(nx, ny)
                    if (ny >= 0 && ny < GRID_HEIGHT && nx >= 0 && nx < GRID_WIDTH &&
                        gameGrid[ny][nx] == color && !visited.contains(neighborNode)) 
                    {
                        visited.add(neighborNode)
                        queue.add(neighborNode)
                    }
                }
            }
        }
        return connectedBlocks
    }

    /**
     * Удаляет блоки из сетки по заданным координатам.
     * @param blocks Координаты блоков для удаления.
     */
    private fun removeBlocks(blocks: Set<Pair<Int, Int>>) {
        blocks.forEach { (x, y) ->
            if (y >= 0 && y < GRID_HEIGHT && x >= 0 && x < GRID_WIDTH) {
                gameGrid[y][x] = null
            }
        }
    }

    /**
     * Сдвигает блоки вниз для заполнения пустых мест после удаления.
     * Перемещает только отдельно висящие блоки, сохраняя соединенные блоки на своих местах.
     */
    private fun applyGravity() {
        // Создаем временную копию сетки для анализа
        val tempGrid = Array(GRID_HEIGHT) { y -> 
            Array<Int?>(GRID_WIDTH) { x -> gameGrid[y][x] }
        }
        
        // Находим блоки, которые имеют опору (находятся на дне или над другим блоком)
        val supportedBlocks = mutableSetOf<Pair<Int, Int>>()
        
        // Сначала добавляем блоки на дне стакана
        for (x in 0 until GRID_WIDTH) {
            if (tempGrid[GRID_HEIGHT-1][x] != null) {
                supportedBlocks.add(Pair(x, GRID_HEIGHT-1))
            }
        }
        
        // Затем находим все блоки, которые имеют опору
        var newSupportFound = true
        while (newSupportFound) {
            newSupportFound = false
            
            for (y in GRID_HEIGHT-2 downTo 0) {
                for (x in 0 until GRID_WIDTH) {
                    if (tempGrid[y][x] != null && !supportedBlocks.contains(Pair(x, y))) {
                        // Проверяем все возможные соединения
                        val hasSupport = checkBlockSupport(x, y, tempGrid, supportedBlocks)
                        if (hasSupport) {
                            supportedBlocks.add(Pair(x, y))
                            newSupportFound = true
                        }
                    }
                }
            }
        }
        
        // Перемещаем все несвязанные блоки вниз
        var moved = true
        while (moved) {
            moved = false
            for (y in GRID_HEIGHT-2 downTo 0) {
                for (x in 0 until GRID_WIDTH) {
                    if (tempGrid[y][x] != null && !supportedBlocks.contains(Pair(x, y))) {
                        // Проверяем, можно ли сдвинуть блок вниз
                        if (y + 1 < GRID_HEIGHT && tempGrid[y + 1][x] == null) {
                            tempGrid[y + 1][x] = tempGrid[y][x]
                            tempGrid[y][x] = null
                            moved = true
                        }
                    }
                }
            }
        }
        
        // Копируем результат обратно в основную сетку
        for (y in 0 until GRID_HEIGHT) {
            for (x in 0 until GRID_WIDTH) {
                gameGrid[y][x] = tempGrid[y][x]
            }
        }
    }

    private fun checkBlockSupport(x: Int, y: Int, grid: Array<Array<Int?>>, supportedBlocks: Set<Pair<Int, Int>>): Boolean {
        // Проверяем блок снизу
        if (y + 1 < GRID_HEIGHT && supportedBlocks.contains(Pair(x, y + 1))) {
            return true
        }
        
        // Проверяем соседние блоки по горизонтали
        if ((x > 0 && grid[y][x-1] != null && supportedBlocks.contains(Pair(x-1, y))) ||
            (x < GRID_WIDTH-1 && grid[y][x+1] != null && supportedBlocks.contains(Pair(x+1, y)))) {
            return true
        }
        
        // Проверяем диагональные соединения
        if ((x > 0 && y + 1 < GRID_HEIGHT && grid[y+1][x-1] != null && supportedBlocks.contains(Pair(x-1, y+1))) ||
            (x < GRID_WIDTH-1 && y + 1 < GRID_HEIGHT && grid[y+1][x+1] != null && supportedBlocks.contains(Pair(x+1, y+1)))) {
            return true
        }
        
        return false
    }

    // --- Конец новых методов ---

    private fun checkLines() {
        val linesToRemove = mutableListOf<Int>()
        
        for (y in 0 until GRID_HEIGHT) {
            val blocksInLine = gameGrid[y].count { block ->
                block != null
            }
            
            if (blocksInLine == GRID_WIDTH) {
                linesToRemove.add(y)
            }
        }
        
        if (linesToRemove.isNotEmpty()) {
            // Создаем множество блоков для анимации
            val blocksToAnimate = mutableSetOf<Pair<Int, Int>>()
            
            linesToRemove.forEach { lineY ->
                // Добавляем все блоки из этой линии для анимации
                for (x in 0 until GRID_WIDTH) {
                    blocksToAnimate.add(Pair(x, lineY))
                }
            }
            
            // Создаем эффект разлетающихся блоков
            createExplodingEffect(blocksToAnimate)
            
            // Подсчитываем общее количество удаляемых блоков (линия * ширина сетки)
            val totalBlocksRemoved = linesToRemove.size * GRID_WIDTH
            
            // Показываем всплывающее сообщение в зависимости от числа удаленных линий
            when {
                linesToRemove.size >= 4 -> gameEventListener?.onPopupMessage("EXCELLENT")
                linesToRemove.size == 3 -> gameEventListener?.onPopupMessage("GREAT")
                linesToRemove.size == 2 -> gameEventListener?.onPopupMessage("GOOD")
            }
            
            // Теперь обрабатываем удаление и сдвиг линий
            linesToRemove.forEach { lineY ->
                for (x in 0 until GRID_WIDTH) {
                    gameGrid[lineY][x] = null
                }
                
                for (y in lineY downTo 1) {
                    for (x in 0 until GRID_WIDTH) {
                        gameGrid[y][x] = gameGrid[y - 1][x]
                    }
                }
                    
                for (x in 0 until GRID_WIDTH) {
                    gameGrid[0][x] = null
                }
                
                score += 100
                updateScore()
            }
            
            // Определяем какой звук воспроизвести в зависимости от количества линий
            if (linesToRemove.size >= 3 || totalBlocksRemoved >= 30) {
                // Несколько линий за раз - особый звук
                soundManager.playSound(SoundManager.MULTI_CLEAR)
                // Добавляем вибрацию для особого эффекта
                vibrate(300)
            } else {
                // Воспроизводим звук LINE_CLEAR столько раз, сколько линий удалено
                for (i in 0 until linesToRemove.size) {
                    // Запускаем звуки с небольшой задержкой для лучшего эффекта
                    Handler(Looper.getMainLooper()).postDelayed({
                        if (!isGameOver) soundManager.playSound(LINE_CLEAR)
                    }, i * 150L) // 150ms задержка между звуками
                }
            }
        }
    }

    fun draw(canvas: Canvas) {
        try {
            // Проверяем, активен ли бонусный режим и нужно ли поворачивать экран
            val needRotation = bonusGameMode.state != BonusGameMode.State.INACTIVE
            
            // Сохраняем состояние canvas перед поворотом
            if (needRotation) {
                canvas.save()
                val pivotX = surfaceView.width / 2f
                val pivotY = surfaceView.height / 2f
                canvas.rotate(bonusGameMode.getRotationAngle(), pivotX, pivotY)
            }
            
            // Рисуем светлый серый цвет для внешней части стакана
            canvas.drawColor(Color.rgb(130, 130, 130)) // Внешний фон стакана: #828282
            
            // Рисуем фон игрового поля (темно-серый)
            val leftBorder = gridOffsetX.toFloat()
            val topBorder = gridOffsetY.toFloat()
            val rightBorder = (gridOffsetX + GRID_WIDTH * blockSize).toFloat()
            val bottomBorder = (gridOffsetY + GRID_HEIGHT * blockSize).toFloat()
            
            val backgroundPaint = Paint().apply {
                style = Paint.Style.FILL
                color = Color.rgb(51, 51, 51) // Фон игрового поля: #333333
            }
            canvas.drawRect(leftBorder, topBorder, rightBorder, bottomBorder, backgroundPaint)
            
            // Рисуем затемнение фона стакана в бонусном режиме
            if (bonusGameMode.getBackgroundAlpha() > 0) {
                val darkOverlayPaint = Paint().apply {
                    style = Paint.Style.FILL
                    color = Color.BLACK
                    alpha = bonusGameMode.getBackgroundAlpha()
                }
                canvas.drawRect(leftBorder, topBorder, rightBorder, bottomBorder, darkOverlayPaint)
            }
            
            drawGrid(canvas)
            
            // Рисуем зафиксированные блоки
            for (y in 0 until GRID_HEIGHT) {
                for (x in 0 until GRID_WIDTH) {
                    gameGrid[y][x]?.let { color ->
                        val left = (gridOffsetX + x * blockSize).toFloat()
                        val top = (gridOffsetY + y * blockSize).toFloat()
                        val right = (left + blockSize).toFloat()
                        val bottom = (top + blockSize).toFloat()
                        val blockRect = RectF(left, top, right, bottom)
                        
                        // Создаем отдельный экземпляр Paint для каждого блока
                        val paint = Paint().apply { 
                            this.color = color 
                            isAntiAlias = true
                        }
                        
                        // Рисуем блок в зависимости от выбранного стиля
                        drawBlockWithStyle(canvas, blockRect, paint, blockStyle)
                    }
                }
            }
            
            // Рисуем текущую фигуру, используя точную визуальную позицию с субпиксельной точностью
            currentShape?.let { shape ->
                val paint = Paint().apply { 
                    color = shape.getColor()
                    isAntiAlias = true // Включаем сглаживание для более плавного отображения
                }
                
                // Используем точные координаты с высокой точностью интерполяции
                val baseX = shape.getX()
                val baseY = visualY  // Используем visualY вместо shape.getY()
                
                shape.getShapeDefinition().forEach { (dx, dy) ->
                    val pixelX = baseX + dx * blockSize
                    val pixelY = baseY + dy * blockSize
                    
                    val left = pixelX.toFloat()
                    val top = pixelY.toFloat()
                    val right = (left + blockSize).toFloat()
                    val bottom = (top + blockSize).toFloat()
                    
                    val drawRect = RectF(left, top, right, bottom)
                    
                    // Рисуем блок с выбранным стилем
                    drawBlockWithStyle(canvas, drawRect, paint, blockStyle)
                }
            }
            
            // Рисуем анимации разлетающихся блоков поверх всего
            drawExplodingBlocks(canvas)
            
            // Рисуем бонусный режим
            bonusGameMode.draw(canvas)
            
            // Восстанавливаем состояние canvas после поворота
            if (needRotation) {
                canvas.restore()
            }
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка в методе draw", e)
        }
    }

    private fun drawGrid(canvas: Canvas) {
        // Создаем специальную кисть для границ стакана
        val gridBorderPaint = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.rgb(30, 30, 30)  // Граница игрового поля стенок: #1e1f1e
            strokeWidth = 16f
            // Применяем прозрачность для границ стакана
            alpha = bonusGameMode.getGridAlpha()
        }
        
        // Рисуем рамку вокруг всего игрового поля (стакана)
        val leftBorder = gridOffsetX.toFloat()
        val topBorder = gridOffsetY.toFloat()
        val rightBorder = (gridOffsetX + GRID_WIDTH * blockSize).toFloat()
        val bottomBorder = (gridOffsetY + GRID_HEIGHT * blockSize).toFloat()
        
        // Рисуем рамку для всего стакана
        canvas.drawRect(leftBorder, topBorder, rightBorder, bottomBorder, gridBorderPaint)
        // Рисуем нижнюю границу светлее стен (красивее отделяет дно)
        val bottomBorderPaint = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.rgb(77, 77, 77) // Нижняя граница: #494949
            strokeWidth = gridBorderPaint.strokeWidth
            // Применяем прозрачность для нижней границы
            alpha = bonusGameMode.getGridAlpha()
        }
        canvas.drawLine(leftBorder, bottomBorder, rightBorder, bottomBorder, bottomBorderPaint)
        
        // Создаем кисть для пунктирной сетки из точек
        val dotPaint = Paint().apply {
            style = Paint.Style.FILL
            color = Color.rgb(195, 196, 195)  // Точки сетки: #c3c4c3
            isAntiAlias = true
            // Применяем прозрачность для точек сетки
            alpha = bonusGameMode.getGridAlpha()
        }
        
        // Размер точки (немного меньше, чем ширина линии)
        val dotRadius = 1.2f
        
        // Интервал между точками
        val dotSpacing = blockSize.toFloat() / 4  // 4 точки на блок
        
        // Рисуем вертикальные пунктирные линии
        for (i in 1 until GRID_WIDTH) {
            val x = (gridOffsetX + i * blockSize).toFloat()
            val yStart = gridOffsetY.toFloat()
            val yEnd = (gridOffsetY + GRID_HEIGHT * blockSize).toFloat()
            
            var y = yStart
            while (y <= yEnd) {
                canvas.drawCircle(x, y, dotRadius, dotPaint)
                y += dotSpacing
            }
        }
        
        // Рисуем горизонтальные пунктирные линии
        for (i in 1 until GRID_HEIGHT) {
            val y = (gridOffsetY + i * blockSize).toFloat()
            val xStart = gridOffsetX.toFloat() + dotSpacing  // смещаем старт, убираем левый ряд точек
            val xEnd = (gridOffsetX + GRID_WIDTH * blockSize).toFloat()
            
            var x = xStart
            while (x <= xEnd) {
                canvas.drawCircle(x, y, dotRadius, dotPaint)
                x += dotSpacing
            }
        }
    }

    // Новый метод для рисования блока с выбранным стилем
    private fun drawBlockWithStyle(canvas: Canvas, rect: RectF, paint: Paint, blockStyleType: Int) {
        when (blockStyleType) {
            0 -> {
                // Простой стиль - просто заливка
                canvas.drawRect(rect, paint)
                
                // Добавляем тонкую рамку для лучшего визуального разделения
                val simpleBorderPaint = Paint().apply {
                    this.style = Paint.Style.STROKE
                    color = Color.DKGRAY
                    strokeWidth = 1f
                }
                canvas.drawRect(rect, simpleBorderPaint)
            }
            1 -> {
                // Оформленный стиль с градиентом и скругленными углами
                val rectWidth = rect.width()
                val blockPadding = rectWidth * 0.05f  // 5% отступ
                
                // Основной блок со скругленными углами
                val cornerRadius = rectWidth * 0.15f  // 15% скругление
                
                // Получаем базовый цвет и создаем более светлый и темный вариант для градиента
                val baseColor = paint.color
                val alpha = Color.alpha(baseColor)
                val red = Color.red(baseColor)
                val green = Color.green(baseColor)
                val blue = Color.blue(baseColor)
                
                // Светлый цвет (верхний левый угол)
                val lightColor = Color.argb(
                    alpha,
                    min(red + 60, 255),
                    min(green + 60, 255),
                    min(blue + 60, 255)
                )
                
                // Темный цвет (нижний правый угол)
                val darkColor = Color.argb(
                    alpha,
                    max(red - 60, 0),
                    max(green - 60, 0),
                    max(blue - 60, 0)
                )
                
                // Создаем градиент
                val gradientPaint = Paint(paint)
                gradientPaint.shader = android.graphics.LinearGradient(
                    rect.left, rect.top,
                    rect.right, rect.bottom,
                    lightColor, darkColor,
                    android.graphics.Shader.TileMode.CLAMP
                )
                
                // Рисуем основной блок со скругленными углами
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, gradientPaint)
                
                // Добавляем блик в верхнем левом углу
                val highlightPaint = Paint().apply {
                    this.style = Paint.Style.FILL
                    color = Color.argb(120, 255, 255, 255)  // полупрозрачный белый
                }
                
                val highlightRect = RectF(
                    rect.left + blockPadding,
                    rect.top + blockPadding,
                    rect.left + rectWidth * 0.4f,
                    rect.top + rectWidth * 0.4f
                )
                
                canvas.drawRoundRect(highlightRect, cornerRadius, cornerRadius, highlightPaint)
                // Добавляем внутренний круговой блик, вдвое меньший существующего
                val innerRadius = highlightRect.width() * 0.25f - 2f // уменьшаем на 2 пикселя
                val innerCenterX = highlightRect.centerX()
                val innerCenterY = highlightRect.centerY()
                val innerHighlightPaint = Paint().apply {
                    style = Paint.Style.FILL
                    color = Color.WHITE // непрозрачный белый
                    isAntiAlias = true
                }
                canvas.drawCircle(innerCenterX, innerCenterY, innerRadius, innerHighlightPaint)
                
                // Добавляем тонкую рамку для завершения эффекта
                val fancyBorderPaint = Paint().apply {
                    this.style = Paint.Style.STROKE
                    color = Color.argb(100, 0, 0, 0)  // полупрозрачный черный
                    strokeWidth = 1.5f
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fancyBorderPaint)
            }
        }
    }
    
    private fun max(a: Int, b: Int): Int {
        return if (a > b) a else b
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        calculateGridSize()
        
        // Если есть сохраненное состояние, восстанавливаем его
        if (savedGameState != null && !isGameOver) {
            android.util.Log.d("TetrisGame", "surfaceCreated: Восстанавливаем сохраненное состояние")
            restoreGameState()
            // Создаем новый поток и запускаем игру
            gameThread = GameThread(this, holder)
            gameThread?.start()
            
            // Важно! Если есть меню паузы, нужно явно поставить поток на паузу
            android.util.Log.d("TetrisGame", "surfaceCreated: Проверяем, нужно ли поставить игру на паузу")
            val activity = activity as? MainActivity
            if (activity != null && (activity.isPausedManually() || activity.wasSystemPaused())) {
                android.util.Log.d("TetrisGame", "surfaceCreated: Ставим восстановленную игру на паузу")
                gameThread?.pauseGame()
            }
        } else {
            android.util.Log.d("TetrisGame", "surfaceCreated: Начинаем новую игру")
        startGame()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        calculateGridSize()
        
        val currentBlocks = currentShape?.getBlocks()?.toList()
        val currentColor = currentShape?.getColor()
        val currentX = currentShape?.getX()
        val currentY = currentShape?.getY()
        val currentDefinition = currentShape?.getShapeDefinition()
        
        currentShape?.setBlockSize(blockSize)
        
        if (currentX != null && currentY != null && currentDefinition != null) {
            currentShape?.setPosition(currentX, currentY)
            currentShape?.applyRotation(currentDefinition)
        } else {
            spawnNewShape()
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Сохраняем состояние перед уничтожением поверхности
        if (!isGameOver) {
            saveGameState()
        }
        
        gameThread?.stopGame()
        gameThread?.join()
        soundManager.release()
    }

    private fun placeShapeOnGrid() {
        currentShape?.let { shape ->
            val shapeColor = shape.getColor()
            
            // 1. Определяем БАЗОВУЮ логическую ячейку сетки ТАК ЖЕ, как в checkCollisionAt
            val baseGridX = ((shape.getX() - gridOffsetX) / blockSize).roundToInt()
            val baseGridY = ((shape.getY() - gridOffsetY) / blockSize).roundToInt()

            shape.getShapeDefinition().forEach { (dx, dy) ->
                // 2. Вычисляем ЛОГИЧЕСКУЮ позицию блока ТАК ЖЕ, как в checkCollisionAt
                val logicalGridX = baseGridX + dx
                val logicalGridY = baseGridY + dy

                // Помещаем цвет блока в сетку, если координаты валидны
                if (logicalGridY >= 0 && logicalGridY < GRID_HEIGHT && logicalGridX >= 0 && logicalGridX < GRID_WIDTH) {
                    gameGrid[logicalGridY][logicalGridX] = shapeColor
                }
            }
        }
    }

    // Метод для сохранения текущего состояния игры
    fun saveGameState() {
        try {
            android.util.Log.d("TetrisGame", "Сохранение состояния игры")
            if (isGameOver) {
                android.util.Log.d("TetrisGame", "Игра окончена, состояние не сохраняется")
                return
            }
            
            // Создаем глубокую копию сетки
            val gridCopy = Array(GRID_HEIGHT) { y ->
                Array<Int?>(GRID_WIDTH) { x ->
                    gameGrid[y][x]
                }
            }
            
            // Сохраняем информацию о текущей фигуре
            val currentShapeIndex = currentShape?.getShapeIndex()
            val currentShapeX = currentShape?.getX()
            val currentShapeY = currentShape?.getY()
            
            savedGameState = GameState(
                grid = gridCopy,
                score = score,
                level = level,
                fallenPieces = fallenPieces,
                gameSpeed = gameSpeed,
                currentShapeIndex = currentShapeIndex,
                currentShapeX = currentShapeX,
                currentShapeY = currentShapeY,
                visualY = visualY
            )
            
            android.util.Log.d("TetrisGame", "Состояние игры сохранено: уровень=$level, счет=$score, фигура=${currentShapeIndex ?: "null"}")
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка сохранения состояния игры", e)
        }
    }

    // Метод для восстановления сохраненного состояния игры
    fun restoreGameState(): Boolean {
        try {
            val state = savedGameState
            if (state == null) {
                android.util.Log.d("TetrisGame", "Нет сохраненного состояния для восстановления")
                return false
            }
            
            android.util.Log.d("TetrisGame", "Восстановление состояния игры")
            
            // Восстанавливаем сетку
            for (y in 0 until GRID_HEIGHT) {
                for (x in 0 until GRID_WIDTH) {
                    gameGrid[y][x] = state.grid[y][x]
                }
            }
            
            // Восстанавливаем другие параметры
            score = state.score
            level = state.level
            fallenPieces = state.fallenPieces
            gameSpeed = state.gameSpeed
            visualY = state.visualY
            isFastDropping = false // Важно сбросить это состояние при восстановлении
            
            // Восстанавливаем текущую фигуру
            if (state.currentShapeIndex != null && state.currentShapeX != null && state.currentShapeY != null) {
                // Создаем новую фигуру с сохраненным индексом
                currentShape = TetrisShape(state.currentShapeIndex)
                currentShape?.setBlockSize(blockSize)
                
                // Устанавливаем позицию
                currentShape?.setPosition(state.currentShapeX, state.currentShapeY)
                
                android.util.Log.d("TetrisGame", "Восстановлена фигура: ${state.currentShapeIndex} на позиции ${state.currentShapeX}, ${state.currentShapeY}")
            } else {
                // Если не было сохраненной фигуры, создаем новую
                spawnNewShape()
                android.util.Log.d("TetrisGame", "Создана новая фигура")
            }
            
            // Обновляем отображение
            updateScore()
            updateLevelText()
            
            android.util.Log.d("TetrisGame", "Состояние игры восстановлено: уровень=$level, счет=$score")
            return true
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка восстановления состояния игры", e)
            return false
        }
    }

    // Обновляем метод pauseGame для сохранения состояния
    fun pauseGame() {
        try {
            android.util.Log.d("TetrisGame", "Вызов pauseGame()")
            
            // Сохраняем состояние перед паузой
            saveGameState()
            
            // Сначала останавливаем звуки
            soundManager.pause() // Приостанавливаем звуки

            // Обеспечиваем паузу игрового потока
            if (gameThread != null && gameThread!!.isAlive) {
                gameThread?.pauseGame()
                android.util.Log.d("TetrisGame", "Игровой поток приостановлен")
            } else {
                android.util.Log.d("TetrisGame", "Игровой поток не запущен или не существует")
            }
            
            // Приостанавливаем бонусный режим
            bonusGameMode.setPaused(true)
            
            android.util.Log.d("TetrisGame", "Игра приостановлена")
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка при приостановке игры", e)
        }
    }

    // Добавляем метод для возобновления игры
    fun resumeGame() {
        try {
            android.util.Log.d("TetrisGame", "Вызов resumeGame()")
            // Сначала возобновляем звуки
            soundManager.resume() // Возобновляем звуки

            // Перезагружаем настройки блоков на случай, если они изменились
            reloadBlockStyle()

            // Обеспечиваем возобновление игрового потока
            if (gameThread != null && gameThread!!.isAlive) {
                gameThread?.resumeGame()
                android.util.Log.d("TetrisGame", "Игровой поток возобновлен")
            } else {
                android.util.Log.d("TetrisGame", "Игровой поток не запущен или не существует")
            }
            
            // Возобновляем бонусный режим
            bonusGameMode.setPaused(false)
            
            android.util.Log.d("TetrisGame", "Игра возобновлена")
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка при возобновлении игры", e)
        }
    }

    // Добавляем метод для проверки состояния быстрого падения
    fun isFastDropping(): Boolean {
        return isFastDropping
    }

    private fun updateLevelText() {
        try {
            if (levelTextView == null) {
                android.util.Log.e("TetrisGame", "levelTextView is null!")
                return
            }
            activity?.runOnUiThread {
                levelTextView?.text = "$level"
                android.util.Log.d("TetrisGame", "Обновлен текст уровня: $level")
            }
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка при обновлении текста уровня", e)
        }
    }

    private fun increaseLevel() {
        try {
            level++
            // Ограничиваем максимальную скорость
            if (gameSpeed < MAX_SPEED) {
                gameSpeed += SPEED_INCREASE_PER_LEVEL
                if (gameSpeed > MAX_SPEED) {
                    gameSpeed = MAX_SPEED
                }
            }
            
            // Воспроизводим звук повышения уровня
            soundManager.playSound(SoundManager.LEVEL_UP)
            
            // Показываем всплывающее сообщение о новом уровне
            gameEventListener?.onPopupMessage("LEVEL $level")
            
            // Добавим логирование для отладки
            android.util.Log.d("TetrisGame", "Уровень повышен до: $level, скорость: $gameSpeed")
            updateLevelText()
        } catch (e: Exception) {
            // Отлавливаем любые исключения и логируем их
            android.util.Log.e("TetrisGame", "Ошибка при повышении уровня", e)
        }
    }

    // Сбрасывает таймер блокировки частично
    private fun resetLockDelayPartially() {
        lockDelayTimer = 0.0
        lockDelayMoves++
        
        // Если было сделано слишком много движений, принудительно фиксируем
        if (lockDelayMoves >= MAX_LOCK_DELAY_MOVES) {
            lockShape()
        }
    }
    
    // Полностью сбрасывает таймер и счетчик движений
    private fun resetLockDelay() {
        lockDelayTimer = 0.0
        lockDelayMoves = 0
        isShapeLanded = false
    }
    
    // Фиксирует фигуру на сетке
    private fun lockShape() {
        if (isGameOver || currentShape == null) return
        
        placeShapeOnGrid()
        checkGroups()
        checkLines()
        
        // Увеличиваем счетчик упавших фигур и проверяем переход на новый уровень
        fallenPieces++
        if (fallenPieces >= PIECES_PER_LEVEL) {
            fallenPieces = 0
            increaseLevel()
        }
        
        // Создаем новую фигуру и сбрасываем состояние
        spawnNewShape()
        resetLockDelay()
    }

    // Функция для определения релизной сборки (убирает лишние логи)
    private fun isRelease(): Boolean {
        return false // В отладочной версии всегда возвращаем false, чтобы увидеть логи
    }

    // Метод для обновления стиля блоков
    fun reloadBlockStyle() {
        val prefs = surfaceView.context.getSharedPreferences("TetrisPrefs", Context.MODE_PRIVATE)
        blockStyle = prefs.getInt("blockStyle", 1)
    }

    /**
     * Создает анимацию разлетающихся блоков для указанных координат
     * @param blocks Координаты блоков (x, y), которые нужно анимировать
     */
    private fun createExplodingEffect(blocks: Set<Pair<Int, Int>>) {
        blocks.forEach { (x, y) ->
            if (y in 0 until GRID_HEIGHT && x in 0 until GRID_WIDTH) {
                val baseColor = gameGrid[y][x] ?: return@forEach
                val pixelX = (gridOffsetX + x * blockSize + blockSize / 2).toFloat()
                val pixelY = (gridOffsetY + y * blockSize + blockSize / 2).toFloat()
                val particlesCount = Random.nextInt(2, 6)
                for (i in 0 until particlesCount) {
                    val angle = Random.nextFloat() * 360
                    val speed = 2f + Random.nextFloat() * 6f
                    val velocityX = cos(Math.toRadians(angle.toDouble())).toFloat() * speed
                    val velocityY = sin(Math.toRadians(angle.toDouble())).toFloat() * speed - 2f
                    val size = blockSize.toFloat() * (0.3f + Random.nextFloat() * 0.5f)
                    val rotationSpeed = -15f + Random.nextFloat() * 30f
                    val alphaStart = 255
                    // Рассчитываем вариацию цвета частиц
                    val alpha = Color.alpha(baseColor)
                    val red = Color.red(baseColor)
                    val green = Color.green(baseColor)
                    val blue = Color.blue(baseColor)
                    // Небольшая вариация ±25
                    val variation = Random.nextInt(-25, 26)
                    val newR = (red + variation).coerceIn(0, 255)
                    val newG = (green + variation).coerceIn(0, 255)
                    val newB = (blue + variation).coerceIn(0, 255)
                    val particleColor = Color.argb(alpha, newR, newG, newB)
                    explodingBlocks.add(
                        ExplodingBlock(
                            color = particleColor,
                            x = pixelX,
                            y = pixelY,
                            size = size,
                            velocityX = velocityX,
                            velocityY = velocityY,
                            rotation = Random.nextFloat() * 360,
                            rotationSpeed = rotationSpeed,
                            alpha = alphaStart,
                            shrinkFactor = 0.94f + Random.nextFloat() * 0.03f
                        )
                    )
                }
            }
        }
    }
    
    /**
     * Обновляет состояние всех разлетающихся блоков и удаляет те, что закончили анимацию
     */
    private fun updateExplodingBlocks() {
        // Используем итератор для безопасного удаления элементов во время перебора
        val iterator = explodingBlocks.iterator()
        while (iterator.hasNext()) {
            val block = iterator.next()
            val isAlive = block.update()
            if (!isAlive) {
                iterator.remove()
            }
        }
    }
    
    /**
     * Рисует все активные разлетающиеся блоки
     */
    private fun drawExplodingBlocks(canvas: Canvas) {
        explodingBlocks.forEach { block ->
            block.draw(canvas)
        }
    }

    // Метод для вибрации устройства
    private fun vibrate(duration: Long) {
        try {
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                (activity?.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                activity?.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            } ?: return

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(duration, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(duration)
            }
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка при вибрации", e)
        }
    }

    // Устанавливает слушатель для уведомления об индексе следующей фигуры
    fun setNextShapeListener(listener: (Int) -> Unit) {
        nextShapeListener = listener
    }

    /**
     * Активирует бонусный режим, если выполнены необходимые условия
     */
    private fun checkAndActivateBonusMode() {
        if (bonusModeActivated || bonusGameMode.state != BonusGameMode.State.INACTIVE) return
        
        if (bonusGameMode.shouldActivate(score)) {
            bonusModeActivated = true
            
            // Немедленно удаляем текущую фигуру
            currentShape = null
            
            // Запускаем бонусный режим сразу, без показа сообщения "BONUS"
            bonusGameMode.activate({ clearedBlocks ->
                // После завершения бонусного режима очищаем блоки и сбрасываем флаг
                for ((x, y) in clearedBlocks) {
                    if (y >= 0 && y < GRID_HEIGHT && x >= 0 && x < GRID_WIDTH) {
                        gameGrid[y][x] = null
                    }
                }
                
                // Применяем гравитацию, чтобы блоки падали вниз после удаления
                applyGravity()
                
                bonusModeActivated = false
                
                // Создаем новую фигуру после завершения бонусного режима
                spawnNewShape()
            }, {
                // Функция для удаления текущей фигуры перед запуском бонусного режима
                // (для совместимости, хотя мы уже удалили фигуру выше)
                /* не нужно, так как мы уже удалили фигуру */
            })
        }
    }

    /**
     * Обновляет состояние бонусного режима и проверяет условия его активации
     * @return true, если бонусный режим активен и стандартное обновление игры не требуется
     */
    fun updateBonusMode(): Boolean {
        try {
            // Если бонусный режим активен, обновляем его состояние
            if (bonusGameMode.state != BonusGameMode.State.INACTIVE) {
                // Выполняем обновление бонусного режима раз в несколько кадров для экономии процессорного времени
                val currentFrameCount = frameCounter++
                if (currentFrameCount % 2 != 0) {
                    return true // Пропускаем обновление в этом кадре, но считаем его обработанным
                }
                
                // Проверяем, не прекращено ли касание экрана 
                // Если в течение 100 мс не было обновления позиции корабля, считаем что касание прекращено
                val currentTime = System.currentTimeMillis()
                if (currentTime - bonusGameMode.getLastPositionUpdateTime() > 100) {
                    bonusGameMode.stopTouching()
                }
                
                bonusGameMode.update()
                return true
            }
            
            // Проверяем условия активации бонусного режима
            checkAndActivateBonusMode()
            
            // Если бонусный режим был активирован, возвращаем true
            return bonusGameMode.state != BonusGameMode.State.INACTIVE
        } catch (e: Exception) {
            android.util.Log.e("TetrisGame", "Ошибка в updateBonusMode", e)
            return false
        }
    }

    fun setGameEventListener(listener: GameEventListener) {
        this.gameEventListener = listener
    }

    /**
     * Тестовый метод для принудительного запуска бонусного режима
     */
    fun startBonusMode() {
        if (bonusModeActivated || isGameOver) return
        
        currentShape?.let { shape ->
            if (!isShapeLanded) {
                isFastDropping = true
                
                // Используем более эффективный способ ожидания
                val startTime = System.currentTimeMillis()
                val timeout = 1000L // 1 секунда таймаут
                
                while (!isShapeLanded && currentShape != null && System.currentTimeMillis() - startTime < timeout) {
                    update()
                    Thread.sleep(16)
                }
                
                currentShape?.let {
                    placeShapeOnGrid()
                    checkGroups()
                    checkLines()
                }
            }
        }
        
        if (explodingBlocks.isNotEmpty()) {
            explodingBlocks.clear()
        }
        
        bonusModeActivated = true
        currentShape = null
        isFastDropping = false
        
        bonusGameMode.activate({ clearedBlocks ->
            // Применяем эффекты в зависимости от типа бонуса
            val bonusMultiplier = when (bonusGameMode.getCurrentBonusType()) {
                BonusGameMode.BonusType.SCORE -> 3
                BonusGameMode.BonusType.CLEAR -> 2
                else -> 1
            }
            
            // Очищаем блоки с учетом множителя
            clearedBlocks.forEach { (x, y) ->
                if (y in 0 until GRID_HEIGHT && x in 0 until GRID_WIDTH) {
                    gameGrid[y][x] = null
                    // Добавляем очки за каждый очищенный блок
                    score += 10 * bonusMultiplier
                }
            }
            
            // Обновляем отображение счета
            updateScore()
            
            applyGravity()
            bonusModeActivated = false
            spawnNewShape()
            
            // Показываем сообщение о заработанных очках
            gameEventListener?.onPopupMessage("+" + (clearedBlocks.size * 10 * bonusMultiplier))
        }, {})
        
        // Показываем сообщение о типе бонуса
        gameEventListener?.onPopupMessage(bonusGameMode.getBonusTypeText())
    }

    // Публичный метод для получения текущего счета
    fun getScore(): Int {
        return score
    }
    
    // Публичный метод для получения текущего уровня
    fun getLevel(): Int {
        return level
    }
}

class GameThread(private val game: TetrisGame, private val holder: SurfaceHolder) : Thread() {
    @Volatile
    private var running = true
    
    @Volatile
    private var paused = false
    
    private val lock = Object()
    private val targetFPS = 40
    private val targetTime = (1000 / targetFPS).toLong()
    private var frameSkipCount = 0
    private val MAX_FRAME_SKIPS = 5
    private var prevTime = System.currentTimeMillis()
    private var deltaTime = 0L

    override fun run() {
        while (running) {
            if (paused || checkPaused()) {
                try {
                    sleep(200)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                continue
            }
            
            val startTime = System.nanoTime()
            val currentTime = System.currentTimeMillis()
            deltaTime = currentTime - prevTime
            prevTime = currentTime
            
            var framesSkipped = 0
            var canvas: Canvas? = null
            
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    synchronized(holder) {
                        if (!game.updateBonusMode() && !paused) {
                            game.update()
                        }
                        game.draw(canvas)
                        
                        val timeMillis = (System.nanoTime() - startTime) / 1000000
                        var waitTime = targetTime - timeMillis
                        
                        if (waitTime < 0) {
                            while (waitTime < 0 && framesSkipped < MAX_FRAME_SKIPS) {
                                if (!game.updateBonusMode()) {
                                    game.update()
                                }
                                framesSkipped++
                                waitTime += targetTime
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("GameThread", "Ошибка в игровом цикле", e)
            } finally {
                canvas?.let {
                    try {
                        holder.unlockCanvasAndPost(it)
                    } catch (e: Exception) {
                        android.util.Log.e("GameThread", "Ошибка освобождения холста", e)
                    }
                }
            }

            val timeMillis = (System.nanoTime() - startTime) / 1000000
            val waitTime = targetTime - timeMillis

            if (waitTime > 0) {
                try {
                    sleep(waitTime)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
    }
    
    private fun checkPaused(): Boolean {
        if (paused) {
            synchronized(lock) {
                while (paused) {
                    try {
                        lock.wait()
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return true
                    }
                }
            }
        }
        return paused
    }

    fun stopGame() {
        running = false
        resumeGame()
    }

    fun pauseGame() {
        synchronized(lock) {
            paused = true
        }
    }

    fun resumeGame() {
        synchronized(lock) {
            paused = false
            lock.notifyAll()
        }
    }
    
    fun isPaused(): Boolean = paused
} 