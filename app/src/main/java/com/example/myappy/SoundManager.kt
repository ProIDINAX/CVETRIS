package com.example.myappy

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.example.myappy.R

class SoundManager(private val context: Context) {
    private var soundPool: SoundPool
    private val sounds = mutableMapOf<Int, Int>()
    private var soundsLoaded = mutableSetOf<Int>()
    private var currentStreamIds = mutableSetOf<Int>()
    private val tag = "SoundManager"
    private var isReleased = false

    init {
        Log.d(tag, "Инициализация SoundManager начата")
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()

        // Добавляем слушатель для отслеживания загрузки звуков
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) { // 0 означает успешную загрузку
                soundsLoaded.add(sampleId)
                // Уменьшаем логирование
                if (isDebug()) {
                    val soundName = getSoundNameById(sampleId)
                    Log.d(tag, "Загружен звук: $soundName (ID: $sampleId)")
                }
            } else {
                Log.e(tag, "Не удалось загрузить звук $sampleId, статус: $status")
            }
        }

        loadAllSounds()
    }
    
    // Выделил загрузку звуков в отдельный метод
    private fun loadAllSounds() {
        Log.d(tag, "Начало загрузки звуковых файлов")
        // Загружаем звуки, используя константы из companion object
        sounds[MOVE] = soundPool.load(context, R.raw.move, 1)
        sounds[LINE_CLEAR] = soundPool.load(context, R.raw.line_clear, 1)
        sounds[GAME_OVER] = soundPool.load(context, R.raw.game_over, 1)
        sounds[GROUP_CLEAR] = soundPool.load(context, R.raw.color_clear, 1)
        sounds[ROTATE] = soundPool.load(context, R.raw.rotate, 1)
        sounds[FALL] = soundPool.load(context, R.raw.fall, 1)
        sounds[MENU] = soundPool.load(context, R.raw.menu, 1)
        sounds[LEVEL_UP] = soundPool.load(context, R.raw.level_up, 1)
        sounds[MULTI_CLEAR] = soundPool.load(context, R.raw.fanfar, 1)  // Используем звук fanfar для эффекта множественной очистки
        sounds[BONUS_ON] = soundPool.load(context, R.raw.bonus_on, 1)  // Новый звук входа в бонусный режим
        sounds[BONUS_OFF] = soundPool.load(context, R.raw.bonus_off, 1)  // Новый звук выхода из бонусного режима
        sounds[SHOT] = soundPool.load(context, R.raw.shot, 1)  // Звук выстрела корабля
        sounds[BOOM] = soundPool.load(context, R.raw.boom, 1)  // Звук попадания в блок
        
        // Уменьшаем логирование
        if (isDebug()) {
            Log.d(tag, "Загружено звуков: ${sounds.size}")
        }
    }
    
    private fun isDebug(): Boolean {
        return false // В релизной версии всегда возвращаем false
    }
    
    private fun getSoundNameById(soundId: Int): String {
        val entry = sounds.entries.find { it.value == soundId }
        return if (entry != null) getSoundName(entry.key) else "Неизвестный"
    }
    
    private fun getSoundName(soundType: Int): String {
        return when (soundType) {
            MOVE -> "MOVE"
            LINE_CLEAR -> "LINE_CLEAR"
            GAME_OVER -> "GAME_OVER"
            GROUP_CLEAR -> "GROUP_CLEAR"
            ROTATE -> "ROTATE"
            FALL -> "FALL"
            MENU -> "MENU"
            LEVEL_UP -> "LEVEL_UP"
            MULTI_CLEAR -> "MULTI_CLEAR"
            BONUS_ON -> "BONUS_ON"
            BONUS_OFF -> "BONUS_OFF"
            SHOT -> "SHOT"
            BOOM -> "BOOM"
            else -> "UNKNOWN($soundType)"
        }
    }

    // Останавливает все активные звуки указанного типа
    fun stopSound(soundEffect: Int) {
        sounds[soundEffect]?.let { soundId ->
            // Останавливаем все звуки этого типа, которые могут играть
            currentStreamIds.forEach { streamId ->
                soundPool.stop(streamId)
            }
            currentStreamIds.clear()
            Log.d(tag, "Остановлены все звуки типа ${getSoundName(soundEffect)} (ID: $soundId)")
        }
    }

    // Останавливает все воспроизводимые звуки
    fun stopAllSounds() {
        try {
            // Используем автопаузу, которая останавливает все активные звуки
            soundPool.autoPause()
            // Также останавливаем каждый звук по отдельности для надежности
            currentStreamIds.forEach { streamId ->
                soundPool.stop(streamId)
            }
            currentStreamIds.clear()
            Log.d(tag, "Остановлены все звуки")
        } catch (e: Exception) {
            Log.e(tag, "Ошибка при остановке всех звуков", e)
        }
    }

    fun playSound(soundEffect: Int) {
        if (isReleased) {
            Log.w(tag, "Попытка воспроизвести звук после освобождения ресурсов. Перезагружаем SoundManager")
            forceReload()
            return
        }
        
        sounds[soundEffect]?.let { soundId ->
            if (soundsLoaded.contains(soundId)) {
                // Если это меню или другой длинный звук, останавливаем предыдущий
                if (soundEffect == MENU) {
                    stopSound(soundEffect)
                }
                
                // Определяем, нужно ли зацикливать звук
                val loop = when (soundEffect) {
                    MENU -> -1 // -1 означает бесконечное зацикливание
                    else -> 0  // 0 означает одиночное воспроизведение
                }
                
                try {
                    // Воспроизводим звук и сохраняем его ID
                    val streamId = soundPool.play(soundId, 1f, 1f, 1, loop, 1f)
                    if (streamId > 0) {
                        currentStreamIds.add(streamId)
                        // Уменьшаем логирование
                        if (isDebug()) {
                            Log.d(tag, "Воспроизведение звука ${getSoundName(soundEffect)} (ID: $soundId)")
                        }
                    } else {
                        Log.e(tag, "Ошибка воспроизведения звука ${getSoundName(soundEffect)}")
                        // Пробуем перезагрузить звуки в случае ошибки
                        forceReload()
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Ошибка при воспроизведении звука ${getSoundName(soundEffect)}", e)
                    forceReload()
                }
            } else {
                Log.w(tag, "Попытка воспроизвести незагруженный звук ${getSoundName(soundEffect)}")
                // Пробуем принудительно перезагрузить звуки
                forceReload()
            }
        } ?: Log.e(tag, "Звук $soundEffect не найден в словаре sounds")
    }

    fun release() {
        Log.d(tag, "Освобождение ресурсов SoundManager")
        try {
        soundPool.release()
            isReleased = true
            currentStreamIds.clear()
            soundsLoaded.clear()
        } catch (e: Exception) {
            Log.e(tag, "Ошибка при освобождении ресурсов SoundManager", e)
        }
    }

    fun pause() {
        // Метод автопаузы SoundPool, приостанавливает все воспроизводимые звуки
        Log.d(tag, "Пауза всех звуков")
        soundPool.autoPause()
    }

    fun resume() {
        // Метод авторесьюма SoundPool, возобновляет все приостановленные звуки
        Log.d(tag, "Возобновление всех звуков")
        try {
            soundPool.autoResume()
            
            // Проверяем, все ли звуки загружены, и перезагружаем их если нет
            if (soundsLoaded.size < sounds.size) {
                Log.d(tag, "Некоторые звуки не загружены, повторная загрузка...")
                // Сохраняем текущие звуки для диагностики
                val loadedSoundsBefore = soundsLoaded.toSet()
                
                // Пересоздаем звуки, которые не загружены
                sounds.forEach { (type, soundId) ->
                    if (!soundsLoaded.contains(soundId)) {
                        Log.d(tag, "Перезагрузка звука: ${getSoundName(type)}")
                        // Звук не загружен, загружаем его снова
                        val context = soundPool.javaClass.getDeclaredField("mContext").apply {
                            isAccessible = true
                        }.get(soundPool) as Context
                        
                        // Получаем ID ресурса по типу звука
                        val resId = when (type) {
                            MOVE -> R.raw.move
                            LINE_CLEAR -> R.raw.line_clear
                            GAME_OVER -> R.raw.game_over
                            GROUP_CLEAR -> R.raw.color_clear
                            ROTATE -> R.raw.rotate
                            FALL -> R.raw.fall
                            MENU -> R.raw.menu
                            LEVEL_UP -> R.raw.level_up
                            MULTI_CLEAR -> R.raw.fanfar
                            BONUS_ON -> R.raw.bonus_on
                            BONUS_OFF -> R.raw.bonus_off
                            SHOT -> R.raw.shot
                            BOOM -> R.raw.boom
                            else -> 0
                        }
                        
                        if (resId != 0) {
                            // Загружаем звук снова
                            sounds[type] = soundPool.load(context, resId, 1)
                            Log.d(tag, "Звук ${getSoundName(type)} перезагружен с новым ID: ${sounds[type]}")
                        }
                    }
                }
                
                Log.d(tag, "Звуки до перезагрузки: $loadedSoundsBefore")
                Log.d(tag, "Звуки после перезагрузки: $soundsLoaded")
            }
        } catch (e: Exception) {
            Log.e(tag, "Ошибка при возобновлении звуков", e)
        }
    }
    
    // Метод для проверки, загружен ли конкретный звук
    fun isSoundLoaded(soundEffect: Int): Boolean {
        val soundId = sounds[soundEffect]
        if (soundId == null) {
            Log.e(tag, "Звук ${getSoundName(soundEffect)} не найден в словаре")
            return false
        }
        val isLoaded = soundsLoaded.contains(soundId)
        Log.d(tag, "Проверка загрузки звука ${getSoundName(soundEffect)} (ID: $soundId): $isLoaded")
        return isLoaded
    }
    
    // Метод для проверки, загружены ли все звуки
    fun areAllSoundsLoaded(): Boolean {
        val result = sounds.values.all { soundId -> soundsLoaded.contains(soundId) }
        Log.d(tag, "Проверка загрузки всех звуков: $result (загружено ${soundsLoaded.size}/${sounds.size})")
        return result
    }
    
    // Метод для диагностики: возвращает информацию о загруженных звуках
    fun getLoadedSoundsInfo(): String {
        val loadedInfo = sounds.entries.map { (type, id) -> 
            "${getSoundName(type)} (ID: $id) - ${if (soundsLoaded.contains(id)) "загружен" else "не загружен"}"
        }.joinToString("\n")
        return "Звуки (загружено ${soundsLoaded.size} из ${sounds.size}):\n$loadedInfo"
    }

    // Метод для полной перезагрузки звуков при проблемах
    fun forceReload() {
        Log.d(tag, "Принудительная перезагрузка SoundManager...")
        
        // Освобождаем текущие ресурсы
        try {
            soundPool.release()
        } catch (e: Exception) {
            Log.e(tag, "Ошибка при освобождении SoundPool", e)
        }
        
        // Сбрасываем состояние
        soundsLoaded.clear()
        currentStreamIds.clear()
        sounds.clear()
        isReleased = false
        
        // Создаем новый SoundPool
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()
            
        // Устанавливаем слушатель загрузки
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                soundsLoaded.add(sampleId)
                Log.d(tag, "После перезагрузки: Звук $sampleId загружен успешно")
                val soundName = getSoundNameById(sampleId)
                Log.d(tag, "После перезагрузки: Загружен звук: $soundName (ID: $sampleId)")
            } else {
                Log.e(tag, "После перезагрузки: Не удалось загрузить звук $sampleId, статус: $status")
            }
        }
        
        // Загружаем все звуки заново
        loadAllSounds()
        Log.d(tag, "SoundManager успешно перезагружен")
    }

    companion object {
        // Переносим константы сюда
        const val MOVE = 1
        const val LINE_CLEAR = 2
        const val GAME_OVER = 3
        const val GROUP_CLEAR = 4
        const val ROTATE = 5
        const val FALL = 6
        const val MENU = 7
        const val LEVEL_UP = 8
        const val MULTI_CLEAR = 9  // Новый звук для очистки множества блоков/линий
        const val BONUS_ON = 10    // Звук входа в бонусный режим
        const val BONUS_OFF = 11   // Звук выхода из бонусного режима
        const val SHOT = 12        // Звук выстрела корабля
        const val BOOM = 13        // Звук попадания в блок
        
        // Убираем вложенный object SoundConstants
        /* 
        object SoundConstants {
            const val MOVE = 1
            const val LINE_CLEAR = 2
            const val GAME_OVER = 3
            const val GROUP_CLEAR = 4
        }
        */
    }
} 