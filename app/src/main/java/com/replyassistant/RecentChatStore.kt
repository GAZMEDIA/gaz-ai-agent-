package com.replyassistant

import android.content.Context

/** Last visible conversation context, shared locally between the accessibility helper and keyboard. */
object RecentChatStore {
    private const val FILE = "gaz_ai_recent_chat"
    fun save(context: Context, app: String, title: String, transcript: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("app", app).putString("title", title).putString("transcript", transcript)
            .putLong("saved_at", System.currentTimeMillis()).apply()
    }
    fun app(context: Context) = prefs(context).getString("app", "messaging") ?: "messaging"
    fun title(context: Context) = prefs(context).getString("title", "") ?: ""
    fun transcript(context: Context): String {
        val p = prefs(context)
        val age = System.currentTimeMillis() - p.getLong("saved_at", 0L)
        return if (age <= 6 * 60 * 60 * 1000L) p.getString("transcript", "") ?: "" else ""
    }
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}