package com.openstudio.mobile

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val HubPanel = Color(0xFF191B20)
private val HubText = Color(0xFFF3F3F5)
private val HubMuted = Color(0xFF9699A3)
private val HubAccent = Color(0xFFB7A7FF)

@Composable
fun WorkspaceHubScreen(
    tab: String,
    messages: List<ChatMessage>,
    apiBase: String,
    apiKey: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var projectName by remember { mutableStateOf("Мой проект") }
    var fileName by remember { mutableStateOf("main.kt") }
    var code by remember { mutableStateOf("// Начни писать код здесь\n") }
    var prompt by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var imported by remember { mutableStateOf<List<String>>(emptyList()) }
    var imageBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) {
                uris.map { uri -> copyIntoWorkspace(context, uri) }
            }
            imported = imported + names
            status = "Добавлено файлов: ${names.size}"
        }
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { exportZip(context, uri) } }
                .onSuccess { status = "ZIP-архив сохранён" }
                .onFailure { status = "Не удалось создать ZIP: ${it.message}" }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { exportPdf(context, uri, projectName, code) } }
                .onSuccess { status = "PDF-документ сохранён" }
                .onFailure { status = "Не удалось создать PDF: ${it.message}" }
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tab, color = HubText, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
        when (tab) {
            "Проекты" -> {
                Text("Создавай небольшие проекты и редактируй файлы прямо на телефоне.", color = HubMuted, fontSize = 12.sp)
                OutlinedTextField(projectName, { projectName = it }, label = { Text("Название проекта") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(fileName, { fileName = it }, label = { Text("Имя файла") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(code, { code = it }, label = { Text("Редактор кода") }, modifier = Modifier.fillMaxWidth().weight(1f), minLines = 8)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            runCatching { withContext(Dispatchers.IO) {
                                val dir = File(context.filesDir, "projects/${safeName(projectName)}").apply { mkdirs() }
                                File(dir, safeName(fileName)).writeText(code)
                            } }.onSuccess { status = "Проект сохранён в памяти приложения" }
                                .onFailure { status = "Ошибка сохранения: ${it.message}" }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Сохранить") }
                    OutlinedButton(onClick = { zipLauncher.launch("${safeName(projectName)}.zip") }, modifier = Modifier.weight(1f)) { Text("Экспорт ZIP") }
                }
            }
            "Файлы" -> {
                Text("Импортируй документы и архивы или создай PDF с заметками проекта.", color = HubMuted, fontSize = 12.sp)
                Button(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Импортировать файлы") }
                OutlinedButton(onClick = { pdfLauncher.launch("Open-Studio-notes.pdf") }, modifier = Modifier.fillMaxWidth()) { Text("Создать PDF из текущего кода") }
                Text("Файлы в рабочей области", color = HubText, fontWeight = FontWeight.SemiBold)
                LazyColumn(Modifier.weight(1f)) {
                    items(imported) { name -> Text("• $name", color = HubMuted, modifier = Modifier.padding(vertical = 5.dp)) }
                    if (imported.isEmpty()) item { Text("Пока нет импортированных файлов.", color = HubMuted) }
                }
            }
            "Изображения" -> {
                Text("Генерация изображений через совместимый API. Нужен онлайн-доступ и поддержка image generation у провайдера.", color = HubMuted, fontSize = 12.sp)
                OutlinedTextField(prompt, { prompt = it }, label = { Text("Опиши изображение") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Button(enabled = prompt.isNotBlank() && apiKey.isNotBlank(), onClick = {
                    status = "Отправляем запрос на генерацию…"
                    scope.launch {
                        runCatching { generateImage(apiBase, apiKey, prompt) }
                            .onSuccess { bytes ->
                                imageBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                status = if (imageBitmap != null) "Изображение получено" else "Не удалось прочитать изображение"
                            }
                            .onFailure { status = "Генерация не удалась: ${it.message}" }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Сгенерировать") }
                imageBitmap?.let { bitmap ->
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Сгенерированное изображение",
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } ?: Spacer(Modifier.weight(1f))
            }
            "История" -> {
                Text("Сообщения текущего диалога. История сбрасывается при закрытии приложения в этой версии.", color = HubMuted, fontSize = 12.sp)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(messages) { m ->
                        Column(Modifier.fillMaxWidth().background(HubPanel, RoundedCornerShape(12.dp)).padding(12.dp)) {
                            Text(if (m.fromUser) "Вы" else "Open Studio", color = HubAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(m.text, color = HubText, fontSize = 13.sp)
                        }
                    }
                    if (messages.isEmpty()) item { Text("История пока пуста.", color = HubMuted) }
                }
            }
        }
        if (status.isNotBlank()) Text(status, color = HubAccent, fontSize = 12.sp)
    }
}

private fun safeName(value: String): String = value.trim().replace(Regex("[^A-Za-zА-Яа-я0-9._-]"), "_").take(60).ifBlank { "project" }

private fun copyIntoWorkspace(context: Context, uri: Uri): String {
    val name = uri.lastPathSegment?.substringAfterLast('/')?.take(100)?.ifBlank { "imported_file" } ?: "imported_file"
    val dir = File(context.filesDir, "workspace/imports").apply { mkdirs() }
    val target = File(dir, name)
    context.contentResolver.openInputStream(uri).use { input ->
        requireNotNull(input) { "Не удалось открыть выбранный файл" }.use { source -> target.outputStream().use { source.copyTo(it) } }
    }
    return name
}

private fun exportZip(context: Context, uri: Uri) {
    val dir = File(context.filesDir, "projects")
    context.contentResolver.openOutputStream(uri).use { output ->
        requireNotNull(output) { "Не удалось открыть файл для записи" }.use { stream ->
            ZipOutputStream(stream).use { zip ->
                if (dir.exists()) dir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val relative = file.relativeTo(dir).invariantSeparatorsPath
                    zip.putNextEntry(ZipEntry(relative))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                val imports = File(context.filesDir, "workspace/imports")
                if (imports.exists()) imports.listFiles()?.filter { it.isFile }?.forEach { file ->
                    zip.putNextEntry(ZipEntry("imports/${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}

private fun exportPdf(context: Context, uri: Uri, title: String, content: String) {
    val document = PdfDocument()
    val paint = Paint().apply { textSize = 11f; color = android.graphics.Color.BLACK }
    val lines = (listOf(title, "") + content.lines()).flatMap { line ->
        if (line.length <= 88) listOf(line) else line.chunked(88)
    }
    var pageNumber = 1
    var index = 0
    while (index < lines.size) {
        val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber++).create())
        var y = 48f
        while (index < lines.size && y < 800f) {
            page.canvas.drawText(lines[index].take(100), 40f, y, paint)
            y += 16f
            index++
        }
        document.finishPage(page)
    }
    context.contentResolver.openOutputStream(uri).use { out -> requireNotNull(out).use { document.writeTo(it) } }
    document.close()
}

private suspend fun generateImage(baseUrl: String, apiKey: String, prompt: String): ByteArray = withContext(Dispatchers.IO) {
    require(baseUrl.startsWith("https://")) { "Для генерации нужен HTTPS-адрес API." }
    val body = JSONObject().put("model", "dall-e-3").put("prompt", prompt).put("size", "1024x1024").put("response_format", "b64_json").toString()
    val request = Request.Builder().url(baseUrl.trimEnd('/') + "/images/generations")
        .header("Authorization", "Bearer $apiKey")
        .post(body.toRequestBody("application/json".toMediaType())).build()
    OkHttpClient().newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}: $text")
        val encoded = JSONObject(text).getJSONArray("data").getJSONObject(0).optString("b64_json")
        require(encoded.isNotBlank()) { "Провайдер не вернул изображение в формате base64." }
        android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
    }
}
