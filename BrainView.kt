package com.example.shortstop

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** A cartoon brain drawn in code, with 25 stages of rot. */
class BrainView(context: Context) : View(context) {
    var stage = 1
        set(v) { field = v.coerceIn(1, 25); invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    companion object {
        val names = arrayOf(
            "Brilliant", "Sharp", "Fresh", "Focused", "Fine",
            "Slightly distracted", "Restless", "Foggy", "Drifting", "Scattered",
            "Sluggish", "Glazed", "Numb", "Fried", "Cracking",
            "Mouldy", "Leaking", "Melting", "Hollow", "Decaying",
            "Rotting", "Badly rotted", "Collapsing", "Nearly gone", "BRAINROT"
        )
        private val stops = intArrayOf(
            0xFFFF8FB1.toInt(), 0xFFE79AA6.toInt(), 0xFFBFA98F.toInt(),
            0xFF93A56B.toInt(), 0xFF5F6B43.toInt()
        )
        fun colorFor(stage: Int): Int {
            val t = (stage - 1) / 24f * (stops.size - 1)
            val i = t.toInt().coerceAtMost(stops.size - 2)
            return mix(stops[i], stops[i + 1], t - i)
        }
        fun mix(a: Int, b: Int, f: Float) = Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height) / 100f
        c.save()
        c.translate((width - 100 * s) / 2, (height - 100 * s) / 2)
        c.scale(s, s)
        val body = colorFor(stage)
        val dark = mix(body, Color.BLACK, 0.45f)
        val rot = (stage - 1) / 24f

        // Healthy glow fades away
        if (stage <= 8) fill(Color.argb(60 - stage * 6, 255, 160, 200)) { c.drawCircle(50f, 48f, 48f, it) }

        // Drips (from stage 16)
        val drips = arrayOf(floatArrayOf(34f, 70f), floatArrayOf(63f, 72f), floatArrayOf(49f, 74f), floatArrayOf(22f, 62f), floatArrayOf(77f, 64f))
        for (i in 0 until ((stage - 15) / 2 + if (stage >= 16) 1 else 0).coerceAtMost(drips.size)) {
            val (x, y) = drips[i]
            val len = 6f + (stage - 16) * 1.3f
            fill(body) {
                c.drawRoundRect(x - 2.5f, y, x + 2.5f, y + len, 3f, 3f, it)
                c.drawCircle(x, y + len, 3.6f, it)
            }
        }

        // Brain stem and scalloped lobes: outline first, then the fill on top
        val sag = rot * 6f
        val lobes = arrayOf(
            floatArrayOf(36f, 30f, 17f), floatArrayOf(64f, 30f, 17f), floatArrayOf(23f, 46f + sag / 2, 16f),
            floatArrayOf(77f, 46f + sag / 2, 16f), floatArrayOf(34f, 60f + sag, 16f), floatArrayOf(66f, 60f + sag, 16f),
            floatArrayOf(50f, 46f, 24f)
        )
        fill(dark) { p ->
            c.drawRoundRect(44f, 66f, 56f, 88f, 6f, 6f, p)
            lobes.forEach { c.drawCircle(it[0], it[1], it[2] + 2f, p) }
        }
        fill(body) { p -> lobes.forEach { c.drawCircle(it[0], it[1], it[2], p) } }

        // Folds
        stroke(dark, 1.8f) { p ->
            val folds = Path()
            folds.moveTo(50f, 16f); folds.cubicTo(45f, 24f, 55f, 30f, 50f, 38f)
            fun q(a: Float, b: Float, cx: Float, cy: Float, d: Float, e: Float) { folds.moveTo(a, b); folds.quadTo(cx, cy, d, e) }
            q(27f, 27f, 40f, 21f, 40f, 34f); q(73f, 27f, 60f, 21f, 60f, 34f)
            q(11f, 43f, 22f, 34f, 29f, 44f); q(89f, 43f, 78f, 34f, 71f, 44f)
            q(22f, 66f, 22f, 55f, 31f, 58f); q(78f, 66f, 78f, 55f, 69f, 58f)
            c.drawPath(folds, p)
        }

        // Mould spots (from stage 7, more every stage)
        val spots = arrayOf(30f to 22f, 74f to 55f, 18f to 50f, 62f to 20f, 40f to 70f, 82f to 40f,
            55f to 28f, 26f to 62f, 68f to 70f, 15f to 38f, 45f to 20f, 72f to 26f, 33f to 36f, 58f to 74f, 84f to 54f, 23f to 30f)
        for (i in 0 until (stage - 6).coerceIn(0, spots.size)) {
            val r = 1.8f + (i % 3) * 0.8f + rot
            fill(Color.argb(210, 62, 84, 36)) { c.drawCircle(spots[i].first, spots[i].second, r, it) }
        }

        // Cracks (from stage 13)
        val cracks = arrayOf(
            floatArrayOf(64f, 15f, 60f, 24f, 67f, 29f, 63f, 38f), floatArrayOf(10f, 52f, 20f, 55f, 18f, 61f, 27f, 66f),
            floatArrayOf(90f, 50f, 80f, 53f, 84f, 61f, 75f, 66f), floatArrayOf(38f, 15f, 40f, 24f, 33f, 28f, 36f, 35f),
            floatArrayOf(50f, 70f, 46f, 63f, 54f, 60f, 50f, 55f)
        )
        for (i in 0 until ((stage - 11) / 2).coerceIn(0, cracks.size)) stroke(Color.rgb(35, 20, 20), 1.4f) { p ->
            val a = cracks[i]
            val path = Path(); path.moveTo(a[0], a[1])
            for (j in 2 until a.size step 2) path.lineTo(a[j], a[j + 1])
            c.drawPath(path, p)
        }

        // Holes (from stage 19)
        val holes = arrayOf(Triple(72f, 36f, 6f), Triple(25f, 44f, 5f), Triple(58f, 22f, 4f), Triple(30f, 70f, 4.5f))
        for (i in 0 until ((stage - 17) / 2).coerceIn(0, holes.size)) {
            val (x, y, r) = holes[i]
            fill(Color.rgb(25, 14, 18)) { c.drawCircle(x, y, r, it) }
        }

        face(c)

        // Flies (from stage 21)
        for (i in 0 until (stage - 20).coerceIn(0, 5)) {
            val x = floatArrayOf(10f, 90f, 80f, 16f, 50f)[i]
            val y = floatArrayOf(18f, 22f, 82f, 80f, 6f)[i] + sin(stage + i.toFloat()) * 2
            fill(Color.argb(170, 220, 230, 255)) { c.drawOval(x - 5f, y - 4f, x, y, it); c.drawOval(x, y - 4f, x + 5f, y, it) }
            fill(Color.rgb(20, 20, 20)) { c.drawCircle(x, y, 2.2f, it) }
        }
        c.restore()
    }

    private fun face(c: Canvas) {
        val ink = Color.rgb(35, 18, 30)
        for (x in floatArrayOf(39f, 61f)) {
            if (stage >= 23) stroke(ink, 2.6f) {
                c.drawLine(x - 4, 44f, x + 4, 52f, it); c.drawLine(x + 4, 44f, x - 4, 52f, it)
            } else {
                val r = if (x < 50 && stage >= 17) 7.5f else 6f
                fill(Color.WHITE) { c.drawCircle(x, 48f, r, it) }
                fill(ink) { c.drawCircle(x, 48f + if (stage > 10) 1.5f else 0f, if (stage >= 17) 1.6f else 3f, it) }
                // Eyelids droop as focus goes
                if (stage in 9..16) fill(colorFor(stage)) { c.drawRect(x - 7, 41f, x + 7, 42f + (stage - 8) * 0.7f, it) }
            }
        }
        stroke(ink, 2.4f) { p ->
            val m = Path()
            if (stage >= 20) {
                m.moveTo(40f, 64f)
                for (i in 1..5) m.lineTo(40f + i * 4, if (i % 2 == 1) 59f else 64f)
            } else {
                // Smile slowly turns into a frown
                val bend = 9f - (stage - 1) * 0.95f
                m.moveTo(42f, 61f); m.quadTo(50f, 61f + bend, 58f, 61f)
            }
            c.drawPath(m, p)
        }
    }

    private inline fun fill(color: Int, draw: (Paint) -> Unit) {
        paint.style = Paint.Style.FILL; paint.color = color; draw(paint)
    }

    private inline fun stroke(color: Int, w: Float, draw: (Paint) -> Unit) {
        paint.style = Paint.Style.STROKE; paint.color = color; paint.strokeWidth = w
        paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND; draw(paint)
    }
}
