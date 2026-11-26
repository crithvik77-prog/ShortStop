package com.example.shortstop

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var status: TextView
    private lateinit var history: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        status = TextView(this).apply { textSize = 22f }
        history = TextView(this)
        val input = EditText(this).apply {
            hint = "New daily limit (1-500)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val save = Button(this).apply {
            text = "Save limit"
            setOnClickListener {
                val n = input.text.toString().toIntOrNull()
                if (n == null || n !in 1..500) input.error = "Enter 1 to 500"
                else { store.tick(); store.requestLimit(n); input.text.clear(); refresh() }
            }
        }
        val enable = Button(this).apply {
            text = "Turn protection on"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            fitsSystemWindows = true
            listOf(status, input, save, enable, history).forEach { addView(it) }
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        store.tick()
        val on = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains("$packageName/")
        val pending = if (store.pendingLimit > 0) "\nNext limit: ${store.pendingLimit}" else ""
        status.text = "Watched: ${store.count} / ${store.limit}$pending\n" +
            "Resets in ${store.timeLeft / 3_600_000}h ${store.timeLeft / 60_000 % 60}m\n" +
            "Protection: ${if (on) "ON" else "OFF"}"
        history.text = "\nHistory\n" + store.history().joinToString("\n")
    }
}
