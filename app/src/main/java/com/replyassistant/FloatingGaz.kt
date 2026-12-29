package com.replyassistant

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.replyassistant.Ui.button
import com.replyassistant.Ui.header
import com.replyassistant.Ui.px
import kotlin.math.abs

/** The small bubble at the edge of the screen, and the little chat window it opens over other apps. */
class FloatingGaz(
    private val service: Context,
    private val onOpen: () -> Talk,
    private val onUse: (String, Boolean) -> Unit,
    private val onCopy: (String) -> Unit,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var bubble: TextView? = null
    private var window: View? = null
    private val bubbleParams = params(service.px(48), service.px(48)).apply {
        gravity = Gravity.TOP or Gravity.END
        y = service.resources.displayMetrics.heightPixels * 2 / 5
    }

    private var bubbleHome: Pair<Int, Int>? = null // where the bubble was before the window opened

    val isOpen get() = window != null

    private fun params(w: Int, h: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT,
    )

    @SuppressLint("ClickableViewAccessibility")
    fun showBubble() {
        if (bubble != null) return
        val view = TextView(service).apply {
            text = "G"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); background = Ui.rounded(Ui.ACCENT, service.px(24)); alpha = 0.92f
            contentDescription = "Open GAZ"
            setOnClickListener { if (isOpen) closeWindow() else openWindow() }
        }
        var startX = 0f; var startY = 0f; var fromX = 0; var fromY = 0; var dragged = false
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { startX = e.rawX; startY = e.rawY; fromX = bubbleParams.x; fromY = bubbleParams.y; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - startX; val dy = e.rawY - startY
                    if (dragged || abs(dx) + abs(dy) > service.px(10)) {
                        dragged = true
                        val m = service.resources.displayMetrics
                        bubbleParams.x = (fromX - dx).toInt().coerceIn(0, m.widthPixels - v.width)
                        bubbleParams.y = (fromY + dy).toInt().coerceIn(0, m.heightPixels - v.height)
                        wm.updateViewLayout(v, bubbleParams)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) v.performClick()
            }
            true
        }
        wm.addView(view, bubbleParams)
        bubble = view
    }

    /** Turns the bubble green when a suggested reply is waiting. */
    fun setReady(ready: Boolean) {
        bubble?.background = Ui.rounded(if (ready) Ui.READY else Ui.ACCENT, service.px(24))
        bubble?.contentDescription = if (ready) "GAZ has a reply ready" else "Open GAZ"
    }

    private fun openWindow() = show(onOpen())

    /** Shows [talk], replacing whatever conversation the window had. */
    fun show(talk: Talk) {
        closeWindow()
        setReady(false)
        val metrics = service.resources.displayMetrics
        // At the top, because the phone's keyboard opens underneath this kind of window.
        val lp = params((metrics.widthPixels * 0.92).toInt(), (metrics.heightPixels * 0.42).toInt()).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = service.px(40)
        }
        val input = EditText(service).apply {
            hint = if (talk.chat == null) "Tell GAZ anything" else "Tell GAZ what to change"
            textSize = 15f; maxLines = 3; setTextColor(Ui.INK); setHintTextColor(Ui.MUTED)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = Ui.rounded(Color.WHITE, service.px(20)); setPadding(service.px(14), service.px(8), service.px(14), service.px(8))
        }
        val box = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) closeWindow(); return true }
                return super.dispatchKeyEvent(event)
            }
        }
        // While the window can take typing, the app underneath can't, so only do it when needed.
        fun typing(on: Boolean) {
            lp.flags = if (on) lp.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv() else lp.flags or LayoutParams.FLAG_NOT_FOCUSABLE
            if (window === box) wm.updateViewLayout(box, lp)
            val keyboard = service.getSystemService(InputMethodManager::class.java)
            if (on) { input.requestFocus(); input.postDelayed({ keyboard.showSoftInput(input, 0) }, 150) }
            else { keyboard.hideSoftInputFromWindow(input.windowToken, 0); input.clearFocus() }
        }
        @SuppressLint("ClickableViewAccessibility")
        input.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP && lp.flags and LayoutParams.FLAG_NOT_FOCUSABLE != 0) typing(true)
            false
        }
        val content = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(Ui.PAPER, service.px(20))
            val title = talk.chat?.title.orEmpty().take(18)
            addView(context.header(
                if (title.isBlank()) "GAZ" else "GAZ · $title",
                context.button("Full screen") {
                    closeWindow()
                    service.startActivity(Intent(service, FriendActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                context.button("✕") { closeWindow() },
            ))
            addView(TalkView(service, talk, small = true, onUse = if (talk.chat == null) null else onUse, onCopy = onCopy), LinearLayout.LayoutParams(-1, 0, 1f))
            addView(LinearLayout(service).apply {
                gravity = Gravity.BOTTOM; setPadding(service.px(10), service.px(4), service.px(10), service.px(10))
                addView(input, LinearLayout.LayoutParams(0, -2, 1f))
                addView(context.button("Tell GAZ", filled = true) {
                    if (talk.state == Talk.State.IDLE && input.text.isNotBlank()) {
                        val t = input.text.toString(); input.setText(""); typing(false); talk.say(t)
                    }
                }, LinearLayout.LayoutParams(-2, service.px(40)).apply { marginStart = service.px(6) })
            })
        }
        box.addView(content)
        box.elevation = service.px(10).toFloat()
        wm.addView(box, lp)
        window = box
        // Keep the bubble just under the window, so a second tap tucks it away.
        bubbleHome = bubbleParams.x to bubbleParams.y
        moveBubble(service.px(8), lp.y + lp.height + service.px(8))
    }

    private fun moveBubble(x: Int, y: Int) {
        bubbleParams.x = x; bubbleParams.y = y
        bubble?.let { wm.updateViewLayout(it, bubbleParams) }
    }

    fun closeWindow() {
        window?.let { wm.removeView(it) } ?: return
        window = null
        bubbleHome?.let { (x, y) -> moveBubble(x, y) }
        bubbleHome = null
    }

    fun hideAll() { closeWindow(); bubble?.let { wm.removeView(it) }; bubble = null }
}
