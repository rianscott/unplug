package app.unplug

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Lists your schedules. Tap one to edit it, or add a new one. */
class ScheduleListActivity : Activity() {

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Schedules"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Schedules block their apps automatically at the set times. " +
                "Tapping your tag while one is running lifts it until its next start time."
            setTextColor(getColor(R.color.muted))
            textSize = 14f
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        root.addView(Button(this).apply {
            text = "Add schedule"
            isAllCaps = false
            textSize = 16f
            setOnClickListener {
                val n = Schedules.all(context).size + 1
                val s = Schedule(name = "Schedule $n")
                Schedules.put(context, s)
                openEditor(s.id)
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(56)).apply { topMargin = dp(20) })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        list.removeAllViews()
        val now = System.currentTimeMillis()
        val schedules = Schedules.all(this)
        if (schedules.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No schedules yet."
                setTextColor(getColor(R.color.text))
                setPadding(0, dp(24), 0, 0)
            })
        }
        for (s in schedules) {
            val state = when {
                !s.enabled -> "Off"
                s.isBlockingNow(now) -> "Blocking now"
                s.currentPeriodEnd(now) != null -> "Paused by tag until it ends"
                s.packages.isEmpty() -> "No apps chosen"
                else -> null
            }
            val n = s.packages.size
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(getColor(R.color.surface))
                setPadding(dp(16), dp(14), dp(16), dp(14))
                isClickable = true
                setOnClickListener { openEditor(s.id) }
            }
            row.addView(TextView(this).apply {
                text = s.name
                setTextColor(getColor(R.color.text))
                textSize = 17f
                setTypeface(typeface, Typeface.BOLD)
            })
            row.addView(TextView(this).apply {
                text = s.describe(context) + " · $n app${if (n == 1) "" else "s"}" +
                    (state?.let { "\n$it" } ?: "")
                setTextColor(getColor(if (s.isBlockingNow(now)) R.color.accent else R.color.muted))
                textSize = 14f
            })
            list.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = dp(12)
            })
        }
    }

    private fun openEditor(id: String) {
        startActivity(Intent(this, ScheduleEditActivity::class.java).putExtra(ScheduleEditActivity.EXTRA_ID, id))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

internal fun Context.dpx(v: Int) = (v * resources.displayMetrics.density).toInt()
