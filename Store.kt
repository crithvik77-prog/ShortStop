package com.example.shortstop

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Kind(val label: String) { SHORT("YouTube Short"), REEL("Instagram Reel"), STORY("Instagram Story") }

/** All saved data: counts, limit, 24-hour timer, strict mode and history. */
class Store(private val context: Context) {
    private val p = context.getSharedPreferences("shortstop", Context.MODE_PRIVATE)
    private val day = 24 * 60 * 60 * 1000L
    private val unlockWait = 10 * 60 * 1000L
    private val unlockWindow = 5 * 60 * 1000L

    val count get() = p.getInt("count", 0)
    val limit get() = p.getInt("limit", 20)
    val pendingLimit get() = p.getInt("pending", 0)
    val limitReached get() = count >= limit
    val timeLeft get() = (day - p.getLong("passed", 0)).coerceAtLeast(0)
    val bypasses get() = p.getInt("bypass", 0)
    val blocks get() = p.getInt("blocks", 0)
    fun countOf(k: Kind) = p.getInt("n_${k.name}", 0)

    /** Brain stage, 1 (healthy) to 25 (fully rotted). */
    val stage get() = (1 + count * 24 / limit.coerceAtLeast(1)).coerceIn(1, 25)

    private val boot get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** Call before reading or changing the count. Resets after 24 hours. */
    fun tick() {
        val wall = System.currentTimeMillis()
        val up = SystemClock.elapsedRealtime()
        val b = boot
        if (!p.contains("wall")) {
            p.edit().putLong("wall", wall).putLong("up", up).putInt("boot", b).apply()
            return
        }
        // Same boot: use the uptime clock. After a restart: trust the phone clock
        // only if automatic time is on, otherwise count just the time since boot.
        val autoTime = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 0) == 1
        val delta = when {
            b == p.getInt("boot", 0) -> up - p.getLong("up", up)
            autoTime -> wall - p.getLong("wall", wall)
            else -> up
        }
        val passed = p.getLong("passed", 0) + delta.coerceAtLeast(0)
        val e = p.edit().putLong("wall", wall).putLong("up", up).putInt("boot", b)
        if (passed >= day) {
            log("Day ended: $count of $limit")
            val past = (week() + Pair(count, limit)).takeLast(7)
            e.putString("week", past.joinToString(";") { "${it.first},${it.second}" })
            if (pendingLimit > 0) e.putInt("limit", pendingLimit).remove("pending")
            e.putInt("count", 0).putLong("passed", 0).putInt("bypass", 0).putInt("blocks", 0)
            Kind.values().forEach { e.putInt("n_${it.name}", 0) }
        } else {
            e.putLong("passed", passed)
        }
        e.apply()
    }

    /** Previous days as (count, limit), oldest first. */
    fun week(): List<Pair<Int, Int>> = p.getString("week", "").orEmpty().split(";")
        .filter { it.contains(",") }
        .map { it.split(",").let { a -> Pair(a[0].toInt(), a[1].toInt()) } }

    fun add(kind: Kind) {
        p.edit().putInt("count", count + 1).putInt("n_${kind.name}", countOf(kind) + 1).apply()
        log("${kind.label}: $count of $limit")
    }

    fun addBlock(bypass: Boolean) {
        p.edit().putInt("blocks", blocks + 1).putInt("bypass", bypasses + if (bypass) 1 else 0).apply()
        log(if (bypass) "BYPASS ATTEMPT: came back after the limit" else "Blocked at limit")
    }

    /** Lowering applies now. Raising waits for the next reset. */
    fun requestLimit(n: Int) {
        if (n <= limit) {
            p.edit().putInt("limit", n).remove("pending").apply()
            log("Limit set to $n")
        } else {
            p.edit().putInt("pending", n).apply()
            log("Limit rises to $n after reset")
        }
    }

    // ---- Strict mode: turning it off needs a 10 minute wait ----
    var strict: Boolean
        get() = p.getBoolean("strict", false)
        set(v) {
            p.edit().putBoolean("strict", v).remove("unlockAt").apply()
            log(if (v) "Strict mode ON" else "Strict mode OFF")
        }

    fun requestUnlock() {
        p.edit().putLong("unlockAt", SystemClock.elapsedRealtime()).putInt("unlockBoot", boot).apply()
        log("Asked to unlock strict mode")
    }

    private val unlockAge: Long
        get() = if (!p.contains("unlockAt") || p.getInt("unlockBoot", -1) != boot) -1
                else SystemClock.elapsedRealtime() - p.getLong("unlockAt", 0)

    val unlockWaiting get() = unlockAge.let { if (it in 0 until unlockWait) unlockWait - it else 0L }
    val unlocked get() = unlockAge in unlockWait until unlockWait + unlockWindow
    val guarding get() = strict && !unlocked

    // ---- Screen report, to fix detection after app updates ----
    var screenReport: String
        get() = p.getString("report", "").orEmpty()
        set(v) { p.edit().putString("report", v).apply() }

    fun log(text: String) {
        val time = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date())
        val lines = listOf("$time  $text") + history()
        p.edit().putString("log", lines.take(1000).joinToString("\n")).apply()
    }

    fun history(): List<String> =
        p.getString("log", "").orEmpty().split("\n").filter { it.isNotEmpty() }
}
