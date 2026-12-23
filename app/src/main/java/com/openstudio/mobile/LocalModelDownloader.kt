package com.openstudio.mobile

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Downloads the Qwen GGUF model. Downloading is separate from running inference. */
class LocalModelDownloader(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun modelFile(): File {
        val fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        val directory = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads")
        return File(directory, fileName)
    }

    suspend fun download(onProgress: (Int?) -> Unit): File = withContext(Dispatchers.IO) {
        val fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        val directory = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(appContext.filesDir, "downloads").apply { mkdirs() }
        val destination = File(directory, fileName)
        if (destination.exists() && destination.length() > 500_000_000L) { onProgress(100); return@withContext destination }
        val request = DownloadManager.Request(Uri.parse("https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"))
            .setTitle("Open Studio · локальная модель")
            .setDescription("Qwen2.5 1.5B Instruct · Q4_K_M")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, fileName)
        val id = manager.enqueue(request)
        try {
            while (true) {
                val cursor = manager.query(DownloadManager.Query().setFilterById(id))
                var status = DownloadManager.STATUS_FAILED
                var reason = 0
                var percent: Int? = null
                cursor?.use {
                    if (it.moveToFirst()) {
                        status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        if (total > 0L) percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                    }
                }
                onProgress(percent)
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        if (!destination.exists() || destination.length() < 500_000_000L) throw IllegalStateException("Файл модели загружен не полностью.")
                        onProgress(100)
                        return@withContext destination
                    }
                    DownloadManager.STATUS_FAILED -> throw IllegalStateException("Загрузка не удалась (код $reason). Проверь интернет и свободное место.")
                }
                delay(800)
            }
            @Suppress("UNREACHABLE_CODE")
            destination
        } catch (e: Exception) {
            manager.remove(id)
            throw e
        }
    }
}
