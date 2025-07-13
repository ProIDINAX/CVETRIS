package com.example.myappy

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

// Определяем данные для страниц инструкции (ресурсы изображений и текста)
// Замените R.drawable.placeholder и R.string.placeholder на ваши реальные ресурсы
private val INSTRUCTION_PAGES = listOf(
    Pair(R.drawable.ic_swipe_horizontal, R.string.instruction_swipe_left), // Пример: свайп влево
    Pair(R.drawable.ic_swipe_up, R.string.instruction_swipe_right), // Пример: свайп вправо
    Pair(R.drawable.ic_swipe_down, R.string.instruction_swipe_down), // Пример: свайп вниз
    Pair(R.drawable.ic_puzzle, R.string.new_last_page_text) // Пример: изображение и текст для последней страницы
)

class InstructionAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {

    override fun getItemCount(): Int = INSTRUCTION_PAGES.size

    override fun createFragment(position: Int): Fragment {
        val (imageRes, textRes) = INSTRUCTION_PAGES[position]
        return InstructionPageFragment.newInstance(imageRes, textRes)
    }
} 