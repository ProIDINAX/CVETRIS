package com.example.myappy

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Html
import android.view.Gravity
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import android.os.Handler
import android.os.Looper
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.AnimatorListenerAdapter
import android.animation.Animator
import android.util.DisplayMetrics
import android.util.TypedValue

/**
 * Компонент для отображения всплывающих сообщений в игре
 */
class PopupMessage(context: Context) : androidx.appcompat.widget.AppCompatTextView(context) {
    
    // Базовый размер текста для разных типов сообщений
    private val defaultTextSize = 60f
    private val bonusTextSize = 60f
    
    // Получаем информацию о дисплее для адаптивного размера
    private val displayMetrics = context.resources.displayMetrics
    private val screenWidth = displayMetrics.widthPixels
    
    // Рассчитываем адаптивный размер в зависимости от ширины экрана
    private fun getAdaptiveTextSize(baseSize: Float): Float {
        // Используем ширину экрана для масштабирования
        val scaleFactor = screenWidth / 1080f // 1080 - базовая ширина для FullHD
        return baseSize * scaleFactor
    }
    
    init {
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ).apply {
            gravity = Gravity.CENTER
        }
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        textSize = getAdaptiveTextSize(defaultTextSize)
        visibility = View.GONE
        setShadowLayer(5f, 2f, 2f, Color.BLACK)
    }
    
    /**
     * Показывает стандартное сообщение
     */
    fun show(text: String) {
        this.text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY)
        alpha = 0f
        scaleX = 0.5f
        scaleY = 0.5f
        visibility = View.VISIBLE
        
        // Устанавливаем адаптивный размер текста
        textSize = getAdaptiveTextSize(defaultTextSize)
        
        val appearAnim = ObjectAnimator.ofPropertyValuesHolder(
            this,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.5f, 1.2f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.5f, 1.2f, 1f)
        ).apply {
            duration = 300
        }
        
        val disappearAnim = ObjectAnimator.ofFloat(this, View.ALPHA, 1f, 0f).apply {
            duration = 500
            startDelay = 800 // Уменьшено вдвое с 2000 до 1000
        }
        
        disappearAnim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                visibility = View.GONE
            }
        })
        
        appearAnim.start()
        disappearAnim.start()
    }
    
    /**
     * Показывает сообщение BONUS с анимацией
     */
    fun showBonus(bonusText: String, bonusColor: Int = Color.YELLOW, onAnimationComplete: () -> Unit = {}) {
        this.text = Html.fromHtml("<b>$bonusText</b>", Html.FROM_HTML_MODE_LEGACY)
        this.setTextColor(bonusColor)
        
        // Устанавливаем адаптивный размер текста для BONUS
        this.textSize = getAdaptiveTextSize(bonusTextSize)
        
        alpha = 0f
        scaleX = 0.5f
        scaleY = 0.5f
        rotation = 0f
        visibility = View.VISIBLE
        
        val appearAnim = ObjectAnimator.ofPropertyValuesHolder(
            this,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.5f, 2.0f, 1.2f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.5f, 2.0f, 1.2f),
            PropertyValuesHolder.ofFloat(View.ROTATION, -10f, 10f, 0f)
        ).apply {
            duration = 1500
        }
        
        appearAnim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                val disappearAnim = ObjectAnimator.ofPropertyValuesHolder(
                    this@PopupMessage,
                    PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f),
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1.2f, 0.8f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.2f, 0.8f)
                ).apply {
                    duration = 300
                }
                
                disappearAnim.addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        visibility = View.GONE
                        setTextColor(Color.WHITE)
                        textSize = getAdaptiveTextSize(defaultTextSize)
                        onAnimationComplete()
                    }
                })
                
                disappearAnim.start()
            }
        })
        
        appearAnim.start()
    }
    
    /**
     * Скрывает сообщение
     */
    fun hide() {
        visibility = View.GONE
    }
} 