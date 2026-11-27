package com.example.shortstop

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import com.example.shortstop.Ui.button
import com.example.shortstop.Ui.card
import com.example.shortstop.Ui.column
import com.example.shortstop.Ui.dp
import com.example.shortstop.Ui.round
import com.example.shortstop.Ui.spaced
import com.example.shortstop.Ui.text

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var brain: BrainView
    private lateinit var mood: TextView
    private lateinit var big: TextView
    private lateinit var reset: TextView
    private lateinit var bar: Bar
    private lateinit var tiles: List<TextView>
    private lateinit var limitText: TextView
    private lateinit var limitNote: TextView
    private lateinit var chart: Chart
    private lateinit var protection: TextView
    private lateinit var strictText: TextView
    private lateinit var strictButton: TextView
    private lateinit var history: TextView
    private var chosen = 20
    private val handler = Handler(Looper.getMainLooper())
    private val loop = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        chosen = if (store.pendingLimit > 0) store.pendingLimit else store.limit
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG

        brain = BrainView(this)
        mood = centered(20f, bold = true)
        big = centered(46f, bold = true)
        reset = centered(14f, Ui.GREY)
        bar = Bar(this)
        val hero = card().apply {
            addView(brain, LinearLayout.LayoutParams(-1, dp(230)))
            addView(mood, spaced(4)); addView(big, spaced(4))
            addView(bar, LinearLayout.LayoutParams(-1, dp(14)).apply { topMargin = dp(8) })
            addView(reset, spaced())
        }

        tiles = List(4) { centered(16f, bold = true).apply { background = round(Ui.CARD); setPadding(0, dp(14), 0, dp(14)) } }
        val tileRow = LinearLayout(this).apply {
            tiles.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
        }

        limitText = centered(34f, bold = true)
        limitNote = centered(13f, Ui.GREY)
        fun step(label: String, by: Int) = button(label, Ui.SOFT) { chosen = (chosen + by).coerceIn(1, 500); refresh() }
        val stepper = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(step("-5", -5)); addView(step("-1", -1))
            addView(limitText, LinearLayout.LayoutParams(0, -2, 1f))
            addView(step("+1", 1)); addView(step("+5", 5))
        }
        val limitCard = card(heading("Daily limit"), stepper,
            button("Save limit") { store.tick(); store.requestLimit(chosen); refresh() }, limitNote)

        chart = Chart(this)
        val chartCard = card(heading("Your week")).apply { addView(chart, LinearLayout.LayoutParams(-1, dp(150))) }

        protection = text("")
        val guardCard = card(heading("Protection"), protection,
            button("Turn protection on") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            button("App settings (autostart, battery)", Ui.SOFT) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            },
            text("Vivo: allow Autostart and high background power use for ShortStop, or the phone may switch protection off. Do this before Strict mode.", 13f, Ui.GREY))

        strictText = text("", 14f, Ui.GREY)
        strictButton = button("") { strictClick() }
        val strictCard = card(heading("Strict mode"), strictText, strictButton)

        history = text("", 13f, Ui.GREY)
        val historyCard = card(heading("History"), history,
            button("Share screen report", Ui.SOFT) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, store.screenReport.ifEmpty { "No report yet. Open Instagram stories first." })
                startActivity(Intent.createChooser(send, "Share report"))
            })

        val header = text("ShortStop", 28f, bold = true)
        val page = column(header, hero, tileRow, limitCard, chartCard, guardCard, strictCard, historyCard).apply {
            setPadding(dp(16), dp(12), dp(16), dp(32))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG); fitsSystemWindows = true; addView(page)
        })
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }

    private fun heading(s: String): View = text(s, 18f, bold = true)

    private fun centered(size: Float, color: Int = -1, bold: Boolean = false) =
        text("", size, color, bold).apply { gravity = Gravity.CENTER }

    override fun onResume() { super.onResume(); handler.post(loop) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(loop) }

    private fun protectionOn() = Settings.Secure.getString(contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains("$packageName/")

    private fun strictClick() {
        when {
            !store.strict -> {
                if (!protectionOn()) { toast("Turn protection on first"); return }
                AlertDialog.Builder(this).setTitle("Turn on Strict mode?")
                    .setMessage("Settings and uninstall screens that mention ShortStop will close themselves. To switch this off you must request an unlock here and wait 10 minutes.\n\nEmergency way out: restart the phone in Safe Mode.")
                    .setPositiveButton("Turn on") { _, _ -> store.strict = true; refresh() }
                    .setNegativeButton("Cancel", null).show()
            }
            store.unlocked -> { store.strict = false; refresh() }
            store.unlockWaiting == 0L -> { store.requestUnlock(); refresh() }
            else -> toast("Wait for the countdown")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun refresh() {
        store.tick()
        brain.stage = store.stage
        mood.text = "Stage ${store.stage}/25 · ${BrainView.names[store.stage - 1]}"
        mood.setTextColor(Ui.level(store.count, store.limit))
        big.text = "${store.count} / ${store.limit}"
        bar.set(store.count, store.limit)
        val t = store.timeLeft / 1000
        reset.text = "Resets in %dh %02dm %02ds".format(t / 3600, t / 60 % 60, t % 60)
        val values = listOf("Shorts" to store.countOf(Kind.SHORT), "Reels" to store.countOf(Kind.REEL),
            "Stories" to store.countOf(Kind.STORY), "Bypass" to store.bypasses)
        tiles.zip(values).forEach { (view, v) -> view.text = "${v.second}\n${v.first}" }
        limitText.text = "$chosen"
        limitNote.text = if (store.pendingLimit > 0) "Changes to ${store.pendingLimit} after the next reset"
                         else "Lower applies now. Higher applies after reset."
        chart.data = store.week() + Pair(store.count, store.limit)
        val on = protectionOn()
        protection.text = if (on) "● ON: guarding Shorts, Reels and Stories" else "● OFF: nothing is being counted!"
        protection.setTextColor(if (on) Ui.GREEN else Ui.RED)
        val wait = store.unlockWaiting / 1000
        strictText.text = when {
            !store.strict -> "Off. Turn on to stop yourself switching off or uninstalling ShortStop on impulse."
            store.unlocked -> "Unlocked for a few minutes."
            wait > 0 -> "Unlock available in %d:%02d. Still sure?".format(wait / 60, wait % 60)
            else -> "ON. Your settings are locked."
        }
        strictButton.text = when {
            !store.strict -> "Turn on Strict mode"
            store.unlocked -> "Turn off Strict mode"
            wait > 0 -> "Waiting..."
            else -> "Request unlock"
        }
        history.text = store.history().take(30).joinToString("\n").ifEmpty { "Nothing yet" }
    }
}
