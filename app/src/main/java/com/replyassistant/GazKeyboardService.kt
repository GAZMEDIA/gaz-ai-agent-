package com.replyassistant

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * GAZ AI system keyboard. AI suggestions are inserted into the active field;
 * the keyboard never sends a message on the user's behalf.
 */
class GazKeyboardService : InputMethodService() {
    private val main = Handler(Looper.getMainLooper())
    private var suggestion = ""
    private var busy = false
    private lateinit var status: TextView
    private lateinit var aiRow: LinearLayout
    private var shift = false
    private var aiMode = false

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        suggestion = ""
        busy = false
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshAiAvailability(info)
    }

    private fun isPassword(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: 0
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) ||
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun buildKeyboard(): View {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(5), px(6), px(5), px(8))
            setBackgroundColor(Color.rgb(27, 30, 38))
        }
        val brand = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        brand.addView(TextView(this).apply {
            text = "GAZ AI"; textSize = 17f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); setPadding(px(8), px(5), px(10), px(5))
        }, LinearLayout.LayoutParams(0, px(38), 1f))
        brand.addView(actionButton("AI / ABC") { aiMode = !aiMode; renderMode() }, LinearLayout.LayoutParams(px(76), px(38)))
        brand.addView(actionButton("🎙") { startVoiceInput() }, LinearLayout.LayoutParams(px(48), px(38)))
        brand.addView(actionButton("⚙") { launchSettings() }, LinearLayout.LayoutParams(px(44), px(38)))
        root.addView(brand)

        aiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        root.addView(aiRow, LinearLayout.LayoutParams(-1, px(42)))
        status = TextView(this).apply {
            text = "AI reply suggestions appear here"
            textSize = 12f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER_VERTICAL
            setPadding(px(10), 0, px(10), 0); maxLines = 2
        }
        root.addView(status, LinearLayout.LayoutParams(-1, px(34)))

        val rows = listOf("qwertyuiop", "asdfghjkl", "⇧zxcvbnm⌫")
        rows.forEachIndexed { index, letters ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            letters.forEach { ch ->
                val label = if (ch == '⇧') "⇧" else if (ch == '⌫') "⌫" else if (shift) ch.uppercaseChar().toString() else ch.toString()
                val button = keyButton(label) {
                    when (ch) {
                        '⇧' -> { shift = !shift; status.text = if (shift) "Shift on" else " " }
                        '⌫' -> currentInputConnection?.deleteSurroundingText(1, 0)
                        else -> {
                            val value = if (shift) ch.uppercaseChar().toString() else ch.toString()
                            currentInputConnection?.commitText(value, 1)
                            if (shift) shift = false
                        }
                    }
                }
                val weight = if (index == 2 && (ch == '⇧' || ch == '⌫')) 1.35f else 1f
                row.addView(button, LinearLayout.LayoutParams(0, px(46), weight).apply {
                    setMargins(px(2), px(3), px(2), px(3))
                })
            }
            root.addView(row)
        }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        bottom.addView(keyButton("?123") { Toast.makeText(this@GazKeyboardService, "Number layout coming next", Toast.LENGTH_SHORT).show() }, LinearLayout.LayoutParams(px(55), px(45)))
        bottom.addView(keyButton(",") { currentInputConnection?.commitText(",", 1) }, LinearLayout.LayoutParams(px(42), px(45)))
        bottom.addView(keyButton("English") { currentInputConnection?.commitText(" ", 1) }, LinearLayout.LayoutParams(0, px(45), 1f))
        bottom.addView(keyButton(".") { currentInputConnection?.commitText(".", 1) }, LinearLayout.LayoutParams(px(42), px(45)))
        bottom.addView(keyButton("↵") { currentInputConnection?.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER)); currentInputConnection?.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER)) }, LinearLayout.LayoutParams(px(55), px(45)))
        root.addView(bottom)
        refreshAiAvailability(currentInputEditorInfo)
        return root
    }

    private fun refreshAiAvailability(info: EditorInfo?) {
        if (!::status.isInitialized || !::aiRow.isInitialized) return
        aiRow.removeAllViews()
        if (isPassword(info)) {
            status.text = "AI features are disabled in password fields."
            return
        }
        status.text = "Ask GAZ AI to write in your style"
        aiRow.addView(actionButton("✨ Reply") { generate("reply") }, LinearLayout.LayoutParams(0, -1, 1f))
        aiRow.addView(actionButton("✍ Improve") { generate("improve") }, LinearLayout.LayoutParams(0, -1, 1f))
        aiRow.addView(actionButton("❤️ Warm") { generate("warm") }, LinearLayout.LayoutParams(0, -1, 1f))
        aiRow.addView(actionButton("↻ Shorter") { generate("shorter") }, LinearLayout.LayoutParams(0, -1, 1f))
    }

    private fun renderMode() {\n        if (!::status.isInitialized) return\n        status.text = if (aiMode) "AI assistant mode — choose a tool above, then insert your result" else "Typing mode — use the keyboard normally; AI tools are above"\n        aiRow.visibility = if (aiMode) View.VISIBLE else View.VISIBLE\n    }\n\n    private fun startVoiceInput() {\n        if (isPassword(currentInputEditorInfo)) return\n        val intent = android.content.Intent(this, VoiceInputActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)\n        startActivity(intent)\n    }\n\n    private fun generate(mode: String) {
        if (busy) return
        val key = Prefs.apiKey(this)
        if (key.isBlank()) {
            status.text = "Add your AI provider key in GAZ AI settings."
            Toast.makeText(this, "Set up your AI key in GAZ AI first", Toast.LENGTH_LONG).show()
            return
        }
        val conn = currentInputConnection ?: return
        val draft = conn.getTextBeforeCursor(1200, 0)?.toString().orEmpty()
        val transcript = RecentChatStore.transcript(this)
        if (mode == "reply" && transcript.isBlank()) {
            status.text = "Open a supported chat first so GAZ AI can read the visible conversation, or type/paste the context."
            return
        }
        val app = RecentChatStore.app(this)
        val title = RecentChatStore.title(this)
        val about = Prefs.aboutMe(this)
        val prompt = when (mode) {
            "improve" -> "Rewrite this draft naturally, preserving its meaning and facts: $draft"
            "warm" -> "Write a warm, friendly version of this draft or reply. Preserve facts: ${draft.ifBlank { transcript }}"
            "shorter" -> "Make this message shorter and natural without losing its meaning: $draft"
            else -> ""
        }
        busy = true
        status.text = "GAZ AI is thinking…"
        thread {
            val result = try {
                val content = if (mode == "reply") transcript else prompt
                val reply = AiClient.suggestReply(
                    Prefs.apiUrl(this), key, Prefs.model(this), app, title, about,
                    content, null
                ) { Prefs.saveModel(this, it) }
                Result.success(reply)
            } catch (e: Exception) { Result.failure<String>(e) }
            main.post {
                busy = false
                result.onSuccess {
                    suggestion = it
                    status.text = it
                    val use = actionButton("Insert reply ✓") {
                        currentInputConnection?.commitText(suggestion, 1)
                        status.text = "Inserted. Review before sending."
                    }
                    aiRow.addView(use, 0, LinearLayout.LayoutParams(0, -1, 1.3f))
                }
                result.onFailure { status.text = "AI error: ${it.message}" }
            }
        }
    }

    private fun launchSettings() {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun actionButton(label: String, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 11f
        setTextColor(Color.WHITE)
        background = rounded(Color.rgb(55, 65, 82))
        setPadding(2, 0, 2, 0)
        setOnClickListener { click() }
    }

    private fun keyButton(label: String, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = if (label.length > 1) 12f else 18f
        setTextColor(Color.WHITE)
        background = rounded(if (label == "English") Color.rgb(65, 77, 98) else Color.rgb(65, 70, 82))
        setPadding(0, 0, 0, 0)
        setOnClickListener { click() }
    }

    companion object {\n        @Volatile private var activeKeyboard: GazKeyboardService? = null\n        fun insertVoiceText(text: String) { activeKeyboard?.currentInputConnection?.commitText(text, 1) }\n    }\n\n    override fun onWindowShown() { super.onWindowShown(); activeKeyboard = this }\n    override fun onWindowHidden() { if (activeKeyboard === this) activeKeyboard = null; super.onWindowHidden() }\n\n    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = 8f
    }
}
