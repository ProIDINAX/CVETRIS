package com.example.myappy

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.provider.Settings
import android.widget.Button
import android.content.Intent
import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.SurfaceView
import android.view.SurfaceHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope

class LeaderboardActivity : AppCompatActivity(), SurfaceHolder.Callback {
    private lateinit var leaderboardManager: LeaderboardManager
    private lateinit var listView: ListView
    private lateinit var loadingText: TextView
    private lateinit var backButton: Button
    private lateinit var refreshButton: Button
    private lateinit var starBackground: MenuStarBackground
    private lateinit var starBackgroundView: SurfaceView
    private var isDrawing = false
    private var drawingThread: Thread? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_leaderboard)
        
        // Скрываем системные панели
        hideSystemUI()
        
        // Звездный фон
        starBackgroundView = findViewById(R.id.starBackgroundView)
        starBackgroundView.holder.addCallback(this)
        starBackground = MenuStarBackground(starBackgroundView)
        
        // Устанавливаем чёрный фон
        window.decorView.setBackgroundColor(Color.BLACK)
        
        leaderboardManager = LeaderboardManager()
        
        listView = findViewById(R.id.leaderboardListView)
        loadingText = findViewById(R.id.loadingText)
        backButton = findViewById(R.id.backButton)
        refreshButton = findViewById(R.id.refreshButton)
        
        // Кнопки делаем круглыми
        backButton.setBackgroundResource(R.drawable.circle_button_background)
        refreshButton.setBackgroundResource(R.drawable.circle_button_background)
        
        backButton.setOnClickListener { finish() }
        refreshButton.setOnClickListener { loadLeaderboard() }
        
        loadLeaderboard()
    }
    
    override fun surfaceCreated(holder: SurfaceHolder) { startDrawing() }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        starBackground = MenuStarBackground(starBackgroundView)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) { stopDrawing() }

    private fun startDrawing() {
        if (isDrawing) return
        isDrawing = true
        drawingThread = Thread {
            while (isDrawing) {
                val canvas = starBackgroundView.holder.lockCanvas()
                if (canvas != null) {
                    try {
                        starBackground.update()
                        starBackground.draw(canvas)
                    } finally {
                        starBackgroundView.holder.unlockCanvasAndPost(canvas)
                    }
                }
                Thread.sleep(16)
            }
        }
        drawingThread?.start()
    }
    private fun stopDrawing() {
        isDrawing = false
        drawingThread?.join()
        drawingThread = null
    }
    
    private fun loadLeaderboard() {
        loadingText.visibility = View.VISIBLE
        listView.visibility = View.GONE
        GlobalScope.launch(Dispatchers.Main) {
            try {
                val topScores = leaderboardManager.getTopScores(20)
                
                if (topScores.isEmpty()) {
                    loadingText.text = "Пока нет рекордов"
                } else {
                    val adapter = LeaderboardAdapter(this@LeaderboardActivity, topScores)
                    listView.adapter = adapter
                    loadingText.visibility = View.GONE
                    listView.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                loadingText.text = "Ошибка загрузки рекордов"
                Toast.makeText(this@LeaderboardActivity, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun getDeviceIdentifier(): String {
        return Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
    }
    
    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    override fun onResume() {
        super.onResume()
        // Обновляем рекорды при возвращении в активность
        loadLeaderboard()
    }
}

class LeaderboardAdapter(
    private val context: LeaderboardActivity,
    private val entries: List<LeaderboardEntry>
) : ArrayAdapter<LeaderboardEntry>(context, 0, entries) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(android.R.layout.simple_list_item_2, parent, false)

        val entry = entries[position]
        val rank = position + 1

        val titleText = view.findViewById<TextView>(android.R.id.text1)
        val subtitleText = view.findViewById<TextView>(android.R.id.text2)

        // Медали для топ-3, кубок для остальных
        val icon = when (rank) {
            1 -> "🥇"
            2 -> "🥈"
            3 -> "🥉"
            else -> "🏆"
        }
        // Цвет для медалей
        val iconColor = when (rank) {
            1 -> Color.parseColor("#FFD700") // золото
            2 -> Color.parseColor("#C0C0C0") // серебро
            3 -> Color.parseColor("#CD7F32") // бронза
            else -> Color.LTGRAY // кубок
        }

        // --- Первая строка: иконка, #номер, имя ---
        val name = entry.playerName
        val titleStr = "$icon #$rank $name"
        val titleSpan = android.text.SpannableString(titleStr)
        // Цвет иконки
        titleSpan.setSpan(
            android.text.style.ForegroundColorSpan(iconColor),
            0, icon.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // Имя крупно и разноцветным
        val nameStart = titleStr.indexOf(name)
        val nameEnd = nameStart + name.length
        // Цвета имен как блоки в Tetris
        val nameColor = when (rank % 7) {
            0 -> Color.parseColor("#FF0000") // Красный (I-блок)
            1 -> Color.parseColor("#00FF00") // Зеленый (S-блок)
            2 -> Color.parseColor("#0000FF") // Синий (J-блок)
            3 -> Color.parseColor("#FFFF00") // Желтый (O-блок)
            4 -> Color.parseColor("#FF00FF") // Пурпурный (T-блок)
            5 -> Color.parseColor("#00FFFF") // Голубой (Z-блок)
            6 -> Color.parseColor("#FFA500") // Оранжевый (L-блок)
            else -> Color.WHITE
        }
        titleSpan.setSpan(
            android.text.style.ForegroundColorSpan(nameColor),
            nameStart, nameEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        titleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(26, true),
            nameStart, nameEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // #номер чуть крупнее
        val rankStart = icon.length + 2
        val rankEnd = rankStart + rank.toString().length + 1 // +1 за #
        titleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(20, true),
            rankStart, rankEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // Остальное светло-серым
        titleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.LTGRAY),
            0, nameStart,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        titleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.LTGRAY),
            nameEnd, titleStr.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        titleText.text = titleSpan
        titleText.textSize = 22f
        titleText.setTypeface(null, android.graphics.Typeface.BOLD)
        titleText.setSingleLine(true)
        view.setBackgroundColor(Color.TRANSPARENT)

        // --- Вторая строка: "Уровень N • дата • NNNN очков" ---
        val levelStr = entry.level.toString()
        val dateStr = formatDate(entry.timestamp)
        val scoreStr = entry.score.toString()
        val subtitleRaw = "Уровень $levelStr • $dateStr • $scoreStr очков"
        val subtitleSpan = android.text.SpannableString(subtitleRaw)
        // Уровень (цифры) крупно и золотым, слово мелко
        val levelNumStart = subtitleRaw.indexOf(levelStr)
        val levelNumEnd = levelNumStart + levelStr.length
        subtitleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.parseColor("#FFD700")), // Золотой цвет
            levelNumStart, levelNumEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(22, true),
            levelNumStart, levelNumEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // "Уровень" мелко и светло-серым
        subtitleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(16, true),
            0, levelNumStart,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.LTGRAY),
            0, levelNumStart,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // Дата мелко и светло-серым
        val dateStart = subtitleRaw.indexOf(dateStr)
        val dateEnd = dateStart + dateStr.length
        subtitleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(16, true),
            dateStart, dateEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.LTGRAY),
            dateStart, dateEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // Очки (цифры) крупно и золотым
        val scoreStart = subtitleRaw.indexOf(scoreStr)
        val scoreEnd = scoreStart + scoreStr.length
        subtitleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.parseColor("#FFD700")), // Золотой цвет
            scoreStart, scoreEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(28, true), // Увеличили с 22 до 28
            scoreStart, scoreEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // "очков" мелко и светло-серым
        val ochkovStart = subtitleRaw.indexOf("очков")
        val ochkovEnd = ochkovStart + "очков".length
        subtitleSpan.setSpan(
            android.text.style.AbsoluteSizeSpan(14, true),
            ochkovStart, ochkovEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleSpan.setSpan(
            android.text.style.ForegroundColorSpan(Color.LTGRAY),
            ochkovStart, ochkovEnd,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        subtitleText.text = subtitleSpan
        subtitleText.textSize = 18f
        subtitleText.setSingleLine(false)
        subtitleText.setMaxLines(2)
        return view
    }

    private fun formatDate(date: java.util.Date): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.time = date
        val now = java.util.Calendar.getInstance()

        return when {
            calendar.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
            calendar.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR) -> "Сегодня"
            calendar.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
            calendar.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR) - 1 -> "Вчера"
            else -> "${calendar.get(java.util.Calendar.DAY_OF_MONTH)}.${calendar.get(java.util.Calendar.MONTH) + 1}.${calendar.get(java.util.Calendar.YEAR)}"
        }
    }
} 