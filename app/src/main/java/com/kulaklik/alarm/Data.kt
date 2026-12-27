package com.kulaklik.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Alarm(var id: Int, var hour: Int = 6, var minute: Int = 0, var daily: Boolean = true,
    var on: Boolean = true, var vibrate: Boolean = true, var snooze: Boolean = true,
    var ramp: Boolean = true, var sound: String = "") {

    fun time() = "%02d:%02d".format(hour, minute)

    fun next(): Long = Calendar.getInstance().run {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DATE, 1)
        timeInMillis
    }

    fun label(): String = if (daily) "Her gün"
        else SimpleDateFormat("EEE, d MMM", Locale("tr")).format(Date(next()))

    fun json() = JSONObject().put("id", id).put("h", hour).put("m", minute).put("d", daily)
        .put("on", on).put("v", vibrate).put("s", snooze).put("r", ramp).put("u", sound)
}

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("alarms", 0)

    fun all(c: Context): MutableList<Alarm> {
        val a = JSONArray(prefs(c).getString("list", "[]"))
        return MutableList(a.length()) {
            val o = a.getJSONObject(it)
            Alarm(o.getInt("id"), o.getInt("h"), o.getInt("m"), o.getBoolean("d"), o.getBoolean("on"),
                o.getBoolean("v"), o.getBoolean("s"), o.getBoolean("r"), o.getString("u"))
        }.sortedBy { it.hour * 60 + it.minute }.toMutableList()
    }

    fun get(c: Context, id: Int) = all(c).find { it.id == id }

    private fun write(c: Context, list: List<Alarm>) {
        prefs(c).edit().putString("list", JSONArray(list.map { it.json() }).toString()).commit()
    }

    fun save(c: Context, a: Alarm) {
        write(c, all(c).filter { it.id != a.id } + a)
        cancel(c, a.id)
        if (a.on) schedule(c, a.id, a.next())
    }

    fun delete(c: Context, id: Int) { cancel(c, id); write(c, all(c).filter { it.id != id }) }

    private fun pending(c: Context, id: Int, snoozed: Boolean, count: Int) = PendingIntent.getBroadcast(
        c, if (snoozed) -id else id,
        Intent(c, AlarmReceiver::class.java).putExtra("id", id).putExtra("count", count),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, id: Int, at: Long, snoozed: Boolean = false, count: Int = 0) {
        val show = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(c, id, snoozed, count))
    }

    private fun cancel(c: Context, id: Int) {
        val m = c.getSystemService(AlarmManager::class.java)
        m.cancel(pending(c, id, false, 0)); m.cancel(pending(c, id, true, 0))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val a = Store.get(c, i.getIntExtra("id", 0)) ?: return
        val count = i.getIntExtra("count", 0)
        c.startForegroundService(Intent(c, AlarmService::class.java)
            .putExtra("id", a.id).putExtra("count", count))
        if (count == 0) {
            if (a.daily) Store.schedule(c, a.id, a.next())
            else { a.on = false; Store.save(c, a) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.all(c).filter { it.on }.forEach { Store.schedule(c, it.id, it.next()) }
    }
}
