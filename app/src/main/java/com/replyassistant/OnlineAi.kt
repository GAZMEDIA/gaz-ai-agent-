package com.replyassistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Optional online AI (Groq). Only used after the user switches it on and saves their own key. */
object OnlineAi {
    private const val URL_CHAT = "https://api.groq.com/openai/v1/chat/completions"

    // Tried in order, so the app keeps working when a model is retired.
    private val MODELS = listOf("openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b")

    // Groq's own web search only works with these.
    private val SEARCH_MODELS = MODELS.filter { it.startsWith("openai/gpt-oss") }

    /** The online AI can't answer right now, but the phone's own AI still could. */
    class Unavailable(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun answer(c: Context, system: String, turns: List<Turn>, search: Boolean): String {
        var problem = Unavailable("The online AI models have changed. GAZ AI needs an update, or switch to the offline AI.")
        for (model in if (search) SEARCH_MODELS else MODELS) {
            try { chat(Prefs.apiKey(c), model, system, turns, search)?.let { return it } }
            catch (e: Unavailable) {
                problem = e
                if (e.cause is IOException) break // no internet, so the other models won't work either
            }
        }
        throw problem
    }

    /** Null when this model no longer exists. */
    private fun chat(key: String, model: String, system: String, turns: List<Turn>, search: Boolean): String? {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.forEach { messages.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("model", model).put("messages", messages)
            .put("max_completion_tokens", 2000).put("temperature", 0.8)
        if (model.startsWith("openai/gpt-oss")) body.put("reasoning_effort", "low")
        if (search) body.put("tools", JSONArray().put(JSONObject().put("type", "browser_search"))).put("tool_choice", "required")

        val conn = (URL(URL_CHAT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 10000; readTimeout = 60000; doOutput = true
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return when {
                code in 200..299 -> JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                code == 404 || "model_not_found" in text || "model_decommissioned" in text -> null
                code == 401 -> throw IllegalStateException("Your Groq key isn't valid. Paste a new one in GAZ AI settings.")
                code == 429 || code == 413 -> throw Unavailable("The free online limit is used up for now. Try again in a minute.")
                else -> throw Unavailable("The online AI had a problem (error $code). Try again.")
            }
        } catch (e: IOException) {
            throw Unavailable("Couldn't reach the online AI. Check your internet.", e)
        } finally { conn.disconnect() }
    }
}
