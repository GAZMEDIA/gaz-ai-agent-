package com.replyassistant

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Shared look for GAZ AI's own screens. */
object Ui {
    val INK = Color.parseColor("#1B1E26")
    val MUTED = Color.parseColor("#5F6673")
    val PAPER = Color.parseColor("#F5F6F8")
    val ACCENT = Color.parseColor("#2F5BD8")
    val READY = Color.parseColor("#1B8A4B")
    val SUGGESTION = Color.parseColor("#D9F2E3")

    fun Context.px(v: Int) = (v * resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radius.toFloat() }

    fun Context.button(label: String, filled: Boolean = false, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 14f; stateListAnimator = null
        minWidth = 0; minimumWidth = 0; setPadding(px(14), 0, px(14), 0)
        setTextColor(if (filled) Color.WHITE else ACCENT)
        background = rounded(if (filled) ACCENT else Color.parseColor("#E4E9F7"), px(20))
        setOnClickListener { click() }
    }

    /** Title on the left, buttons on the right. */
    fun Context.header(title: String, vararg actions: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(16), px(10), px(12), px(10))
        addView(TextView(context).apply {
            text = title; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(INK)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.forEach { addView(it, LinearLayout.LayoutParams(-2, px(40)).apply { marginStart = px(6) }) }
    }
}
