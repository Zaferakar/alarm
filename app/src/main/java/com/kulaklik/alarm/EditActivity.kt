package com.kulaklik.alarm

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.*

class EditActivity : Activity() {
    private lateinit var a: Alarm

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = intent.getIntExtra("id", 0)
        a = Store.get(this, id) ?: Alarm((System.currentTimeMillis() / 1000).toInt())

        val root = column().apply { setBackgroundColor(-16777216); setPadding(dp(10), dp(24), dp(10), dp(12)) }
        fun wheel(max: Int, v: Int) = NumberPicker(this).apply {
            minValue = 0; maxValue = max
            displayedValues = Array(max + 1) { "%02d".format(it) }
            value = v
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            if (android.os.Build.VERSION.SDK_INT >= 29) textSize = dp(40).toFloat()
        }
        val h = wheel(23, a.hour)
        val m = wheel(59, a.minute)
        val wheels = row().apply { gravity = Gravity.CENTER }
        wheels.addView(h, dp(110), dp(230))
        wheels.addView(text(":", 40f))
        wheels.addView(m, dp(110), dp(230))
        root.addView(wheels)

        val card = column().apply { background = round(CARD); setPadding(dp(20), dp(8), dp(20), dp(8)) }
        fun toggle(title: String, sub: String, v: Boolean, set: (Boolean) -> Unit) {
            val r = row().apply { setPadding(0, dp(12), 0, dp(12)) }
            val col = column()
            col.addView(text(title, 18f)); col.addView(text(sub, 14f, ACCENT))
            r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(Switch(this).apply { isChecked = v; setOnCheckedChangeListener { _, x -> set(x) } })
            card.addView(r)
        }
        card.addView(text("Ses\nSeçmek için dokun", 18f).apply {
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                    .addCategory(Intent.CATEGORY_OPENABLE), 1)
            }
        })
        toggle("Her gün", "Kapalıysa bir kez çalar", a.daily) { a.daily = it }
        toggle("Titreşim", "Kulaklık çıksa da titrer", a.vibrate) { a.vibrate = it }
        toggle("Ertele", "5 dakika, 3 kez", a.snooze) { a.snooze = it }
        toggle("Yavaşça yükselt", "30 saniyede maksimuma çıkar", a.ramp) { a.ramp = it }
        root.addView(ScrollView(this).apply { addView(card) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = row()
        fun button(s: String, f: () -> Unit) = bar.addView(text(s, 18f).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18)); setOnClickListener { f() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        button("İptal et") { finish() }
        button("Kaydet") {
            a.hour = h.value; a.minute = m.value; a.on = true
            Store.save(this, a); finish()
        }
        root.addView(bar)
        setContentView(root)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        a.sound = uri.toString()
        Toast.makeText(this, "Ses seçildi", Toast.LENGTH_SHORT).show()
    }
}
