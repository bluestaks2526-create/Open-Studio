package com.openstudio.mobile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** JNI bridge to the llama.cpp CPU runtime. */
object LocalLlama {
    init { System.loadLibrary("openstudio_llama") }

    @JvmStatic private external fun nativeLoadModel(path: String): Long
    @JvmStatic private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    @JvmStatic private external fun nativeRelease(handle: Long)

    @Volatile private var loadedPath: String? = null
    @Volatile private var handle: Long = 0L

    @Synchronized private fun ensureLoaded(file: File): Long {
        check(file.exists() && file.length() > 500_000_000L) { "Сначала загрузи локальную модель Qwen." }
        if (handle != 0L && loadedPath == file.absolutePath) return handle
        if (handle != 0L) nativeRelease(handle)
        handle = nativeLoadModel(file.absolutePath)
        check(handle != 0L) { "Не удалось загрузить локальную модель." }
        loadedPath = file.absolutePath
        return handle
    }

    suspend fun generate(file: File, prompt: String): String = withContext(Dispatchers.Default) {
        val modelHandle = ensureLoaded(file)
        nativeGenerate(modelHandle, prompt, 256).trim()
            .ifBlank { "Модель не вернула текст. Попробуй переформулировать запрос." }
    }
}

class LocalBackend(context: Context) : AiBackend {
    private val modelFile = LocalModelDownloader(context).modelFile()

    override suspend fun reply(messages: List<ChatMessage>): String {
        val prompt = buildString {
            append("<|im_start|>system\nТы Open AI — помощник внутри Open Studio. Отвечай на русском языке ясно и полезно.\n<|im_end|>\n")
            messages.takeLast(12).forEach { message ->
                append(if (message.fromUser) "<|im_start|>user\n" else "<|im_start|>assistant\n")
                append(message.text)
                append("\n<|im_end|>\n")
            }
            append("<|im_start|>assistant\n")
        }
        return LocalLlama.generate(modelFile, prompt)
    }
}
