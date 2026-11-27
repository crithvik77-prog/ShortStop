package com.example.shortstop

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.example.shortstop.Ui.button
import com.example.shortstop.Ui.column
import com.example.shortstop.Ui.dp
import com.example.shortstop.Ui.round
import com.example.shortstop.Ui.spaced
import com.example.shortstop.Ui.text

/** Everything drawn on top of other apps: counter pill, warnings, lock screen. */
class Overlays(private val service: AccessibilityService, private val store: Store) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var pill: LinearLayout? = null
    private var pillBrain: BrainView? = null
    private var pillText: TextView? = null
    private var panel: View? = null
    private var locked = false

    val busy get() = panel != null

    private fun params(w: Int, h: Int, touchable: Boolean) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT
    )

    /** Small counter at the top of the screen. Touches pass through it. */
    fun showPill() = with(service) {
        if (pill == null) {
            val brain = BrainView(this)
            val label = text("", 14f, Color.WHITE, true)
            val box = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(3), dp(14), dp(3))
                addView(brain, LinearLayout.LayoutParams(dp(28), dp(28)))
                addView(label, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
            }
            val lp = params(-2, -2, false).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(4) }
            wm.addView(box, lp)
            pill = box; pillBrain = brain; pillText = label
        }
        pill!!.background = round(Color.argb(215, 14, 11, 24)).apply {
            setStroke(dp(2), Ui.level(store.count, store.limit))
        }
        pillBrain!!.stage = store.stage
        pillText!!.text = "${store.count} / ${store.limit}"
    }

    fun hidePill() {
        pill?.let { wm.removeView(it) }
        pill = null
    }

    /** A warning the user must wait through before continuing. */
    fun warn(title: String, message: String, waitSeconds: Int, color: Int) {
        if (locked) return
        val go = service.button("", Ui.SOFT) {}
        val quit = service.button("Close the app", Ui.GREEN) { leave() }
        show(title, message, color, quit, go)
        buzz(longArrayOf(0, 200, 100, 200L + waitSeconds * 100))
        fun countdown(n: Int) {
            if (panel == null || !go.isAttachedToWindow && n < waitSeconds) return
            if (n > 0) {
                go.text = "Continue in $n"; go.alpha = 0.5f; go.setOnClickListener(null)
                handler.postDelayed({ countdown(n - 1) }, 1000)
            } else {
                go.text = "Continue anyway"; go.alpha = 1f; go.setOnClickListener { dismiss() }
            }
        }
        countdown(waitSeconds)
    }

    /** Full lock screen shown after the app has been closed at the limit. */
    fun lock(title: String, message: String) {
        if (locked) return
        val ok = service.button("OK, I'm done", Ui.PURPLE) { dismiss() }
        show(title, message, Ui.RED, ok)
        locked = true
        buzz(longArrayOf(0, 500, 150, 500, 150, 800))
        handler.postDelayed({ if (locked) dismiss() }, 20_000)
    }

    /** Short notice used by strict mode. */
    fun notice(title: String, message: String) {
        if (locked) return
        show(title, message, Ui.AMBER, service.button("OK", Ui.PURPLE) { dismiss() })
        buzz(longArrayOf(0, 300))
    }

    private fun show(title: String, message: String, color: Int, vararg buttons: View) = with(service) {
        dismiss()
        val brain = BrainView(this).apply { stage = store.stage }
        val bar = Bar(this).apply { set(store.count, store.limit) }
        val heading = text(title, 28f, color, true).apply { gravity = Gravity.CENTER }
        val body = text(message, 17f).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f) }
        val stats = text(
            "${store.count} of ${store.limit} watched  •  Brain stage ${store.stage}/25: ${BrainView.names[store.stage - 1]}",
            13f, Ui.GREY
        ).apply { gravity = Gravity.CENTER }
        val card = column().apply {
            background = round(Ui.CARD, 28).apply { setStroke(dp(2), color) }
            setPadding(dp(22), dp(16), dp(22), dp(22))
            addView(brain, LinearLayout.LayoutParams(-1, dp(170)))
            addView(heading, spaced()); addView(body, spaced())
            addView(bar, LinearLayout.LayoutParams(-1, dp(12)).apply { topMargin = dp(18) })
            addView(stats, spaced(8))
            buttons.forEach { addView(it, spaced(14)) }
        }
        val root = column().apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(238, 8, 5, 14))
            setPadding(dp(22), dp(22), dp(22), dp(22))
            addView(card)
        }
        wm.addView(root, params(-1, -1, true))
        panel = root
        card.scaleX = 0.7f; card.scaleY = 0.7f
        card.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator()).setDuration(350).start()
        brain.animate().rotationBy(8f).setDuration(120).withEndAction {
            brain.animate().rotationBy(-16f).setDuration(160).withEndAction {
                brain.animate().rotation(0f).setDuration(120).start()
            }.start()
        }.start()
    }

    private fun leave() {
        dismiss(); hidePill()
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    fun dismiss() {
        panel?.let { wm.removeView(it) }
        panel = null; locked = false
    }

    /** Called when the user leaves the watched apps. Lock screens stay up. */
    fun leftApp() { hidePill(); if (!locked) dismiss() }

    private fun buzz(pattern: LongArray) =
        service.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(pattern, -1))
}
