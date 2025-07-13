package com.example.myappy

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.SurfaceView
import kotlin.random.Random

class MenuStarBackground(private val surfaceView: SurfaceView) {
    private inner class Star(
        var x: Float,
        var y: Float,
        var size: Float,
        var speed: Float,
        var alpha: Int
    ) {
        fun update(): Boolean {
            // Звезды движутся слева направо
            x += speed
            
            // Если звезда вышла за правый край экрана, возвращаем ее в левую часть
            if (x > surfaceView.width) {
                x = -10f
                y = Random.nextFloat() * surfaceView.height
                return true
            }
            return true
        }
        
        fun draw(canvas: Canvas) {
            val starPaint = Paint().apply {
                color = Color.WHITE
                alpha = this@Star.alpha
                isAntiAlias = true
            }
            canvas.drawCircle(x, y, size, starPaint)
        }
    }

    private val stars = mutableListOf<Star>()
    private val STAR_COUNT = 30 // Количество звезд
    
    init {
        initStars()
    }
    
    private fun initStars() {
        stars.clear()
        for (i in 0 until STAR_COUNT) {
            stars.add(
                Star(
                    Random.nextFloat() * surfaceView.width,
                    Random.nextFloat() * surfaceView.height,
                    Random.nextFloat() * 3f + 1f, // Размер звезды
                    5f + Random.nextFloat() * 10f, // Скорость звезды (уменьшена в 3 раза)
                    Random.nextInt(150, 256) // Яркость звезды
                )
            )
        }
    }
    
    fun update() {
        for (star in stars) {
            star.update()
        }
    }
    
    fun draw(canvas: Canvas) {
        // Рисуем черный фон
        canvas.drawColor(Color.BLACK)
        
        // Рисуем звезды
        for (star in stars) {
            star.draw(canvas)
        }
    }
} 