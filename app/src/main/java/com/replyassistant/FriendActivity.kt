package com.replyassistant

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.replyassistant.Ui.button
import com.replyassistant.Ui.header
import com.replyassistant.Ui.px

/** The home screen: talk with GAZ like a friend. */
class FriendActivity : Activity() {
    private lateinit var view: TalkView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val talk = Talk.main(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.PAPER); fitsSystemWindows = true
        }
        root.addView(header(
            "GAZ",
            button("Clear") { confirmClear(talk) },
            button("My plan") { startActivity(Intent(this, PlanActivity::class.java)) },
            button("Settings") { startActivity(Intent(this, MainActivity::class.java)) },
        ))
        view = TalkView(this, talk, small = false, onUse = null, onCopy = ::copy, onPlanned = ::askForNotifications)
        root.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        val input = EditText(this).apply {
            hint = "Tell GAZ anything"; maxLines = 5; textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = Ui.rounded(Color.WHITE, px(22)); setPadding(px(16), px(10), px(16), px(10))
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.BOTTOM; setPadding(px(12), px(6), px(12), px(10))
            addView(input, LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Send", filled = true) {
                if (talk.state == Talk.State.IDLE && input.text.isNotBlank()) { val t = input.text.toString(); input.setText(""); talk.say(t) }
            }, LinearLayout.LayoutParams(-2, px(44)).apply { marginStart = px(8) })
        })
        setContentView(root)
    }

    override fun onResume() { super.onResume(); view.render() }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("GAZ", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    private fun confirmClear(talk: Talk) {
        if (talk.state != Talk.State.IDLE) return
        AlertDialog.Builder(this).setMessage("Clear your conversation with GAZ? What GAZ remembers about you stays in Settings.")
            .setPositiveButton("Clear") { _, _ -> talk.clear() }.setNegativeButton("Keep", null).show()
    }

    private fun askForNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }
}
