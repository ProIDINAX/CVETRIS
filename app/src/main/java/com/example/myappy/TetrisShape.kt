package com.example.myappy

import android.graphics.Color
import android.graphics.RectF
import kotlin.math.round
import kotlin.random.Random

class TetrisShape {
    private var blocks = mutableListOf<RectF>()
    private var color: Int = Color.RED
    private var x: Double = 0.0
    private var y: Double = 0.0
    private var width: Int = 0
    private var height: Int = 0
    private var blockSize: Double = 0.0
    private var shapeIndex: Int
    private lateinit var currentShapeDefinition: List<Pair<Int, Int>> // Храним определение формы

    companion object {
        private val SHAPES = listOf(
            // I - центр в позиции (1, 0)
            listOf(Pair(0, 0), Pair(1, 0), Pair(2, 0), Pair(3, 0)),
            // L - центр в позиции (1, 0)
            listOf(Pair(0, 0), Pair(1, 0), Pair(2, 0), Pair(0, 1)),
            // J - центр в позиции (1, 0)
            listOf(Pair(0, 0), Pair(1, 0), Pair(2, 0), Pair(2, 1)),
            // T - центр в позиции (1, 0)
            listOf(Pair(0, 0), Pair(1, 0), Pair(2, 0), Pair(1, 1)),
            // O - не вращается
            listOf(Pair(0, 0), Pair(1, 0), Pair(0, 1), Pair(1, 1)),
            // S - центр в позиции (1, 0)
            listOf(Pair(1, 0), Pair(2, 0), Pair(0, 1), Pair(1, 1)),
            // Z - центр в позиции (1, 0)
            listOf(Pair(0, 0), Pair(1, 0), Pair(1, 1), Pair(2, 1))
        )

        private val COLORS = listOf(
            Color.CYAN,   // I
            Color.rgb(255, 165, 0), // L (оранжевый)
            Color.rgb(0, 128, 255),   // J (более яркий синий)
            Color.MAGENTA,// T
            Color.YELLOW, // O
            Color.GREEN,  // S
            Color.RED     // Z
        )

        // Точки вращения для каждой фигуры (x, y)
        private val ROTATION_CENTERS = listOf(
            Pair(1, 0),  // I - центр во втором блоке
            Pair(1, 0),  // L - центр в среднем блоке
            Pair(1, 0),  // J - центр в среднем блоке
            Pair(1, 0),  // T - центр в среднем блоке
            Pair(0, 0),  // O - не используется
            Pair(1, 0),  // S - центр в верхнем среднем блоке
            Pair(1, 0)   // Z - центр в верхнем среднем блоке
        )
    }

    // Основной конструктор
    constructor() {
        shapeIndex = Random.nextInt(SHAPES.size)
        color = COLORS[shapeIndex]
        currentShapeDefinition = SHAPES[shapeIndex]
        setBlockSize(1.0)
        setPosition(0.0, 0.0)
    }
    
    // Дополнительный конструктор для создания фигуры с заданным индексом
    constructor(specificShapeIndex: Int) {
        if (specificShapeIndex in 0 until SHAPES.size) {
            this.shapeIndex = specificShapeIndex
            this.color = COLORS[specificShapeIndex]
            this.currentShapeDefinition = SHAPES[specificShapeIndex]
        } else {
            // Если индекс некорректный, используем случайную фигуру
            this.shapeIndex = Random.nextInt(SHAPES.size)
            this.color = COLORS[shapeIndex]
            this.currentShapeDefinition = SHAPES[shapeIndex]
        }
        setBlockSize(1.0)
        setPosition(0.0, 0.0)
    }

    fun setBlockSize(size: Double) {
        blockSize = size
        width = (currentShapeDefinition.maxOfOrNull { it.first } ?: 0) + 1
        height = (currentShapeDefinition.maxOfOrNull { it.second } ?: 0) + 1
        updateBlocksFromDefinition()
    }

    fun move(dxPixel: Double, dyPixel: Double) {
        // Обеспечиваем точное перемещение на целое количество блоков
        x += dxPixel
        y += dyPixel
        updateBlocksFromDefinition()
    }

    fun setPosition(newPixelX: Double, newPixelY: Double) {
        // Устанавливаем позицию с точным выравниванием по сетке
        x = newPixelX
        y = newPixelY
        updateBlocksFromDefinition()
    }

    fun getBlocks(): List<RectF> {
        return blocks
    }

    fun getColor(): Int {
        return color
    }

    fun getX(): Double = x
    fun getY(): Double = y
    fun getShapeDefinition(): List<Pair<Int, Int>> = currentShapeDefinition

    fun getWidth(): Int {
        return (currentShapeDefinition.maxOfOrNull { it.first } ?: 0) + 1
    }

    fun getHeight(): Int {
        return (currentShapeDefinition.maxOfOrNull { it.second } ?: 0) + 1
    }

    fun getShapeIndex(): Int = shapeIndex

    fun rotate() {
        if (shapeIndex == 4) {  // O-образная фигура не вращается
            return
        }
        
        val rotatedDefinition = simulateRotate()
        applyRotation(rotatedDefinition)
    }

    fun rotateBack() {
        if (shapeIndex == 4) {
            return
        }

        val rotatedBackDefinition = simulateRotateBack()
        applyRotation(rotatedBackDefinition)
    }

    fun simulateRotate(): List<Pair<Int, Int>> {
        val newShapeDefinition = mutableListOf<Pair<Int, Int>>()
        
        // Получаем центр вращения для текущей фигуры
        val (centerX, centerY) = ROTATION_CENTERS[shapeIndex]
        
        currentShapeDefinition.forEach { (dx, dy) ->
            // Смещаем координаты относительно центра вращения
            val relX = dx - centerX
            val relY = dy - centerY
            
            // Поворачиваем на 90 градусов против часовой стрелки
            val rotatedX = -relY
            val rotatedY = relX
            
            // Возвращаем координаты обратно
            val newDx = rotatedX + centerX
            val newDy = rotatedY + centerY
            
            newShapeDefinition.add(Pair(newDx, newDy))
        }
        return newShapeDefinition
    }
    
    fun simulateRotateBack(): List<Pair<Int, Int>> {
        val newShapeDefinition = mutableListOf<Pair<Int, Int>>()
        
        // Получаем центр вращения для текущей фигуры
        val (centerX, centerY) = ROTATION_CENTERS[shapeIndex]
        
        currentShapeDefinition.forEach { (dx, dy) ->
            // Смещаем координаты относительно центра вращения
            val relX = dx - centerX
            val relY = dy - centerY
            
            // Поворачиваем на 90 градусов по часовой стрелке
            val rotatedX = relY
            val rotatedY = -relX
            
            // Возвращаем координаты обратно
            val newDx = rotatedX + centerX
            val newDy = rotatedY + centerY
            
            newShapeDefinition.add(Pair(newDx, newDy))
        }
        return newShapeDefinition
    }
    
    fun applyRotation(newDefinition: List<Pair<Int, Int>>) {
        currentShapeDefinition = newDefinition
        updateBlocksFromDefinition()
        width = (currentShapeDefinition.maxOfOrNull { it.first } ?: 0) + 1
        height = (currentShapeDefinition.maxOfOrNull { it.second } ?: 0) + 1
    }

    private fun updateBlocksFromDefinition() {
        blocks.clear()
        currentShapeDefinition.forEach { (dx, dy) ->
            val left = x + dx * blockSize
            val top = y + dy * blockSize
            val right = left + blockSize
            val bottom = top + blockSize
            
            val block = RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
            blocks.add(block)
        }
    }
} 