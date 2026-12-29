package com.replyassistant

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The user's schedule, kept on this phone, with one alarm set for the next reminder. */
object PlanStore {
    private const val DAY = 24 * 60 * 60 * 1000L
    private fun sp(c: Context) = c.getSharedPreferences("gaz_ai_plan", Context.MODE_PRIVATE)

    fun toJson(items: List<PlanItem>) = JSONArray().apply { items.forEach { put(JSONObject().put("at", it.at).put("title", it.title)) } }
    fun fromJson(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }.map { PlanItem(it.getLong("at"), it.getString("title")) }

    /** Soonest first. Items more than a day old drop off. */
    fun all(c: Context) = fromJson(JSONArray(sp(c).getString("items", "[]")))
        .filter { it.at > System.currentTimeMillis() - DAY }.sortedBy { it.at }

    fun add(c: Context, item: PlanItem) = store(c, (all(c) + item).distinct())
    fun remove(c: Context, item: PlanItem) = store(c, all(c) - item)

    private fun store(c: Context, items: List<PlanItem>) {
        sp(c).edit().putString("items", toJson(items).toString()).apply()
        schedule(c)
    }

    fun label(item: PlanItem) = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(item.at)) + "  " + item.title

    fun text(c: Context) = all(c).take(20).joinToString("\n") {
        SimpleDateFormat("EEE yyyy-MM-dd HH:mm", Locale.US).format(Date(it.at)) + " " + it.title
    }

    private fun alarm(c: Context) = PendingIntent.getBroadcast(
        c, 1, Intent(c, PlanReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun remindedUntil(c: Context) = sp(c).getLong("reminded_until", 0L)

    /** Sets the alarm for the next item that hasn't been reminded about. */
    fun schedule(c: Context) {
        val manager = c.getSystemService(AlarmManager::class.java)
        val next = all(c).firstOrNull { it.at > maxOf(System.currentTimeMillis(), remindedUntil(c)) }
        // Inexact on purpose: exact alarms need another permission. Can be a few minutes late.
        if (next == null) manager.cancel(alarm(c)) else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, alarm(c))
    }

    /** Shows everything that came due since the last reminder, then sets the next alarm. */
    fun remind(c: Context) {
        val now = System.currentTimeMillis()
        val since = maxOf(remindedUntil(c), now - DAY / 2)
        val notifications = c.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("plan", "Schedule reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 2, Intent(c, PlanActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        all(c).filter { it.at in (since + 1)..now }.forEach {
            notifications.notify(
                it.hashCode(),
                Notification.Builder(c, "plan").setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(it.title).setContentText("From your GAZ AI plan")
                    .setContentIntent(open).setAutoCancel(true).build(),
            )
        }
        sp(c).edit().putLong("reminded_until", now).apply()
        schedule(c)
    }
}

/** Runs when a reminder is due, and after a restart, which clears all alarms. */
class PlanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = PlanStore.remind(context)
}
