package com.pocketllm.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            runOnUiThread {
                Toast.makeText(this, "Ошибка: ${throwable.message}", Toast.LENGTH_LONG).show()
            }
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                PocketLLMApp()
            }
        }
    }
}

fun safeStartAssistantService(context: Context, action: String? = null) {
    val hasMic = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    if (!hasMic) {
        LLMManager.addLog("Нужно разрешение на микрофон для запуска ассистента")
        return
    }

    try {
        val intent = Intent(context, AssistantService::class.java).apply {
            if (action != null) this.action = action
        }
        ContextCompat.startForegroundService(context, intent)
    } catch (e: Exception) {
        LLMManager.addLog("Ошибка запуска сервиса: ${e.message}")
    }
}

@Composable
fun PocketLLMApp() {
    val context = LocalContext.current
    val modelName by LLMManager.currentModelName.collectAsState()
    val logs by LLMManager.logs.collectAsState()
    var wakeWordInput by remember { mutableStateOf(LLMManager.wakeWord) }
    var bgListen by remember { mutableStateOf(LLMManager.isListeningInBackground) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            safeStartAssistantService(context)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                LLMManager.addLog("Копирование модели, подождите...")
                val destFile = File(context.filesDir, "active_model.gguf")
                context.contentResolver.openInputStream(it)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                LLMManager.loadModel(context, destFile.absolutePath)
            } catch (e: Exception) {
                LLMManager.addLog("Ошибка загрузки файла: ${e.message}")
            }
        }
    }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMic) {
            safeStartAssistantService(context)
        } else {
            permLauncher.launch(perms.toTypedArray())
        }
    }

    val darkBg = Color(0xFF121212)
    val cardBg = Color(0xFF1E1E24)
    val accent = Color(0xFF6C63FF)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(darkBg)
            .padding(16.dp)
    ) {
        Text(
            text = "PocketLLM Studio",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Локальный ИИ без рекламы и интернета",
            color = Color.Gray,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Активная модель (.gguf):", color = Color.Gray, fontSize = 12.sp)
                Text(modelName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Загрузить .gguf модель из памяти", color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = wakeWordInput,
                    onValueChange = {
                        wakeWordInput = it
                        LLMManager.wakeWord = it
                    },
                    label = { Text("Имя ассистента") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Слушать имя в фоне", color = Color.White)
                    Switch(
                        checked = bgListen,
                        onCheckedChange = {
                            bgListen = it
                            LLMManager.isListeningInBackground = it
                            safeStartAssistantService(context)
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Доступ к пушам", fontSize = 12.sp, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Автозапуск MIUI", fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(cardBg, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            items(logs) { line ->
                Text(
                    text = line,
                    color = if (line.startsWith("ИИ:")) Color(0xFFA5D6A7) else Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                safeStartAssistantService(context, AssistantService.ACTION_LISTEN_NOW)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Говорить сейчас", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
