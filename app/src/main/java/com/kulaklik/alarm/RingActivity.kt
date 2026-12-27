package com.kulaklik.alarm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.hypot
import kotlin.math.min

// Daireyi dışarı kaydırınca alarm kapanır; dokunmak yetmez
class SwipeCircle(c: Context, private val done: () -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var x0 = 0f
    private var y0 = 0f
    private var dx = 0f
    private var dy = 0f
    private var active = false

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        paint.style = Paint.Style.STROKE; paint.strokeWidth = context.dp(2).toFloat()
        paint.color = 0x55FFFFFF
        canvas.drawCircle(cx, cy, context.dp(120).toFloat(), paint)
        paint.style = Paint.Style.FILL; paint.color = 0xAA4A3438.toInt()
        canvas.drawCircle(cx + dx, cy + dy, context.dp(48).toFloat(), paint)
        paint.color = -1; paint.strokeWidth = context.dp(2).toFloat(); paint.style = Paint.Style.STROKE
        val s = context.dp(12).toFloat()
        canvas.drawLine(cx + dx - s, cy + dy - s, cx + dx + s, cy + dy + s, paint)
        canvas.drawLine(cx + dx + s, cy + dy - s, cx + dx - s, cy + dy + s, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                active = hypot(e.x - width / 2f, e.y - height / 2f) < context.dp(56)
                x0 = e.x; y0 = e.y
            }
            MotionEvent.ACTION_MOVE -> if (active) { dx = e.x - x0; dy = e.y - y0 }
            MotionEvent.ACTION_UP -> {
                if (active && hypot(dx, dy) > min(context.dp(110).toFloat(), width / 3f)) done()
                dx = 0f; dy = 0f; active = false
            }
            MotionEvent.ACTION_CANCEL -> { dx = 0f; dy = 0f; active = false }
        }
        invalidate()
        return true
    }
}

class RingActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var minutes = 5
    private lateinit var clock: TextView
    private val tick = object : Runnable {
        override fun run() {
            if (!AlarmService.ringing) { finish(); return }
            clock.text = SimpleDateFormat("HH:mm", Locale("tr")).format(Date())
            handler.postDelayed(this, 500)
        }
    }

    private fun send(action: String) {
        startService(Intent(this, AlarmService::class.java).setAction(action).putExtra("min", minutes))
        finish()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(80), dp(24), dp(40))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF150433.toInt(), 0xFF2A1650.toInt(), 0xFFA07060.toInt()))
        }
        root.addView(text("Alarm", 22f))
        clock = text("", 80f)
        root.addView(clock)
        root.addView(text(SimpleDateFormat("EEE, MMMM d", Locale("tr")).format(Date()), 18f))
        root.addView(SwipeCircle(this) { send("stop") }, LinearLayout.LayoutParams(-1, 0, 1f))

        if (AlarmService.canSnooze) {
            val pill = row().apply { background = round(0xFF6062E0.toInt(), 40); setPadding(dp(8), dp(8), dp(8), dp(8)) }
            val label = text("", 18f).apply { gravity = Gravity.CENTER }
            fun update() { label.text = "$minutes dakika duraklat" }
            fun side(s: String, step: Int) = text(s, 28f).apply {
                gravity = Gravity.CENTER; background = round(0xFF4346A0.toInt(), 30)
                setOnClickListener { minutes = (minutes + step).coerceIn(5, 30); update() }
            }
            update()
            label.setOnClickListener { send("snooze") }
            pill.addView(side("−", -5), dp(52), dp(52))
            pill.addView(label, LinearLayout.LayoutParams(0, dp(52), 1f))
            pill.addView(side("+", 5), dp(52), dp(52))
            root.addView(pill, -1, -2)
        }
        setContentView(root)
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { handler.removeCallbacks(tick); super.onPause() }

    // Uykuda ses tuşları ve geri tuşu işlemesin
    override fun dispatchKeyEvent(e: KeyEvent) = when (e.keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> true
        else -> super.dispatchKeyEvent(e)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}
}
