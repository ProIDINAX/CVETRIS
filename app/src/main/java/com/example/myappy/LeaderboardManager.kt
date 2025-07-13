package com.example.myappy

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import java.util.*

data class LeaderboardEntry(
    val playerName: String = "",
    val score: Int = 0,
    val level: Int = 1,
    val timestamp: Date = Date(),
    val deviceId: String = ""
)

class LeaderboardManager {
    private val db = FirebaseFirestore.getInstance()
    private val LEADERBOARD_COLLECTION = "high_scores" // Было leaderboard, теперь как в рабочем проекте
    private val MAX_ENTRIES = 100 // Максимальное количество записей в таблице рекордов
    
    companion object {
        private const val TAG = "LeaderboardManager"
    }
    
    /**
     * Сохраняет новый рекорд в Firebase
     */
    suspend fun saveScore(playerName: String, score: Int, level: Int, deviceId: String): Boolean {
        return try {
            val entry = LeaderboardEntry(
                playerName = playerName,
                score = score,
                level = level,
                timestamp = Date(),
                deviceId = deviceId
            )
            db.collection(LEADERBOARD_COLLECTION)
                .add(entry)
                .await()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при сохранении рекорда", e)
            false
        }
    }
    
    /**
     * Получает топ рекордов
     */
    suspend fun getTopScores(limit: Int = 10): List<LeaderboardEntry> {
        return try {
            val snapshot = db.collection(LEADERBOARD_COLLECTION)
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .get()
                .await()
            
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(LeaderboardEntry::class.java)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при получении рекордов", e)
            emptyList()
        }
    }
    
    /**
     * Получает лучший рекорд игрока по deviceId
     */
    suspend fun getPlayerBestScore(deviceId: String): LeaderboardEntry? {
        return try {
            val snapshot = db.collection(LEADERBOARD_COLLECTION)
                .whereEqualTo("deviceId", deviceId)
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(1)
                .get()
                .await()
            
            snapshot.documents.firstOrNull()?.toObject(LeaderboardEntry::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при получении лучшего рекорда игрока", e)
            null
        }
    }
    
    /**
     * Проверяет, является ли счет новым рекордом для игрока
     */
    suspend fun isNewPersonalBest(score: Int, deviceId: String): Boolean {
        val bestScore = getPlayerBestScore(deviceId)
        return bestScore == null || score > bestScore.score
    }
    
    /**
     * Получает позицию игрока в общем рейтинге
     */
    suspend fun getPlayerRank(score: Int): Int {
        return try {
            val snapshot = db.collection(LEADERBOARD_COLLECTION)
                .whereGreaterThan("score", score)
                .get()
                .await()
            
            snapshot.size() + 1
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при получении позиции игрока", e)
            -1
        }
    }
    
    /**
     * Очищает старые записи, оставляя только топ MAX_ENTRIES
     */
    suspend fun cleanupOldEntries() {
        try {
            val snapshot = db.collection(LEADERBOARD_COLLECTION)
                .orderBy("score", Query.Direction.DESCENDING)
                .get()
                .await()
            
            if (snapshot.size() > MAX_ENTRIES) {
                val documentsToDelete = snapshot.documents.drop(MAX_ENTRIES)
                
                documentsToDelete.forEach { doc ->
                    doc.reference.delete().await()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при очистке старых записей", e)
        }
    }
    
    /**
     * Получает статистику игрока
     */
    suspend fun getPlayerStats(deviceId: String): PlayerStats {
        return try {
            val snapshot = db.collection(LEADERBOARD_COLLECTION)
                .whereEqualTo("deviceId", deviceId)
                .get()
                .await()
            
            val entries = snapshot.documents.mapNotNull { doc ->
                doc.toObject(LeaderboardEntry::class.java)
            }
            
            if (entries.isEmpty()) {
                PlayerStats()
            } else {
                PlayerStats(
                    totalGames = entries.size,
                    bestScore = entries.maxOf { it.score },
                    averageScore = entries.map { it.score }.average().toInt(),
                    totalScore = entries.sumOf { it.score },
                    highestLevel = entries.maxOf { it.level }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка при получении статистики игрока", e)
            PlayerStats()
        }
    }
    
    data class PlayerStats(
        val totalGames: Int = 0,
        val bestScore: Int = 0,
        val averageScore: Int = 0,
        val totalScore: Int = 0,
        val highestLevel: Int = 1
    )
} 