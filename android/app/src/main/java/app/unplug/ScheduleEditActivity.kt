package app.unplug

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.ToggleButton

/**
 * Edit one schedule: name, days, times and apps. Changes save straight away.
 * A schedule can't be changed while it is blocking; tap your tag first.
 */
class ScheduleEditActivity : Activity() {

    companion object {
        const val EXTRA_ID = "scheduleId"
    }

    private lateinit var id: String
    private lateinit var name: EditText
    private lateinit var enabled: Switch
    private lateinit var lockNote: TextView
    private lateinit var startBtn: Button
    private lateinit var endBtn: Button
    private lateinit var appsBtn: Button
    private lateinit var deleteBtn: Button
    private val dayButtons = mutableListOf<ToggleButton>()
    private var locked = false

    private val schedule: Schedule? get() = Schedules.get(this, id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getStringExtra(EXTRA_ID) ?: return finish()
        val s = schedule ?: return finish()
        title = "Edit schedule"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpx(20), dpx(16), dpx(20), dpx(24))
        }

        lockNote = TextView(this).apply {
            text = "This schedule is blocking right now, so it can't be changed. " +
                "Tap your tag to lift it, then edit."
            setTextColor(getColor(R.color.accent))
            setBackgroundColor(getColor(R.color.surface))
            setPadding(dpx(14), dpx(14), dpx(14), dpx(14))
        }
        root.addView(lockNote)

        root.addView(label("Name"))
        name = EditText(this).apply {
            setText(s.name)
            setSingleLine()
            setTextColor(getColor(R.color.text))
        }
        root.addView(name)

        enabled = Switch(this).apply {
            text = "Schedule on"
            setTextColor(getColor(R.color.text))
            textSize = 16f
            isChecked = s.enabled
            setOnCheckedChangeListener { _, on -> update { it.copy(enabled = on) } }
        }
        root.addView(enabled, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dpx(16) })

        root.addView(label("Days"))
        val days = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (d in 0..6) {
            val b = ToggleButton(this).apply {
                textOn = Schedule.DAY_LETTERS[d]
                textOff = Schedule.DAY_LETTERS[d]
                isChecked = s.isDayOn(d)
                minWidth = 0
                minimumWidth = 0
                setOnCheckedChangeListener { _, on ->
                    update { it.copy(days = if (on) it.days or (1 shl d) else it.days and (1 shl d).inv()) }
                }
            }
            dayButtons.add(b)
            days.addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        root.addView(days)

        root.addView(label("From"))
        startBtn = bigButton { pickTime(true) }
        root.addView(startBtn)
        root.addView(label("Until"))
        endBtn = bigButton { pickTime(false) }
        root.addView(endBtn)
        root.addView(TextView(this).apply {
            text = "Overnight works too, e.g. 22:00 until 07:00. Same start and end = all day."
            setTextColor(getColor(R.color.muted))
            textSize = 13f
            setPadding(0, dpx(6), 0, 0)
        })

        appsBtn = bigButton {
            startActivity(Intent(this, AppPickerActivity::class.java).putExtra(AppPickerActivity.EXTRA_SCHEDULE_ID, id))
        }
        root.addView(appsBtn, LinearLayout.LayoutParams(MATCH_PARENT, dpx(56)).apply { topMargin = dpx(24) })

        deleteBtn = bigButton { confirmDelete() }.apply {
            text = "Delete schedule"
            setTextColor(getColor(R.color.accent))
        }
        root.addView(deleteBtn, LinearLayout.LayoutParams(MATCH_PARENT, dpx(56)).apply { topMargin = dpx(32) })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        super.onPause()
        if (!::name.isInitialized || locked) return
        val newName = name.text.toString().trim().ifEmpty { "Schedule" }
        update { it.copy(name = newName) }
    }

    private fun render() {
        val s = schedule ?: return finish()
        locked = s.isBlockingNow(System.currentTimeMillis())
        lockNote.visibility = if (locked) android.view.View.VISIBLE else android.view.View.GONE
        val fmt = DateFormat.getTimeFormat(this)
        fun time(min: Int) = fmt.format(java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, min / 60); set(java.util.Calendar.MINUTE, min % 60)
        }.time)
        startBtn.text = time(s.start)
        endBtn.text = time(s.end)
        val n = s.packages.size
        appsBtn.text = "Choose apps ($n)"
        for (v in listOf(name, enabled, startBtn, endBtn, appsBtn, deleteBtn)) v.isEnabled = !locked
        dayButtons.forEach { it.isEnabled = !locked }
    }

    private fun update(change: (Schedule) -> Schedule) {
        if (locked) return
        val s = schedule ?: return
        val changed = change(s)
        if (changed != s) Schedules.put(this, changed)
        render()
    }

    private fun pickTime(isStart: Boolean) {
        val s = schedule ?: return
        val current = if (isStart) s.start else s.end
        TimePickerDialog(this, { _, h, m ->
            update { if (isStart) it.copy(start = h * 60 + m) else it.copy(end = h * 60 + m) }
        }, current / 60, current % 60, DateFormat.is24HourFormat(this)).show()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle("Delete this schedule?")
            .setPositiveButton("Delete") { _, _ ->
                Schedules.delete(this, id)
                locked = true // skip saving the name on the way out
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(getColor(R.color.muted))
        textSize = 13f
        setPadding(0, dpx(18), 0, dpx(4))
    }

    private fun bigButton(onClick: () -> Unit) = Button(this).apply {
        isAllCaps = false
        textSize = 16f
        setOnClickListener { onClick() }
    }
}
