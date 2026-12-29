package com.replyassistant

import android.content.Context
import org.json.JSONArray

/** Things the user told GAZ about themselves. Kept on this phone; the user can delete each one. */
object MemoryStore {
    private const val MAX_FACTS = 60
    private fun sp(c: Context) = c.getSharedPreferences("gaz_ai_memory", Context.MODE_PRIVATE)

    fun all(c: Context): List<String> {
        val json = JSONArray(sp(c).getString("facts", "[]"))
        return (0 until json.length()).map { json.getString(it) }
    }

    fun add(c: Context, facts: List<String>) = store(c, (all(c) + facts).distinctBy { it.lowercase() }.takeLast(MAX_FACTS))
    fun remove(c: Context, fact: String) = store(c, all(c) - fact)

    private fun store(c: Context, facts: List<String>) { sp(c).edit().putString("facts", JSONArray(facts).toString()).apply() }
}
