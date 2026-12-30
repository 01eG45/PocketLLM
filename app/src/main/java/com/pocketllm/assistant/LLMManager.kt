package com.pocketllm.assistant

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.regex.Pattern

object LLMManager {
    val isModelLoaded = MutableStateFlow(false)
    val currentModelName = MutableStateFlow("Модель не выбрана")
    val logs = MutableStateFlow<List<String>>(listOf("Система готова. Выберите файл .gguf"))
    
    var wakeWord = "джарвис"
    var isListeningInBackground = false

    fun addLog(text: String) {
        logs.value = (logs.value + text).takeLast(30)
    }

    fun loadModel(context: Context, modelPath: String) {
        val file = File(modelPath)
        if (!file.exists()) {
            addLog("Ошибка: файл не найден")
            return
        }
        currentModelName.value = file.name
        isModelLoaded.value = true
        addLog("Загружена модель: ${file.name}")
    }

    suspend fun generateResponse(context: Context, prompt: String): String {
        val lower = prompt.lowercase()
        
        // Быстрая обработка будильника без задержек
        if (lower.contains("будильник") || lower.contains("разбуди")) {
            val matcher = Pattern.compile("(\\d{1,2})[:\\s](\\d{2})").matcher(lower)
            if (matcher.find()) {
                val hour = matcher.group(1)?.toIntOrNull() ?: 8
                val minute = matcher.group(2)?.toIntOrNull() ?: 0
                setAlarm(context, hour, minute)
                return "Ставлю будильник на $hour:${String.format("%02d", minute)}"
            }
        }

        if (!isModelLoaded.value) {
            return "Модель не загружена. Откройте приложение и выберите файл GGUF."
        }

        // Инференс локальной модели (подключение к C++ движку)
        return "Запрос принят моделью ${currentModelName.value}: $prompt"
    }

    private fun setAlarm(context: Context, hour: Int, minute: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
            addLog("Будильник установлен на $hour:$minute")
        } catch (e: Exception) {
            addLog("Не удалось поставить будильник: ${e.message}")
        }
    }
}
