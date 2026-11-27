package com.example.shortstop

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

private const val YT = "com.google.android.youtube"
private const val IG = "com.instagram.android"

class LimiterService : AccessibilityService() {
    // Internal screen IDs. App updates can rename these.
    private val shortsPager = "$YT:id/reel_recycler"
    private val reelsPager = "$IG:id/clips_viewer_view_pager"
    private val storyScreens = listOf("$IG:id/reel_viewer_root", "$IG:id/reel_viewer_media_layout")
    private val storyLabels = listOf("$IG:id/reel_viewer_title", "$IG:id/reel_viewer_timestamp")

    private lateinit var store: Store
    private lateinit var ui: Overlays
    private val handler = Handler(Looper.getMainLooper())

    private var watching: Kind? = null
    private var lastIndex = -1
    private var lastStory = ""
    private var lastCountAt = 0L
    private var lastBlockAt = 0L
    private var lastGuardAt = 0L
    private var onLastVideo = false

    // While something of ours is on screen, keep checking that the app is still open.
    private val poll = object : Runnable {
        override fun run() {
            inspect(null)
            handler.postDelayed(this, 700)
        }
    }

    override fun onServiceConnected() {
        store = Store(this)
        ui = Overlays(this, store)
        store.tick()
        store.log("Protection turned ON")
        keepAlive()
        handler.post(poll)
    }

    /** A permanent notification makes the phone less likely to kill the service. */
    private fun keepAlive() {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel("guard", "Protection", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(this, 0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE)
            val n = Notification.Builder(this, "guard")
                .setSmallIcon(R.drawable.ic_fg)
                .setContentTitle("ShortStop is guarding your brain")
                .setContentText("Shorts, Reels and Stories are being counted")
                .setContentIntent(open).setOngoing(true).build()
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(1, n)
        } catch (e: Exception) {
            store.log("Could not show notification")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == YT || pkg == IG) inspect(event) else if (pkg != packageName) guard()
    }

    private fun visible(root: AccessibilityNodeInfo, id: String) =
        root.findAccessibilityNodeInfosByViewId(id).firstOrNull { it.isVisibleToUser }

    private fun inspect(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg == packageName) return              // our own overlay was touched
        if (pkg != YT && pkg != IG) { reset(); ui.leftApp(); return }
        if (ui.busy) return                        // nothing counts behind a warning

        val kind = when {
            pkg == YT && visible(root, shortsPager) != null -> Kind.SHORT
            pkg == IG && storyScreens.any { visible(root, it) != null } -> Kind.STORY
            pkg == IG && visible(root, reelsPager) != null -> Kind.REEL
            else -> null
        }
        if (kind == null) {
            reset()
            if (pkg == IG) { store.tick(); ui.showPill(); saveReport(root) }
            else ui.leftApp()                       // normal YouTube: stay invisible
            return
        }

        store.tick()
        val now = SystemClock.elapsedRealtime()
        val pager = if (kind == Kind.SHORT) shortsPager else reelsPager
        val scrolled = event != null && kind != Kind.STORY &&
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            event.source?.viewIdResourceName == pager
        val story = if (kind == Kind.STORY) storyLabels.joinToString("|") {
            visible(root, it)?.text?.toString().orEmpty() } else ""
        val newStory = story.length > 1 && story != lastStory
        val swiped = scrolled && now - lastCountAt >= 800 &&
            (event!!.fromIndex < 0 || event.fromIndex != lastIndex)

        if (store.limitReached) {
            // The last allowed video may finish. Anything after it is blocked.
            val moved = if (kind == Kind.STORY) newStory else swiped
            if (!onLastVideo || watching != kind || moved) block()
            else { if (lastIndex == -1 && scrolled) lastIndex = event!!.fromIndex; ui.showPill() }
            return
        }

        if (watching != kind) {
            watching = kind; lastIndex = -1; lastStory = story
            if (now - lastCountAt >= 3000) count(kind)
        } else if (kind == Kind.STORY) {
            if (newStory) {
                val first = lastStory.length <= 1    // labels loaded late: same story
                lastStory = story
                if (!first && now - lastCountAt >= 500) count(kind)
            }
        } else if (scrolled) {
            val index = event!!.fromIndex
            if (lastIndex == -1 && index >= 0 && now - lastCountAt < 800) lastIndex = index
            else if (swiped) { lastIndex = index; count(kind) }
        }
        if (watching != null) ui.showPill()
    }

    private fun reset() { watching = null; onLastVideo = false; lastStory = "" }

    private fun count(kind: Kind) {
        lastCountAt = SystemClock.elapsedRealtime()
        val before = store.count * 100 / store.limit
        store.add(kind)
        val after = store.count * 100 / store.limit
        val left = store.limit - store.count
        fun crossed(mark: Int) = before < mark && after >= mark
        ui.showPill()
        when {
            left <= 0 -> {
                onLastVideo = true
                ui.warn("LAST ONE", "This is your final video today.\nThe next swipe closes the app.", 3, Ui.RED)
            }
            left <= 3 -> ui.warn("DANGER ZONE", pick(
                "Only $left left. Your brain is begging.",
                "$left more and the door shuts. Walk out now, on your terms.",
                "You will not remember any of these tomorrow. $left left."), 7, Ui.RED)
            crossed(90) -> ui.warn("ALMOST ROTTED", pick(
                "90% gone. What did you actually come here to do?",
                "Your study time is leaking out with your brain. $left left."), 6, Ui.RED)
            crossed(75) -> ui.warn("SLOW DOWN", pick(
                "Three quarters used. The feed never ends, but your day does.",
                "Your thumb is on autopilot. Take back control. $left left."), 4, Ui.AMBER)
            crossed(50) -> ui.warn("HALFWAY", pick(
                "Half your limit is gone. Was it worth it?",
                "Drink water, stretch, look away. $left left."), 3, Ui.AMBER)
        }
    }

    private fun pick(vararg options: String) = options.random()

    private fun block() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 2000) return
        val bypass = store.blocks > 0
        lastBlockAt = now
        reset()
        store.addBlock(bypass)
        ui.hidePill()
        performGlobalAction(GLOBAL_ACTION_HOME)
        val h = store.timeLeft / 3_600_000
        val m = store.timeLeft / 60_000 % 60
        ui.lock(if (bypass) "NICE TRY" else "STOP. LIMIT REACHED",
            (if (bypass) "Attempt ${store.bypasses} to get past your own limit has been recorded.\n" else
                "You are done with short videos for today.\n") + "Unlocks in ${h}h ${m}m.")
    }

    /** Strict mode: leave settings or uninstall screens that mention ShortStop. */
    private fun guard() {
        if (!store.guarding) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg == YT || pkg == IG || pkg == packageName) return
        if (root.findAccessibilityNodeInfosByText(getString(R.string.app_name))
                .none { it.isVisibleToUser }) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastGuardAt < 1500) return
        lastGuardAt = now
        store.log("BYPASS ATTEMPT: opened ShortStop settings in strict mode")
        performGlobalAction(GLOBAL_ACTION_HOME)
        ui.notice("STRICT MODE", "This screen is locked.\nTo change it, open ShortStop and request an unlock (10 minute wait).")
    }

    /** Remembers only the element IDs of the latest Instagram screen. */
    private var lastReportAt = 0L
    private fun saveReport(root: AccessibilityNodeInfo) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastReportAt < 3000) return
        lastReportAt = now
        val ids = sortedSetOf<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            n.viewIdResourceName?.let { if (it.contains("reel") || it.contains("clips")) ids.add(it) }
            if (depth < 30) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        if (ids.isNotEmpty()) store.screenReport = ids.joinToString("\n")
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacksAndMessages(null)
        ui.dismiss(); ui.hidePill()
        store.log("Protection turned OFF")
        return super.onUnbind(intent)
    }
}
