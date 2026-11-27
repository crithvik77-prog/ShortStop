package com.example.shortstop

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

/** Shared colours and small building blocks. */
object Ui {
    val BG = 0xFF0E0B18.toInt()
    val CARD = 0xFF1A1529.toInt()
    val SOFT = 0xFF2A2340.toInt()
    val PURPLE = 0xFF7C4DFF.toInt()
    val GREEN = 0xFF38D996.toInt()
    val AMBER = 0xFFFFB020.toInt()
    val RED = 0xFFFF4D5E.toInt()
    val GREY = 0xFFA79FC0.toInt()

    fun level(count: Int, limit: Int) = when {
        count * 100 >= limit * 85 -> RED
        count * 100 >= limit * 50 -> AMBER
        else -> GREEN
    }

    fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    fun Context.round(color: Int, radius: Int = 20) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    fun Context.text(value: String, size: Float = 15f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).also {
            it.text = value; it.textSize = size; it.setTextColor(color)
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
        }

    fun Context.button(value: String, color: Int = PURPLE, onClick: () -> Unit) =
        text(value, 16f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = round(color, 28)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            isClickable = true
            setOnClickListener { onClick() }
        }

    fun Context.column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { addView(it, spaced()) }
    }

    fun Context.spaced(top: Int = 10) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    fun Context.card(vararg views: View) = column(*views).apply {
        background = round(CARD)
        setPadding(dp(18), dp(8), dp(18), dp(18))
    }
}

/** Thick progress bar. */
class Bar(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var part = 0f
    private var color = Ui.GREEN
    fun set(count: Int, limit: Int) {
        part = (count.toFloat() / limit).coerceIn(0f, 1f); color = Ui.level(count, limit); invalidate()
    }
    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        paint.color = Ui.SOFT; c.drawRoundRect(0f, 0f, width.toFloat(), h, h, h, paint)
        if (part > 0) { paint.color = color; c.drawRoundRect(0f, 0f, (width * part).coerceAtLeast(h), h, h, h, paint) }
    }
}

/** Last 7 finished days plus today. Red bars reached the limit. */
class Chart(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var data: List<Pair<Int, Int>> = emptyList()
        set(v) { field = v; invalidate() }
    override fun onDraw(c: Canvas) {
        val slot = width / 8f
        val max = data.maxOfOrNull { it.first }?.coerceAtLeast(1) ?: 1
        val textSize = 12 * resources.displayMetrics.scaledDensity
        paint.textSize = textSize; paint.textAlign = Paint.Align.CENTER
        val base = height - textSize * 1.6f
        data.takeLast(8).forEachIndexed { i, d ->
            val x = slot * (i + 8 - data.takeLast(8).size)
            val top = base - (base - textSize * 1.6f) * d.first / max
            paint.color = if (d.first >= d.second) Ui.RED else Ui.PURPLE
            c.drawRoundRect(x + slot * 0.2f, top - 4, x + slot * 0.8f, base, 12f, 12f, paint)
            paint.color = Color.WHITE
            c.drawText("${d.first}", x + slot / 2, top - 10, paint)
            paint.color = Ui.GREY
            val ago = data.takeLast(8).size - 1 - i
            c.drawText(if (ago == 0) "Now" else "-$ago", x + slot / 2, height - 4f, paint)
        }
    }
}
