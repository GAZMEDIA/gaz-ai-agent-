package com.replyassistant

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Shows a [Talk]. Used full screen and in the small floating window.
 * [onUse] puts a suggested message in the open chat, sending it when the flag is true.
 */
class TalkView(
    context: Context,
    private val talk: Talk,
    private val small: Boolean,
    private val onUse: ((String, Boolean) -> Unit)?,
    private val onCopy: (String) -> Unit,
    private val onPlanned: () -> Unit = {},
) : ScrollView(context) {
    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; setPadding(px(12), px(2), px(12), px(10))
    }
    private val redraw: () -> Unit = { render() }

    private fun px(v: Int) = with(Ui) { context.px(v) }
    private fun button(label: String, filled: Boolean = false, click: () -> Unit) = with(Ui) { context.button(label, filled, click) }

    init { addView(list) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); talk.listeners.add(redraw); render() }
    override fun onDetachedFromWindow() { talk.listeners.remove(redraw); super.onDetachedFromWindow() }

    fun render() {
        list.removeAllViews()
        val turns = talk.turns.filterNot { it.fromUser && it.text == Talk.SUGGEST }
        if (turns.isEmpty() && talk.state == Talk.State.IDLE && talk.error == null) welcome()
        val planned = PlanStore.all(context)
        turns.forEach { turn ->
            if (turn.text.isNotBlank()) bubble(turn.text, turn.fromUser)
            turn.reply?.let { reply(it) }
            // In a chat, anything GAZ wrote can be used, in case it forgot to mark the message.
            if (turn === turns.last() && !turn.fromUser && turn.reply == null && onUse != null) {
                action("Use this as my message") { onUse.invoke(turn.text, false) }
            }
            turn.plans.forEach { item ->
                val added = item in planned
                action((if (added) "✓ On your plan: " else "Add to my plan: ") + PlanStore.label(item)) {
                    if (!added) { PlanStore.add(context, item); onPlanned(); render() }
                }
            }
        }
        when (talk.state) {
            Talk.State.THINKING -> note(if (Prefs.online(context)) "GAZ is thinking…" else "GAZ is thinking on your phone. This can take a while…")
            Talk.State.SEARCHING -> note("GAZ is searching the web…")
            Talk.State.IDLE -> talk.error?.let { note(it); action("Try again") { talk.think() } }
        }
        post { fullScroll(View.FOCUS_DOWN) }
    }

    private fun welcome() {
        val chat = talk.chat
        if (chat != null) {
            note("Want help with this chat" + (if (chat.title.isNotBlank()) " with ${chat.title}" else "") + "?")
            action("What should I say?") { talk.suggest() }
            return
        }
        note("Hey, I'm GAZ. Talk to me about anything: what to say to someone, what's stressing you, or how to plan your day.")
        listOf("Help me plan my work this week", "I just need someone to talk to").forEach { idea -> action(idea) { talk.say(idea) } }
    }

    private fun reply(text: String) {
        bubble(text, mine = false, suggestion = true)
        list.addView(LinearLayout(context).apply {
            if (onUse != null) {
                addView(button("Send", filled = true) { onUse.invoke(text, true) }, LinearLayout.LayoutParams(-2, px(38)))
                addView(button("Edit first") { onUse.invoke(text, false) }, LinearLayout.LayoutParams(-2, px(38)).apply { marginStart = px(6) })
            } else addView(button("Copy") { onCopy(text) }, LinearLayout.LayoutParams(-2, px(38)))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(5) })
    }

    private fun action(label: String, click: () -> Unit) =
        list.addView(button(label, click = click), LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6) })

    private fun note(t: String) = list.addView(TextView(context).apply {
        text = t; textSize = 14f; setTextColor(Ui.MUTED); setPadding(px(4), px(8), px(4), px(2))
    })

    private fun bubble(t: String, mine: Boolean, suggestion: Boolean = false) = list.addView(TextView(context).apply {
        text = t; textSize = if (small) 15f else 16f
        if (!small) setTextIsSelectable(true)
        setTextColor(if (mine) Color.WHITE else Ui.INK)
        background = Ui.rounded(if (mine) Ui.ACCENT else if (suggestion) Ui.SUGGESTION else Color.WHITE, px(16))
        setPadding(px(13), px(8), px(13), px(8))
        maxWidth = (resources.displayMetrics.widthPixels * (if (small) 0.7 else 0.8)).toInt()
    }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(7); gravity = if (mine) Gravity.END else Gravity.START })
}
