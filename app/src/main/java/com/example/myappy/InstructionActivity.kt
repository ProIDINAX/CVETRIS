package com.example.myappy

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2

class InstructionActivity : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var adapter: InstructionAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_instruction)

        viewPager = findViewById(R.id.viewPager)
        adapter = InstructionAdapter(this)
        viewPager.adapter = adapter

        // Добавляем слушатель для закрытия инструкции на последней странице
        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                // Если это последняя страница, можно добавить кнопку "Готово"
                // или автоматически закрывать при свайпе с последней страницы
                // В данном примере, мы просто позволяем пользователю свайпать до конца.
                // Закрытие будет управляться из MainActivity при следующем запуске.
            }
        })

        // Устанавливаем флаг, что инструкция была показана
        val prefs = PreferenceManager(this)
        prefs.setFirstRun(false)
    }
} 