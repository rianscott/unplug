package app.unplug

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Watches which app comes to the front. While you are unplugged and a blocked app opens,
 * it sends you to the home screen and shows the "Unplugged" screen instead.
 * It only looks at the app's package name, never at what is on screen.
 */
class BlockService : AccessibilityService() {

    private var lastBlockAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!Prefs.isBlocking(this)) return
        if (pkg !in Prefs.blockedPackages(this)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 700) return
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
