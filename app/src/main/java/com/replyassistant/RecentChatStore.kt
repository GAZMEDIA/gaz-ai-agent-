package com.replyassistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The chats the user opened recently, kept only on this phone and forgotten after a week. */
object RecentChatStore {
    private const val FILE = "gaz_ai_recent_chat"
    private const val MAX_CHATS = 15
    private const val WEEK = 7 * 24 * 60 * 60 * 1000L
    private const val REPLY_AGE = 6 * 60 * 60 * 1000L

    data class Chat(val app: String, val title: String, val transcript: String, val savedAt: Long) {
        val name get() = title.ifBlank { "Someone" } + " on " + app
    }

    @Synchronized
    fun save(c: Context, app: String, title: String, transcript: String) {
        val chat = Chat(app, title, transcript, System.currentTimeMillis())
        val keep = if (Prefs.rememberChats(c)) all(c).filterNot { it.app == app && it.title == title } else emptyList()
        val json = JSONArray()
        (listOf(chat) + keep).take(MAX_CHATS).forEach {
            json.put(JSONObject().put("app", it.app).put("title", it.title).put("transcript", it.transcript).put("at", it.savedAt))
        }
        prefs(c).edit().clear().putString("chats", json.toString()).apply()
    }

    /** Newest first. */
    @Synchronized
    fun all(c: Context): List<Chat> {
        val json = JSONArray(prefs(c).getString("chats", "[]"))
        return (0 until json.length()).map { json.getJSONObject(it) }
            .map { Chat(it.getString("app"), it.getString("title"), it.getString("transcript"), it.getLong("at")) }
            .filter { System.currentTimeMillis() - it.savedAt <= WEEK }
    }

    /** The chat the keyboard should reply to, if it was open recently enough. */
    fun latest(c: Context) = all(c).firstOrNull()?.takeIf { System.currentTimeMillis() - it.savedAt <= REPLY_AGE }

    /** Chats named in [question] first, then the newest, cut to [maxChars]. */
    fun forFriend(c: Context, question: String, maxChats: Int, maxChars: Int): String {
        val q = question.lowercase()
        val picked = all(c).sortedByDescending { chat ->
            chat.title.lowercase().split(" ").any { it.length > 2 && Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(q) }
        }.take(maxChats)
        if (picked.isEmpty()) return ""
        val each = maxChars / picked.size
        return picked.joinToString("\n\n") { "[" + it.name + "]\n" + it.transcript.takeLast(each) }
    }

    @Synchronized
    fun clear(c: Context) { prefs(c).edit().clear().apply() }

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
