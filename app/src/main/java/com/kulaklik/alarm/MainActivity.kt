package com.kulaklik.alarm

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (Build.VERSION.SDK_INT >= 34 && !getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
            startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
    }

    override fun onResume() { super.onResume(); render() }

    private fun edit(id: Int) = startActivity(Intent(this, EditActivity::class.java).putExtra("id", id))

    private fun render() {
        val root = column().apply { setPadding(dp(10), dp(24), dp(10), 0) }
        val head = row().apply { setPadding(dp(18), dp(16), dp(8), dp(16)) }
        head.addView(text("Alarm", 26f), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(text("+", 36f).apply { setPadding(dp(16), 0, dp(16), 0); setOnClickListener { edit(0) } })
        root.addView(head)

        val card = column().apply { background = round(CARD); setPadding(dp(24), dp(8), dp(20), dp(8)) }
        val alarms = Store.all(this)
        if (alarms.isEmpty()) card.addView(text("Alarm eklemek için + düğmesine dokun", 16f, GREY).apply { setPadding(0, dp(24), 0, dp(24)) })
        alarms.forEach { a ->
            val item = row().apply { setPadding(0, dp(16), 0, dp(16)) }
            val info = column()
            val time = text(a.time(), 44f, if (a.on) -1 else GREY)
            info.addView(time)
            info.addView(text(a.label(), 14f, GREY))
            item.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            item.addView(Switch(this).apply {
                isChecked = a.on
                setOnCheckedChangeListener { _, v -> a.on = v; Store.save(context, a); render() }
            })
            item.setOnClickListener { edit(a.id) }
            item.setOnLongClickListener {
                AlertDialog.Builder(this).setMessage(a.time() + " alarmı silinsin mi?")
                    .setPositiveButton("Sil") { _, _ -> Store.delete(this, a.id); render() }
                    .setNegativeButton("İptal et", null).show()
                true
            }
            card.addView(item)
        }
        root.addView(card)
        setContentView(ScrollView(this).apply { setBackgroundColor(-16777216); addView(root) })
    }
}
