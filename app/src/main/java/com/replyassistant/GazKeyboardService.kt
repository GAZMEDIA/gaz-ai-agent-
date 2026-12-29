package com.replyassistant

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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

/**
 * GAZ AI system keyboard. AI suggestions are inserted into the active field;
 * the keyboard never sends a message on the user's behalf.
 */
class GazKeyboardService : InputMethodService() {
    @Volatile private var fieldId = 0 // changes with each text box and request; also read by the AI worker
    private var useButton: Button? = null
    private var busy = false
    private lateinit var status: TextView
    private lateinit var aiRow: LinearLayout
    private var shift = false
    private var aiMode = false

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        fieldId++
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
        aiRow.removeAllViews(); useButton = null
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

    private fun renderMode() {
        if (!::status.isInitialized) return
        status.text = if (aiMode) "AI assistant mode — choose a tool above, then insert your result" else "Typing mode — use the keyboard normally; AI tools are above"
        aiRow.visibility = if (aiMode) View.VISIBLE else View.GONE
    }

    private fun startVoiceInput() {
        if (isPassword(currentInputEditorInfo)) return
        val intent = android.content.Intent(this, VoiceInputActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun generate(mode: String) {
        if (busy) return
        Brain.notReady(this)?.let { status.text = it; return }
        val conn = currentInputConnection ?: return
        val draft = conn.getTextBeforeCursor(1200, 0)?.toString().orEmpty()
        val about = Prefs.aboutMe(this)
        val voice = VoiceStore.examples(this, 700)
        val system: String
        val turns: List<Turn>
        if (mode == "reply") {
            val chat = RecentChatStore.latest(this)
            if (chat == null) { status.text = "Open a chat first so GAZ can read it."; return }
            system = AiClient.replyPrompt(chat.app, chat.title, about, voice)
            turns = AiClient.replyTurn(chat.transcript, null)
        } else {
            if (draft.isBlank()) { status.text = "Type your message first, then tap this."; return }
            val how = when (mode) { "warm" -> "Make it warmer and friendlier"; "shorter" -> "Make it shorter"; else -> "Make it clearer and more natural" }
            system = AiClient.rewritePrompt(about, voice)
            turns = listOf(Turn(true, "$how:\n$draft"))
        }
        busy = true; status.text = "GAZ is thinking…"
        val field = ++fieldId
        Brain.ask(this, system, turns, stillWanted = { field == fieldId }) { result ->
            if (field != fieldId) return@ask // the user moved to another text box
            busy = false
            result.onSuccess {
                val text = FriendText.cleanReply(it)
                status.text = text
                useButton?.let { old -> aiRow.removeView(old) }
                useButton = actionButton(if (mode == "reply") "Insert reply ✓" else "Use this ✓") { use(text, if (mode == "reply") "" else draft) }
                aiRow.addView(useButton, 0, LinearLayout.LayoutParams(0, -1, 1.3f))
            }
            result.onFailure { status.text = it.message }
        }
    }

    /** Puts [text] in the message box, in place of [draft] if that is still there. */
    private fun use(text: String, draft: String) {
        val conn = currentInputConnection ?: return
        if (draft.isNotEmpty() && conn.getTextBeforeCursor(draft.length, 0)?.toString() != draft) {
            status.text = "Your message changed. Tap the button again."; return
        }
        conn.beginBatchEdit()
        conn.deleteSurroundingText(draft.length, 0)
        conn.commitText(text, 1)
        conn.endBatchEdit()
        useButton?.let { aiRow.removeView(it) }; useButton = null
        status.text = "Done. Check it before you send."
    }

    private fun launchSettings() {
        startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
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

    companion object {
        @Volatile private var activeKeyboard: GazKeyboardService? = null
        fun insertVoiceText(text: String) { activeKeyboard?.currentInputConnection?.commitText(text, 1) }
    }

    override fun onWindowShown() { super.onWindowShown(); activeKeyboard = this }
    override fun onWindowHidden() { if (activeKeyboard === this) activeKeyboard = null; super.onWindowHidden() }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = 8f
    }
}
