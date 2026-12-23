package com.openstudio.mobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ChatHistory {
    fun load(context: Context): List<ChatMessage> = runCatching {
        val raw = context.getSharedPreferences("open_studio", Context.MODE_PRIVATE).getString("chat_history", "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.let { ChatMessage(it.optString("text"), it.optBoolean("fromUser")) }
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, messages: List<ChatMessage>) {
        val array = JSONArray()
        messages.takeLast(300).forEach { array.put(JSONObject().put("text", it.text).put("fromUser", it.fromUser)) }
        context.getSharedPreferences("open_studio", Context.MODE_PRIVATE).edit().putString("chat_history", array.toString()).apply()
    }
}
