package app.unplug

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Watches which app is in front. While you are unplugged and a blocked app is showing,
 * it sends you to the home screen and shows the "Unplugged" screen instead.
 * It only looks at which app is in front (its package name), never at what is on screen.
 */
class BlockService : AccessibilityService() {

    companion object {
        /** True while Android has the blocker running. Read by the main screen. */
        @Volatile var running = false
        /** The last app that opened a screen, for the status line on the main screen. */
        @Volatile var lastPackage: String? = null
        @Volatile var lastPackageAt = 0L

        private const val CHECK_EVERY_MS = 1500L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockAt = 0L

    /** Backup check in case an event is missed, e.g. a blocked app resumed from Recents. */
    private val periodicCheck = object : Runnable {
        override fun run() {
            try {
                if (Prefs.isBlocking(this@BlockService)) {
                    rootInActiveWindow?.packageName?.toString()?.let { blockIfNeeded(it) }
                }
            } catch (e: Throwable) {
                Prefs.setLastError(this@BlockService, e)
            }
            handler.postDelayed(this, CHECK_EVERY_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        Prefs.setServiceConnectedAt(this)
        handler.removeCallbacks(periodicCheck)
        handler.post(periodicCheck)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(periodicCheck)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            val pkg = event?.packageName?.toString() ?: return
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                lastPackage = pkg
                lastPackageAt = System.currentTimeMillis()
            }
            blockIfNeeded(pkg)
        } catch (e: Throwable) {
            // An error here would make Android stop the blocker, so record it instead.
            Prefs.setLastError(this, e)
        }
    }

    private fun blockIfNeeded(pkg: String) {
        if (pkg == packageName) return
        if (!Prefs.isBlocking(this)) return
        if (pkg !in Prefs.blockedPackages(this)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 1000) return
        lastBlockAt = now

        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(
            Intent(this, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockedActivity.EXTRA_PACKAGE, pkg)
        )
    }

    override fun onInterrupt() {}
}
