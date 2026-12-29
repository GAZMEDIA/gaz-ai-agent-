package com.replyassistant

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val FILE = "gaz_ai_settings"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun aboutMe(c: Context) = sp(c).getString("about_me", "") ?: ""
    fun paused(c: Context) = sp(c).getBoolean("paused", false)
    fun rememberChats(c: Context) = sp(c).getBoolean("remember_chats", true)
    fun offlineModelPath(c: Context) = sp(c).getString("offline_model_path", null)
    fun apiKey(c: Context) = sp(c).getString("api_key", "") ?: ""
    fun wantsOnline(c: Context) = sp(c).getBoolean("online", false)

    /** True only when the user switched the online AI on and saved a key. */
    fun online(c: Context) = wantsOnline(c) && apiKey(c).isNotBlank()

    fun save(c: Context, aboutMe: String, paused: Boolean, rememberChats: Boolean, online: Boolean, apiKey: String) {
        sp(c).edit().putString("about_me", aboutMe.trim()).putBoolean("paused", paused)
            .putBoolean("remember_chats", rememberChats).putBoolean("online", online)
            .putString("api_key", apiKey.trim()).apply()
    }

    fun listen(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) = sp(c).registerOnSharedPreferenceChangeListener(l)
    fun unlisten(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) = sp(c).unregisterOnSharedPreferenceChangeListener(l)

    fun setOfflineModelPath(c: Context, path: String) { sp(c).edit().putString("offline_model_path", path).apply() }
}
