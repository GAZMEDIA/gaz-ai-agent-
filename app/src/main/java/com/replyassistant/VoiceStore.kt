package com.replyassistant

import android.content.Context
import org.json.JSONArray

/** The user's own recent messages, kept on this phone, so replies can sound like them. */
object VoiceStore {
    private const val MAX = 80
    private fun sp(c: Context) = c.getSharedPreferences("gaz_ai_voice", Context.MODE_PRIVATE)

    private fun all(c: Context, key: String = "lines"): List<String> {
        val json = JSONArray(sp(c).getString(key, "[]"))
        return (0 until json.length()).map { json.getString(it) }
    }

    fun learn(c: Context, mine: List<String>) {
        if (!Prefs.rememberChats(c)) return
        val old = all(c)
        val new = FriendText.mergeSamples(old, mine - all(c, "by_gaz").toSet(), MAX)
        if (new != old) sp(c).edit().putString("lines", JSONArray(new).toString()).apply()
    }

    /** Remembers a message GAZ wrote, so it doesn't learn the user's style from itself. */
    fun wroteByGaz(c: Context, text: String) {
        val json = JSONArray((all(c, "by_gaz") + text.trim()).distinct().takeLast(MAX))
        sp(c).edit().putString("by_gaz", json.toString()).apply()
    }

    /** The newest examples that fit, one per line. */
    fun examples(c: Context, maxChars: Int): String {
        var used = 0
        return all(c).asReversed().takeWhile { used += it.length + 3; used <= maxChars }.reversed().joinToString("\n") { "- $it" }
    }

    fun clear(c: Context) { sp(c).edit().clear().apply() }
}
