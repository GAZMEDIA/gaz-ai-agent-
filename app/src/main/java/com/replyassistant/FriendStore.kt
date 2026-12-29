package com.replyassistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The conversation with GAZ, kept on this phone. */
object FriendStore {
    private const val MAX_TURNS = 80
    private fun sp(c: Context) = c.getSharedPreferences("gaz_ai_friend", Context.MODE_PRIVATE)

    @Synchronized
    fun turns(c: Context): List<Turn> {
        val json = JSONArray(sp(c).getString("turns", "[]"))
        return (0 until json.length()).map { json.getJSONObject(it) }.map {
            Turn(it.getBoolean("me"), it.getString("text"), PlanStore.fromJson(it.getJSONArray("plans")), it.optString("reply").ifBlank { null })
        }
    }

    @Synchronized
    fun add(c: Context, turn: Turn) {
        val json = JSONArray()
        (turns(c) + turn).takeLast(MAX_TURNS).forEach {
            json.put(JSONObject().put("me", it.fromUser).put("text", it.text).put("plans", PlanStore.toJson(it.plans)).put("reply", it.reply.orEmpty()))
        }
        sp(c).edit().putString("turns", json.toString()).apply()
    }

    @Synchronized
    fun clear(c: Context) { sp(c).edit().clear().apply() }
}
