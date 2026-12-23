package com.openstudio.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Shared contract for online and on-device inference engines. */
interface AiBackend {
    suspend fun reply(messages: List<ChatMessage>): String
}

class OpenAiCompatibleBackend(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String
) : AiBackend {
    private val client = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    override suspend fun reply(messages: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        require(baseUrl.startsWith("https://")) { "Для онлайн-подключения используй защищённый адрес HTTPS." }
        require(model.isNotBlank()) { "Укажи название модели в настройках." }
        val endpoint = baseUrl.trimEnd('/') + "/chat/completions"
        val apiMessages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", "Ты Open AI — помощник внутри Open Studio. Отвечай ясно и полезно."))
            messages.forEach { item ->
                put(JSONObject().put("role", if (item.fromUser) "user" else "assistant").put("content", item.text))
            }
        }
        val payload = JSONObject()
            .put("model", model)
            .put("messages", apiMessages)
            .put("temperature", 0.7)
        val request = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(body).optString("error", body) }.getOrDefault(body)
                throw IllegalStateException("Ошибка сервера (${response.code}): $detail")
            }
            val root = JSONObject(body)
            root.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Сервер вернул пустой ответ.")
        }
    }
}

/** Local inference adapter. JNI/llama.cpp runtime is added in the next implementation stage. */
class LocalBackend : AiBackend {
    override suspend fun reply(messages: List<ChatMessage>): String {
        throw IllegalStateException("Локальный движок ещё не встроен. Сейчас готовим сборку llama.cpp под Android и загрузку модели для твоего телефона.")
    }
}
