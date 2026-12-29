package com.replyassistant

import android.content.Context
import org.json.JSONArray

/** The user's own recent messages, kept on this phone, so replies can sound like them. */
object VoiceStore {
    private const val MAX = 80
    private fun sp(c: Context) = c.getSharedPreferences("gaz_ai_voice", Context.MODE_PRIVATE)

    private fun all(c: Context): List<String> {
        val json = JSONArray(sp(c).getString("lines", "[]"))
        return (0 until json.length()).map { json.getString(it) }
    }

    fun learn(c: Context, mine: List<String>) {
        if (!Prefs.rememberChats(c)) return
        val old = all(c)
        val new = FriendText.mergeSamples(old, mine, MAX)
        if (new != old) sp(c).edit().putString("lines", JSONArray(new).toString()).apply()
    }

    /** The newest examples that fit, one per line. */
    fun examples(c: Context, maxChars: Int): String {
        var used = 0
        return all(c).asReversed().takeWhile { used += it.length + 3; used <= maxChars }.reversed().joinToString("\n") { "- $it" }
    }

    fun clear(c: Context) { sp(c).edit().clear().apply() }
}
