package com.example.shortstop

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** All saved data: count, limit, 24-hour timer and history. */
class Store(private val context: Context) {
    private val p = context.getSharedPreferences("shortstop", Context.MODE_PRIVATE)
    private val day = 24 * 60 * 60 * 1000L

    val count get() = p.getInt("count", 0)
    val limit get() = p.getInt("limit", 20)
    val pendingLimit get() = p.getInt("pending", 0)
    val limitReached get() = count >= limit
    val timeLeft get() = (day - p.getLong("passed", 0)).coerceAtLeast(0)

    /** Call before reading or changing the count. Resets after 24 hours. */
    fun tick() {
        val wall = System.currentTimeMillis()
        val up = SystemClock.elapsedRealtime()
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        if (!p.contains("wall")) {
            p.edit().putLong("wall", wall).putLong("up", up).putInt("boot", boot).apply()
            return
        }
        // Same boot: use the uptime clock, so changing the phone's date does nothing.
        // After a restart: the wall clock is the only option.
        val delta = if (boot == p.getInt("boot", 0)) up - p.getLong("up", up)
                    else wall - p.getLong("wall", wall)
        val passed = p.getLong("passed", 0) + delta.coerceAtLeast(0)
        val e = p.edit().putLong("wall", wall).putLong("up", up).putInt("boot", boot)
        if (passed >= day) {
            log("Day ended: $count of $limit videos")
            if (pendingLimit > 0) e.putInt("limit", pendingLimit).remove("pending")
            e.putInt("count", 0).putLong("passed", 0)
        } else {
            e.putLong("passed", passed)
        }
        e.apply()
    }

    fun addVideo(app: String) {
        p.edit().putInt("count", count + 1).apply()
        log("Video $count of $limit ($app)")
    }

    /** Lowering applies now. Raising waits for the next reset, so it can't be used to cheat. */
    fun requestLimit(n: Int) {
        if (n <= limit) {
            p.edit().putInt("limit", n).remove("pending").apply()
            log("Limit set to $n")
        } else {
            p.edit().putInt("pending", n).apply()
            log("Asked to raise limit to $n (applies after reset)")
        }
    }

    fun log(text: String) {
        val time = SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date())
        val lines = listOf("$time  $text") + history()
        p.edit().putString("log", lines.take(1000).joinToString("\n")).apply()
    }

    fun history(): List<String> =
        p.getString("log", "").orEmpty().split("\n").filter { it.isNotEmpty() }
}
