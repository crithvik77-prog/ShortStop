package com.example.shortstop

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView

class LimiterService : AccessibilityService() {
    // IDs of the short-video pager. App updates can rename these.
    private val pagers = mapOf(
        "com.google.android.youtube" to "com.google.android.youtube:id/reel_recycler",
        "com.instagram.android" to "com.instagram.android:id/clips_viewer_view_pager"
    )
    private lateinit var store: Store
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: TextView? = null
    private var watching: String? = null
    private var lastIndex = -1
    private var lastCountAt = 0L
    private var lastBlockAt = 0L
    private var lastSettingsWarnAt = 0L
    private var onLastVideo = false

    override fun onServiceConnected() {
        store = Store(this)
        store.tick()
        store.log("Protection turned ON")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.settings") { checkSettings(event); return }
        val id = pagers[pkg] ?: return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val inShorts = root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser }
        if (!inShorts) { watching = null; onLastVideo = false; return }

        store.tick()
        if (store.limitReached) {
            // Let the final allowed video play; block on the next swipe or re-entry.
            val swiped = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
                event.source?.viewIdResourceName == id &&
                SystemClock.elapsedRealtime() - lastCountAt >= 800 &&
                (event.fromIndex < 0 || event.fromIndex != lastIndex)
            if (!onLastVideo || watching != pkg || swiped) block()
            else if (lastIndex == -1) lastIndex = event.fromIndex
            return
        }

        val entered = watching != pkg
        if (entered) { watching = pkg; lastIndex = -1; countVideo(pkg, true); return }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            event.source?.viewIdResourceName == id) {
            val index = event.fromIndex
            if (lastIndex == -1 && index >= 0 && SystemClock.elapsedRealtime() - lastCountAt < 800) {
                lastIndex = index
            } else if ((index < 0 || index != lastIndex) &&
                SystemClock.elapsedRealtime() - lastCountAt >= 800) {
                lastIndex = index
                countVideo(pkg, false)
            }
        }
    }

    private fun countVideo(pkg: String, entry: Boolean) {
        // Re-opening the screen within 3 seconds is not counted again.
        val now = SystemClock.elapsedRealtime()
        if (entry && now - lastCountAt < 3000) return
        lastCountAt = now
        store.addVideo(if (pkg.contains("youtube")) "YouTube" else "Instagram")
        val left = store.limit - store.count
        when {
            left <= 0 -> { onLastVideo = true; warn("LAST VIDEO.\nThe next swipe is blocked.", 900, 2000) }
            left <= 3 -> warn("DANGER: only $left left today!", 700, 3000)
            store.count * 100 >= store.limit * 90 -> warn("Very close: $left videos left", 500, 2500)
            store.count * 100 >= store.limit * 70 -> warn("You are coming close: $left left", 200, 1500)
        }
    }

    private fun block() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 1500) return
        val repeat = now - lastBlockAt < 60_000
        lastBlockAt = now
        watching = null
        onLastVideo = false
        store.log(if (repeat) "BYPASS ATTEMPT: reopened videos after limit" else "Blocked at limit")
        val hours = store.timeLeft / 3_600_000
        val minutes = store.timeLeft / 60_000 % 60
        warn("STOP.\nDaily limit reached.\nUnlocks in ${hours}h ${minutes}m", 1000, 4000)
        performGlobalAction(GLOBAL_ACTION_BACK)
        // If still on the videos, leave the app completely.
        handler.postDelayed({
            val root = rootInActiveWindow
            val id = pagers[root?.packageName?.toString()]
            if (id != null && root!!.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser })
                performGlobalAction(GLOBAL_ACTION_HOME)
        }, 700)
    }

    /** Warns (but never prevents) when this app's settings page is opened. */
    private fun checkSettings(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        if (root.findAccessibilityNodeInfosByText(getString(R.string.app_name)).isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSettingsWarnAt < 10_000) return
        lastSettingsWarnAt = now
        store.tick()
        store.log("WARNING: opened ShortStop in phone settings")
        warn("Thinking of switching me off?\nYou set this limit for a reason.", 700, 3000)
    }

    private fun warn(text: String, buzzMs: Long, showMs: Long) {
        removeOverlay()
        val view = TextView(this).apply {
            this.text = text
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(235, 170, 0, 0))
            setPadding(48, 48, 48, 48)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        )
        getSystemService(WindowManager::class.java).addView(view, params)
        overlay = view
        getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createOneShot(buzzMs, VibrationEffect.DEFAULT_AMPLITUDE))
        handler.postDelayed({ if (overlay === view) removeOverlay() }, showMs)
    }

    private fun removeOverlay() {
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlay = null
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        removeOverlay()
        store.log("Protection turned OFF")
        return super.onUnbind(intent)
    }
}
