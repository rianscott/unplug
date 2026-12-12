package app.unplug

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import java.util.Date

class MainActivity : Activity(), NfcAdapter.ReaderCallback {

    private var nfc: NfcAdapter? = null
    private var registering = false

    private lateinit var status: TextView
    private lateinit var since: TextView
    private lateinit var hint: TextView
    private lateinit var warning: TextView
    private lateinit var fixWarning: Button
    private lateinit var chooseApps: Button
    private lateinit var registerTag: Button
    private lateinit var emergency: Button
    private lateinit var diag: TextView
    private lateinit var schedules: Button
    private lateinit var notifs: Button

    /** Refresh the screen every 30 s so schedules starting or ending show up. */
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        nfc = NfcAdapter.getDefaultAdapter(this)

        status = findViewById(R.id.status)
        since = findViewById(R.id.since)
        hint = findViewById(R.id.hint)
        warning = findViewById(R.id.warning)
        fixWarning = findViewById(R.id.fixWarning)
        chooseApps = findViewById(R.id.chooseApps)
        registerTag = findViewById(R.id.registerTag)
        emergency = findViewById(R.id.emergency)
        diag = findViewById(R.id.diag)
        schedules = findViewById(R.id.schedules)
        notifs = findViewById(R.id.notifs)

        schedules.setOnClickListener {
            startActivity(Intent(this, ScheduleListActivity::class.java))
        }
        notifs.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        chooseApps.setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        registerTag.setOnClickListener {
            registering = !registering
            render()
        }
        emergency.setOnClickListener { confirmEmergency() }
    }

    override fun onResume() {
        super.onResume()
        // While Unplug is open, it reads tags itself instead of Android opening TagActivity.
        nfc?.enableReaderMode(
            this, this,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null
        )
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
        nfc?.disableReaderMode(this)
    }

    /** Called on a background thread when a tag touches the phone. */
    override fun onTagDiscovered(tag: Tag) {
        val uid = TagToggle.hex(tag.id)
        runOnUiThread {
            val message = if (registering) {
                registering = false
                Prefs.tagRecentlyHandled(this) // start the cooldown so this tap can't also toggle
                Prefs.setTagId(this, uid)
                "Tag registered. Tap it to unplug."
            } else {
                TagToggle.handle(this, uid)
            }
            if (message != null) {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                render()
            }
        }
    }

    private fun render() {
        val now = System.currentTimeMillis()
        val tagBlocking = Prefs.isBlocking(this)
        val running = Blocker.activeSchedules(this, now)
        val blocking = tagBlocking || running.isNotEmpty()
        val hasTag = Prefs.tagId(this) != null
        val count = Prefs.blockedPackages(this).size
        val scheduleCount = Schedules.all(this).size
        val timeFmt = DateFormat.getTimeFormat(this)

        status.text = if (blocking) "UNPLUGGED" else "CONNECTED"
        (status.background.mutate() as? GradientDrawable)?.setStroke(
            dp(4), getColor(if (blocking) R.color.accent else R.color.ok)
        )

        since.text = if (blocking) {
            val lines = mutableListOf<String>()
            if (tagBlocking) {
                val start = Prefs.blockStartedAt(this)
                lines += "Since " + timeFmt.format(Date(start)) +
                    " (" + DateUtils.getRelativeTimeSpanString(start) + ")"
            }
            for ((sched, end) in running) {
                lines += "\"${sched.name}\" schedule until " + timeFmt.format(Date(end))
            }
            lines.joinToString("\n")
        } else {
            "Your tag blocks $count app${if (count == 1) "" else "s"}"
        }

        hint.text = when {
            registering -> "Hold your NFC tag against the back of the phone to register it…"
            !hasTag -> "First, register the NFC tag you want to use."
            count == 0 && scheduleCount == 0 -> "Choose the apps you want blocked."
            blocking -> "Tap your tag to reconnect."
            count == 0 -> "Your schedules block apps at their set times."
            else -> "Tap your tag to unplug."
        }

        chooseApps.text = "Choose apps to block ($count)"
        chooseApps.isEnabled = !tagBlocking
        registerTag.text = when {
            registering -> "Cancel"
            hasTag -> "Change tag"
            else -> "Register tag"
        }
        registerTag.isEnabled = !blocking
        schedules.text = "Schedules ($scheduleCount)"

        val notifsOn = NotifBlocker.isEnabled(this)
        notifs.visibility = if (notifsOn) View.GONE else View.VISIBLE
        notifs.text = "Hide notifications from blocked apps"

        val left = Prefs.emergencyLeft(this)
        emergency.visibility = if (blocking) View.VISIBLE else View.GONE
        emergency.text = "Emergency unlock ($left left)"
        emergency.isEnabled = left > 0

        renderWarning()
        renderDiag()
    }

    /** Small status line so you can see the blocker is alive and what it last saw. */
    private fun renderDiag() {
        val notifLine = if (NotifBlocker.isEnabled(this)) "\nNotifications from blocked apps: hidden" else ""
        val error = notifLine + (Prefs.lastError(this)?.let {
            "\nLast error (" + DateUtils.getRelativeTimeSpanString(Prefs.lastErrorAt(this)) + "): " + it
        } ?: "")
        if (!BlockService.running) {
            val at = Prefs.serviceConnectedAt(this)
            diag.text = "Blocker: not running" +
                (if (at > 0) ", last started " + DateUtils.getRelativeTimeSpanString(at) else ", never started") +
                error
            return
        }
        val last = BlockService.lastPackage
        diag.text = if (last == null) {
            "Blocker: running"
        } else {
            val name = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(last, 0)).toString()
            } catch (e: Exception) {
                last
            }
            val ago = DateUtils.getRelativeTimeSpanString(BlockService.lastPackageAt)
            val tag = if (last in Blocker.blockedNow(this)) " (blocked now)" else ""
            "Blocker: running · last app opened: $name$tag, $ago"
        } + error
    }

    private fun renderWarning() {
        val adapter = nfc
        when {
            adapter == null -> showWarning("This phone has no NFC reader, so Unplug can't work here.", null, null)
            !adapter.isEnabled -> showWarning(
                "NFC is turned off.", "Turn on NFC",
                Intent(Settings.ACTION_NFC_SETTINGS)
            )
            !Prefs.isServiceEnabled(this) -> showWarning(
                "The blocker is off. In Accessibility settings, open \"Installed apps\" " +
                    "(or \"Downloaded apps\"), choose \"Unplug blocker\" and turn it on.\n\n" +
                    "If it is greyed out: open App info for Unplug, tap ⋮ (top right) and " +
                    "choose \"Allow restricted settings\", then try again.",
                "Open Accessibility settings",
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            )
            !BlockService.running -> showWarning(
                "The blocker is switched on but Android isn't running it (Settings may say " +
                    "\"Not working\" under it). In Accessibility settings, turn \"Unplug blocker\" " +
                    "off and then on again. If this keeps coming back, send the grey text at the " +
                    "bottom of this screen to whoever set up Unplug.",
                "Open Accessibility settings",
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            )
            else -> {
                warning.visibility = View.GONE
                fixWarning.visibility = View.GONE
            }
        }
    }

    private fun showWarning(text: String, button: String?, intent: Intent?) {
        warning.text = text
        warning.visibility = View.VISIBLE
        if (button != null && intent != null) {
            fixWarning.text = button
            fixWarning.backgroundTintList = ColorStateList.valueOf(getColor(R.color.accent))
            fixWarning.setOnClickListener { startActivity(intent) }
            fixWarning.visibility = View.VISIBLE
        } else {
            fixWarning.visibility = View.GONE
        }
    }

    private fun confirmEmergency() {
        val left = Prefs.emergencyLeft(this)
        AlertDialog.Builder(this)
            .setTitle("Emergency unlock")
            .setMessage(
                "Use this only if you lost your tag or really need your apps. " +
                    "You have $left emergency unlock${if (left == 1) "" else "s"} left, ever."
            )
            .setPositiveButton("Unlock") { _, _ ->
                Prefs.useEmergency(this)
                Blocker.unblockAll(this)
                render()
            }
            .setNegativeButton("Stay unplugged", null)
            .show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
