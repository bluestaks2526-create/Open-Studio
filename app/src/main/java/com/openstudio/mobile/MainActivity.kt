package com.openstudio.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val Canvas = Color(0xFF101114)
private val Panel = Color(0xFF191B20)
private val Accent = Color(0xFFB7A7FF)
private val MainText = Color(0xFFF3F3F5)
private val Muted = Color(0xFF9699A3)

enum class AiMode { ONLINE, LOCAL }
data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OpenStudioApp() }
    }
}

@Composable
private fun OpenStudioApp() {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(AiMode.ONLINE) }
    var draft by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf("Чат") }
    var endpoint by remember { mutableStateOf("https://api.example.com/v1") }
    var model by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var modelDownloading by remember { mutableStateOf(false) }
    var modelProgress by remember { mutableStateOf<Int?>(null) }
    var modelReady by remember { mutableStateOf(LocalModelDownloader(context).modelFile().exists()) }
    var error by remember { mutableStateOf<String?>(null) }
    val messages = remember { mutableStateListOf<ChatMessage>().apply { addAll(ChatHistory.load(context)) } }
    LaunchedEffect(messages.size) { ChatHistory.save(context, messages.toList()) }
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = darkColorScheme(background = Canvas, surface = Panel, primary = Accent, onBackground = MainText, onSurface = MainText)) {
        Surface(Modifier.fillMaxSize(), color = Canvas) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("OPEN STUDIO", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("AI WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = Muted) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Чат", "Проекты", "Файлы", "Изображения", "История").forEach { tab ->
                        TextButton(onClick = { selectedTab = tab }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)) {
                            Text(tab, color = if (selectedTab == tab) Accent else Muted, fontSize = 9.sp, fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                if (selectedTab != "Чат") {
                    WorkspaceHubScreen(selectedTab, messages.toList(), endpoint, apiKey)
                } else {
                Spacer(Modifier.height(22.dp))
                Text("Новый диалог", color = MainText, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                Text("Один чат · два режима работы", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ModeButton("Онлайн", mode == AiMode.ONLINE, Modifier.weight(1f)) { mode = AiMode.ONLINE; error = null }
                    ModeButton("На устройстве", mode == AiMode.LOCAL, Modifier.weight(1f)) { mode = AiMode.LOCAL; error = null }
                }
                if (mode == AiMode.LOCAL) {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Локальная модель · Qwen 1.5B", color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(if (modelReady) "Модель загружена. Локальный движок готов к запуску." else "Загрузка около 1,1 ГБ. Лучше использовать Wi-Fi и освободить не менее 2 ГБ памяти.", color = Muted, fontSize = 11.sp)
                        if (modelDownloading && modelProgress != null) {
                            LinearProgressIndicator(progress = { (modelProgress ?: 0) / 100f }, modifier = Modifier.fillMaxWidth())
                            Text("Загрузка: " + modelProgress + "%", color = Muted, fontSize = 11.sp)
                        }
                        Button(enabled = !modelDownloading && !modelReady, onClick = {
                            modelDownloading = true
                            scope.launch {
                                try { LocalModelDownloader(context).download { modelProgress = it }; modelReady = true; error = null }
                                catch (e: Exception) { error = e.message ?: "Не удалось загрузить модель." }
                                finally { modelDownloading = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (modelReady) "Модель загружена" else if (modelDownloading) "Загружаем модель…" else "Загрузить локальную модель")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (showSettings) {
                    AlertDialog(
                        onDismissRequest = { showSettings = false },
                        title = { Text("Подключение онлайн-ИИ") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text("Совместимый с OpenAI API адрес должен оканчиваться на /v1. Ключ хранится только в памяти приложения на время работы.", fontSize = 12.sp, color = Muted)
                                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Адрес API") }, singleLine = true)
                                OutlinedTextField(model, { model = it }, label = { Text("Название модели") }, singleLine = true)
                                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API-ключ") }, singleLine = true)
                            }
                        },
                        confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } },
                        dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Закрыть") } }
                    )
                }
                Spacer(Modifier.height(14.dp))
                if (messages.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("✳", color = Accent, fontSize = 38.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("Чем займёмся?", color = MainText, fontSize = 21.sp, fontWeight = FontWeight.Medium)
                            Text(if (mode == AiMode.ONLINE) "Подключи совместимый API в настройках" else "Локальная модель будет работать без интернета", color = Muted, fontSize = 12.sp)
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(messages) { MessageBubble(it) }
                        if (busy) item { Text("Open AI думает…", color = Muted, fontSize = 12.sp) }
                    }
                }
                error?.let { Text(it, color = Color(0xFFFF9A9A), fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = MainText, fontSize = 14.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                        decorationBox = { inner -> Box { if (draft.isEmpty()) Text("Напиши сообщение…", color = Muted, fontSize = 14.sp); inner() } }
                    )
                    IconButton(enabled = draft.isNotBlank() && !busy, onClick = {
                        val prompt = draft.trim()
                        if (prompt.isNotEmpty()) {
                            messages.add(ChatMessage(prompt, true)); draft = ""; error = null; busy = true
                            scope.launch {
                                try {
                                    val backend: AiBackend = if (mode == AiMode.ONLINE) OpenAiCompatibleBackend(endpoint, apiKey, model) else LocalBackend(context)
                                    val answer = backend.reply(messages.toList())
                                    messages.add(ChatMessage(answer, false))
                                } catch (e: Exception) {
                                    error = e.message ?: "Не удалось получить ответ."
                                } finally { busy = false }
                            }
                        }
                    }) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить", tint = if (draft.isNotBlank() && !busy) Accent else Muted) }
                }
                Spacer(Modifier.height(6.dp))
                Text(if (mode == AiMode.ONLINE) "ONLINE · совместимый API" else "LOCAL · llama.cpp на устройстве", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.height(43.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = if (selected) Color(0xFF34303F) else Color.Transparent, contentColor = if (selected) Accent else Muted), elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
        Box(Modifier.widthIn(max = 300.dp).background(if (message.fromUser) Color(0xFF302B3A) else Panel, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(message.text, color = MainText, fontSize = 14.sp)
        }
    }
}
