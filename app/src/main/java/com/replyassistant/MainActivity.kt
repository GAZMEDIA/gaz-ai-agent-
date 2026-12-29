package com.replyassistant

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.replyassistant.Ui.button
import com.replyassistant.Ui.header
import com.replyassistant.Ui.px
import java.io.File

/** Settings. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var downloadButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), 0, px(20), px(24)) }
        fun add(v: View, top: Int = 6) = col.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(top) })
        fun heading(t: String) = add(TextView(this).apply { text = t; textSize = 17f; setTextColor(Ui.INK) }, 22)
        fun note(t: String) = add(TextView(this).apply { text = t; textSize = 13f; setTextColor(Ui.MUTED) })
        fun check(t: String, on: Boolean) = CheckBox(this).apply { text = t; isChecked = on }.also { add(it) }

        status = TextView(this).apply { textSize = 14f; setTextColor(Ui.MUTED) }
        add(status, 0)

        heading("Let GAZ help in your chats")
        note("A small G bubble sits at the edge of your screen. It turns green when GAZ has a reply ready. Tap it to see the reply, tell GAZ what to change, or just talk. GAZ reads the chat you have open and never sends anything unless you tap Send.")
        add(button("Turn on the GAZ bubble and chat reading") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        add(button("Turn on GAZ AI keyboard") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
        val paused = check("Pause GAZ in my chats and hide the bubble", Prefs.paused(this))
        val remember = check("Remember chats I open for 7 days, and learn to write like me from my own messages", Prefs.rememberChats(this))
        add(button("Forget all chats now") { RecentChatStore.clear(this); VoiceStore.clear(this); toast("GAZ has forgotten your chats and writing style.") })

        heading("Smart online AI")
        note(
            "Much better at real conversation, and it can search the web. When this is on, what you tell GAZ, what it remembers " +
                "about you, your plan, samples of your own messages, and the chats it reads are sent over the internet to Groq, an AI company, including what " +
                "other people wrote to you. You need your own free key, which has a daily limit.",
        )
        val online = check("Use the smart online AI", Prefs.wantsOnline(this))
        val key = EditText(this).apply {
            hint = "Paste your Groq key (gsk_...)"; setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.apiKey(this@MainActivity))
        }
        add(key)
        add(button("Get a free key") {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"))) }
            catch (_: Exception) { toast("Open console.groq.com/keys in your browser.") }
        })

        heading("Offline AI on this phone")
        note("Private and works without internet, but it is a small AI: slower, simpler, and it can't search the web. About 557 MB; use Wi-Fi and keep 1.5 GB free. Gemma terms apply.")
        downloadButton = button("Download offline AI") { downloadModel() }
        add(downloadButton)

        heading("About you")
        note("Tell GAZ who you are and how you text. This is used for chat replies too, so leave out secrets.")
        val about = EditText(this).apply {
            hint = "E.g. I run a small business in Lagos. I text warm and playful, mix English and Pidgin."
            minLines = 3; setText(Prefs.aboutMe(this@MainActivity))
        }
        add(about)
        add(button("What GAZ remembers about me") { showMemories() })

        add(button("Save", filled = true) {
            if (online.isChecked && key.text.isBlank()) key.error = "Paste your key to use the online AI"
            Prefs.save(this, about.text.toString(), paused.isChecked, remember.isChecked, online.isChecked, key.text.toString())
            toast("Saved"); refreshStatus()
        }, 22)

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.PAPER); fitsSystemWindows = true
            addView(header("Settings", button("Back") { finish() }))
            addView(ScrollView(context).apply { addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f))
        })
    }

    private fun showMemories() {
        val facts = MemoryStore.all(this)
        val dialog = AlertDialog.Builder(this).setNegativeButton("Close", null)
        if (facts.isEmpty()) dialog.setMessage("Nothing yet. GAZ picks things up as you talk.")
        else dialog.setTitle("Tap one to make GAZ forget it").setItems(facts.toTypedArray()) { _, i ->
            MemoryStore.remove(this, facts[i]); toast("Forgotten"); showMemories()
        }
        dialog.show()
    }

    private fun downloadModel() {
        downloadButton.isEnabled = false; status.text = "Preparing the download…"
        Thread {
            try {
                ModelDownloader.download(this) { percent -> runOnUiThread { status.text = "Downloading offline AI: $percent%" } }
                runOnUiThread { refreshStatus() }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Download failed: " + e.message; downloadButton.isEnabled = true }
            }
        }.start()
    }

    override fun onResume() { super.onResume(); if (downloadButton.isEnabled) refreshStatus() }

    private fun refreshStatus() {
        val reading = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("$packageName/") == true
        val installed = Prefs.offlineModelPath(this)?.let { File(it).exists() } == true
        val ai = when { Prefs.online(this) -> "smart online AI"; installed -> "offline, on this phone"; else -> "not set up yet" }
        status.text = "GAZ's brain: $ai\nChat reading: " + if (reading) "on" else "off"
        downloadButton.isEnabled = true
        if (installed) downloadButton.text = "Offline AI installed"
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
