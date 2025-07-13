package com.example.myappy

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

class NextShapeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var nextShape: TetrisShape? = null
    private val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    /** Устанавливает индекс следующей фигуры и перерисовывает вид */
    fun setNextShapeIndex(index: Int) {
        // Создаём фигуру нужного типа
        nextShape = TetrisShape(index)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        nextShape?.let { shape ->
            // Определяем размер блока для отображения
            val shapeWidth = shape.getWidth()
            val shapeHeight = shape.getHeight()
            val blockSize = min(width / shapeWidth.toFloat(), height / shapeHeight.toFloat())
            // Настраиваем размер и позицию фигуры
            shape.setBlockSize(blockSize.toDouble())
            shape.setPosition(0.0, 0.0)
            // Рисуем каждый блок
            paint.color = shape.getColor()
            shape.getBlocks().forEach { rect ->
                // rect содержит позицию и размер блока
                canvas.drawRect(rect, paint)
            }
        }
    }
} 