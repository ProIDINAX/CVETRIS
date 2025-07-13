package com.example.myappy

import android.content.Context
import android.content.SharedPreferences

class PreferenceManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val IS_FIRST_RUN = "isFirstRun"
    }

    fun isFirstRun(): Boolean {
        // По умолчанию true, если ключ не найден
        return prefs.getBoolean(IS_FIRST_RUN, true)
    }

    fun setFirstRun(isFirstRun: Boolean) {
        prefs.edit().putBoolean(IS_FIRST_RUN, isFirstRun).apply()
    }
} 