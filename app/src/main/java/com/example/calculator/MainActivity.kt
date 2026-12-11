package com.example.calculator

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvDisplay: TextView
    private lateinit var keyClear: TextView
    private val operatorKeys = mutableMapOf<String, TextView>()

    // Calculator state
    private var display = "0"          // raw text of the number on screen
    private var left: Double? = null   // stored left-hand operand
    private var pendingOp: String? = null
    private var typing = true          // true while the user is entering a number
    private var repeatOp: String? = null   // for pressing "=" repeatedly
    private var repeatOperand = 0.0

    private val operators = setOf("add", "sub", "mul", "div")
    private val orange = Color.parseColor("#FF9F0A")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Light status/navigation bar icons on a black background
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        tvDisplay = findViewById(R.id.tvDisplay)
        keyClear = findViewById(R.id.keyClear)
        val keypad = findViewById<LinearLayout>(R.id.keypad)
        val root = findViewById<View>(R.id.root)

        registerKeys(keypad)

        // Make every row square-celled so keys are perfect circles
        keypad.post {
            val cell = minOf(keypad.width / 4, (root.height * 0.62f / 5).toInt())
            for (i in 0 until keypad.childCount) {
                val row = keypad.getChildAt(i)
                row.layoutParams = row.layoutParams.apply { height = cell }
            }
            keypad.requestLayout()
        }

        render()
    }

    /** Attach one click listener to every key, using its android:tag. */
    private fun registerKeys(keypad: LinearLayout) {
        for (i in 0 until keypad.childCount) {
            val row = keypad.getChildAt(i) as ViewGroup
            for (j in 0 until row.childCount) {
                val key = row.getChildAt(j) as TextView
                val tag = key.tag as String
                if (tag in operators) operatorKeys[tag] = key
                key.setOnClickListener {
                    onKey(tag)
                    render()
                }
            }
        }
    }

    private fun onKey(tag: String) {
        when {
            tag.length == 1 && tag[0].isDigit() -> inputDigit(tag)
            tag == "dot" -> inputDot()
            tag in operators -> chooseOperator(tag)
            tag == "eq" -> equals()
            tag == "ac" -> clear()
            tag == "neg" -> negate()
            tag == "pct" -> percent()
        }
    }

    // ---------- Input handling ----------

    private fun inputDigit(d: String) {
        if (!typing || display == "Error") {
            display = d
            typing = true
        } else if (display == "0") {
            display = d
        } else if (display.count { it.isDigit() } < 9) {
            display += d
        }
    }

    private fun inputDot() {
        if (!typing || display == "Error") {
            display = "0."
            typing = true
        } else if (!display.contains(".")) {
            display += "."
        }
    }

    private fun chooseOperator(op: String) {
        val value = value()
        val current = pendingOp
        if (current != null && typing) {
            // Chain: 5 + 3 + ... evaluates 5 + 3 first
            val result = compute(left ?: value, value, current)
            if (result.isNaN() || result.isInfinite()) {
                showError()
                return
            }
            left = result
            display = format(result)
        } else if (current == null) {
            left = value
        }
        pendingOp = op
        typing = false
        repeatOp = null
    }

    private fun equals() {
        val value = value()
        val op = pendingOp
        val rep = repeatOp
        if (op != null) {
            val result = compute(left ?: value, value, op)
            repeatOp = op
            repeatOperand = value
            pendingOp = null
            left = null
            setResult(result)
        } else if (rep != null) {
            setResult(compute(value, repeatOperand, rep))
        }
        typing = false
    }

    private fun clear() {
        if (keyClear.text == "C") {
            // "C" clears only the current entry
            display = "0"
        } else {
            // "AC" clears everything
            display = "0"
            left = null
            pendingOp = null
            repeatOp = null
        }
        typing = true
    }

    private fun negate() {
        if (display == "Error" || display == "0") return
        display = if (display.startsWith("-")) display.drop(1) else "-$display"
    }

    private fun percent() {
        if (display == "Error") return
        display = format(value() / 100.0)
    }

    // ---------- Maths and formatting ----------

    private fun value(): Double = display.toDoubleOrNull() ?: 0.0

    private fun compute(a: Double, b: Double, op: String): Double = when (op) {
        "add" -> a + b
        "sub" -> a - b
        "mul" -> a * b
        "div" -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    private fun setResult(result: Double) {
        if (result.isNaN() || result.isInfinite()) showError() else display = format(result)
    }

    private fun showError() {
        display = "Error"
        left = null
        pendingOp = null
        repeatOp = null
        typing = false
    }

    /** Round to 9 significant digits, drop trailing zeros, use scientific for huge/tiny. */
    private fun format(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "Error"
        val bd = BigDecimal(v).round(MathContext(9)).stripTrailingZeros()
        val abs = bd.abs()
        return if (abs >= BigDecimal("1E9") ||
            (abs.signum() != 0 && abs < BigDecimal("1E-6"))
        ) {
            String.format(Locale.US, "%.5e", v)
        } else {
            bd.toPlainString()
        }
    }

    /** Add thousands separators for display only: 1234567.5 -> 1,234,567.5 */
    private fun pretty(raw: String): String {
        if (raw == "Error" || raw.contains("e")) return raw
        val negative = raw.startsWith("-")
        val body = if (negative) raw.drop(1) else raw
        val parts = body.split(".", limit = 2)
        val intPart = parts[0].reversed().chunked(3).joinToString(",").reversed()
        val result = if (parts.size == 2) "$intPart.${parts[1]}" else intPart
        return if (negative) "-$result" else result
    }

    // ---------- UI refresh ----------

    private fun render() {
        tvDisplay.text = pretty(display)
        keyClear.text = if (display == "0") "AC" else "C"
        for ((tag, key) in operatorKeys) {
            // iOS style: the active operator turns white with orange text
            val active = tag == pendingOp && !typing
            key.isSelected = active
            key.setTextColor(if (active) orange else Color.WHITE)
        }
    }
}