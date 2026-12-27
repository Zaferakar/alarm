package com.kulaklik.alarm

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*

const val ACCENT = 0xFF8587FF.toInt()
const val CARD = 0xFF252528.toInt()
const val GREY = 0xFF9A9A9E.toInt()

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.text(s: String, size: Float, color: Int = -1) = TextView(this).apply {
    text = s; textSize = size; setTextColor(color)
}

fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

fun Context.round(color: Int, r: Int = 28) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
