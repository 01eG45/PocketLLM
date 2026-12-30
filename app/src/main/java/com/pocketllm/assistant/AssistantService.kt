package com.pocketllm.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.service.quicksettings.TileService
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class AssistantService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_LISTEN_NOW = "com.pocketllm.LISTEN_NOW"
        const val ACTION_SPEAK = "com.pocketllm.SPEAK"
        const val EXTRA_TEXT = "extra_text"
        private var tts: TextToSpeech? = null
        private var isTtsReady = false

        fun speakText(context: Context, text: String) {
            val intent = Intent(context, AssistantService::class.java).apply {
                action = ACTION_SPEAK
                putExtra(EXTRA_TEXT, text)
            }
            context.startForegroundService(intent)
        }
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isAwakeMode = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, "pocket_llm_channel")
            .setContentTitle("PocketLLM Активен")
            .setContentText("Ожидаю команду «${LLMManager.wakeWord}» или вызов из шторки")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        startForeground(101, notification)

        tts = TextToSpeech(this, this)
        initSpeechRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LISTEN_NOW -> {
                isAwakeMode = true
                speak("Слушаю")
                startListening()
            }
            ACTION_SPEAK -> {
                val text = intent.getStringExtra(EXTRA_TEXT) ?: ""
                if (text.isNotEmpty()) speak(text)
            }
            else -> {
                if (LLMManager.isListeningInBackground) startListening()
            }
        }
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("ru", "RU")
            isTtsReady = true
        }
    }

    private fun speak(text: String) {
        LLMManager.addLog("ИИ: $text")
        if (isTtsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "utteranceId")
        }
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    if (LLMManager.isListeningInBackground) {
                        startListening()
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.lowercase() ?: ""
                    if (spoken.isNotEmpty()) {
                        handleVoiceInput(spoken)
                    } else if (LLMManager.isListeningInBackground) {
                        startListening()
                    }
                }
            })
        }
    }

    private fun handleVoiceInput(text: String) {
        val wake = LLMManager.wakeWord.lowercase().trim()
        if (isAwakeMode || text.contains(wake)) {
            isAwakeMode = false
            val command = text.replace(wake, "").trim()
            if (command.isEmpty()) {
                isAwakeMode = true
                speak("Да, слушаю?")
                startListening()
                return
            }
            LLMManager.addLog("Вы: $command")
            CoroutineScope(Dispatchers.Main).launch {
                val reply = LLMManager.generateResponse(this@AssistantService, command)
                speak(reply)
                if (LLMManager.isListeningInBackground) startListening()
            }
        } else if (LLMManager.isListeningInBackground) {
            startListening()
        }
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {}
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            "pocket_llm_channel",
            "Фоновая работа ИИ",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class AssistantTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, AssistantService::class.java).apply {
            action = AssistantService.ACTION_LISTEN_NOW
        }
        startForegroundService(intent)
    }
}

