package com.replyassistant

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.replyassistant.Ui.button
import com.replyassistant.Ui.header
import com.replyassistant.Ui.px
import java.util.Calendar

/** The user's schedule. GAZ's suggestions land here once the user accepts them. */
class PlanActivity : Activity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.PAPER); fitsSystemWindows = true
        }
        root.addView(header("My plan", button("Back") { finish() }))
        val what = EditText(this).apply { hint = "What do you need to do?"; setSingleLine() }
        root.addView(LinearLayout(this).apply {
            setPadding(px(16), 0, px(12), px(8))
            addView(what, LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Pick time", filled = true) {
                val title = what.text.toString().trim()
                if (title.isEmpty()) what.error = "Write what it is first"
                else pickTime { PlanStore.add(this@PlanActivity, PlanItem(it, title)); what.setText(""); render() }
            }, LinearLayout.LayoutParams(-2, px(44)))
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), 0, px(16), px(16)) }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() { super.onResume(); render() }

    private fun pickTime(done: (Long) -> Unit) {
        val cal = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            TimePickerDialog(this, { _, h, min ->
                cal.set(y, m, d, h, min, 0); cal.set(Calendar.MILLISECOND, 0); done(cal.timeInMillis)
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), DateFormat.is24HourFormat(this)).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun render() {
        list.removeAllViews()
        val items = PlanStore.all(this)
        if (items.isEmpty()) list.addView(TextView(this).apply {
            text = "Nothing planned yet. Add something here, or ask GAZ to plan your day. You'll get a reminder around the time."
            textSize = 15f; setTextColor(Ui.MUTED)
        })
        items.forEach { item ->
            list.addView(LinearLayout(this).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(TextView(context).apply { text = PlanStore.label(item); textSize = 16f; setTextColor(Ui.INK) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(button("Done") { PlanStore.remove(this@PlanActivity, item); render() }, LinearLayout.LayoutParams(-2, px(40)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        }
    }
}
