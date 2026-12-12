package app.unplug

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** All of Unplug's saved state, kept in one SharedPreferences file on the phone. */
object Prefs {
    const val EMERGENCY_UNLOCKS = 5

    private fun sp(c: Context) = c.getSharedPreferences("unplug", Context.MODE_PRIVATE)

    fun tagId(c: Context): String? = sp(c).getString("tagId", null)
    fun setTagId(c: Context, id: String) = sp(c).edit().putString("tagId", id).apply()

    fun isBlocking(c: Context): Boolean = sp(c).getBoolean("blocking", false)
    fun blockStartedAt(c: Context): Long = sp(c).getLong("startedAt", 0L)
    fun setBlocking(c: Context, on: Boolean) {
        sp(c).edit()
            .putBoolean("blocking", on)
            .putLong("startedAt", if (on) System.currentTimeMillis() else 0L)
            .apply()
    }

    fun blockedPackages(c: Context): Set<String> =
        sp(c).getStringSet("blocked", emptySet())?.toSet() ?: emptySet()

    fun setBlockedPackages(c: Context, pkgs: Set<String>) =
        sp(c).edit().putStringSet("blocked", HashSet(pkgs)).apply()

    fun emergencyLeft(c: Context): Int = sp(c).getInt("emergencyLeft", EMERGENCY_UNLOCKS)
    fun useEmergency(c: Context) =
        sp(c).edit().putInt("emergencyLeft", (emergencyLeft(c) - 1).coerceAtLeast(0)).apply()

    /** Debounce: a tag held near the phone is often detected two or three times. */
    private const val TAG_COOLDOWN_MS = 3000L

    /** Returns true if a tag was already handled in the last few seconds (so ignore this one). */
    fun tagRecentlyHandled(c: Context): Boolean {
        val now = System.currentTimeMillis()
        val last = sp(c).getLong("lastTagAt", 0L)
        if (now - last in 0 until TAG_COOLDOWN_MS) return true
        sp(c).edit().putLong("lastTagAt", now).commit()
        return false
    }

    /** The last error the blocker hit, shown on the main screen so it can be reported. */
    fun lastError(c: Context): String? = sp(c).getString("lastError", null)
    fun setLastError(c: Context, thrown: Throwable) {
        var e = thrown
        while (e.cause != null && e.cause !== e) e = e.cause!!
        val where = e.stackTrace.firstOrNull { it.className.startsWith("app.unplug") }
        val text = e.javaClass.simpleName + ": " + (e.message ?: "") +
            (where?.let { " at ${it.fileName}:${it.lineNumber}" } ?: "")
        sp(c).edit().putString("lastError", text).putLong("lastErrorAt", System.currentTimeMillis()).commit()
    }
    fun lastErrorAt(c: Context): Long = sp(c).getLong("lastErrorAt", 0L)

    /** When Android last started the blocker. */
    fun serviceConnectedAt(c: Context): Long = sp(c).getLong("svcAt", 0L)
    fun setServiceConnectedAt(c: Context) =
        sp(c).edit().putLong("svcAt", System.currentTimeMillis()).apply()

    /** Clear the saved error, e.g. after an update that fixes it. */
    fun clearLastError(c: Context) =
        sp(c).edit().remove("lastError").remove("lastErrorAt").apply()

    /** True when the user has switched on "Unplug blocker" in Accessibility settings. */
    fun isServiceEnabled(c: Context): Boolean {
        val enabled = Settings.Secure.getString(
            c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(c, BlockService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}

/** What happens when a tag is tapped. Shared by the open app and the background tap. */
object TagToggle {
    fun hex(bytes: ByteArray?): String =
        bytes?.joinToString("") { "%02X".format(it) } ?: ""

    /** Returns a short message to show the user, or null if this was a duplicate read. */
    fun handle(c: Context, uid: String): String? {
        if (Prefs.tagRecentlyHandled(c)) return null
        val saved = Prefs.tagId(c)
            ?: return "No tag registered yet. Open Unplug and register your tag."
        if (uid.isEmpty() || !saved.equals(uid, ignoreCase = true)) {
            return "That's not your Unplug tag."
        }
        val now = System.currentTimeMillis()
        val runningSchedules = Blocker.activeSchedules(c, now).isNotEmpty()
        if (Prefs.isBlocking(c) || runningSchedules) {
            Blocker.unblockAll(c, now)
            return "Reconnected. Your apps are unblocked." +
                if (runningSchedules) " Schedules start again at their next start time." else ""
        }
        val resumed = Schedules.unliftActive(c, now)
        val hasList = Prefs.blockedPackages(c).isNotEmpty()
        if (!hasList && resumed == 0) return "Choose some apps to block first."
        if (hasList) Prefs.setBlocking(c, true)
        return if (Prefs.isServiceEnabled(c)) "Unplugged. Your apps are blocked."
        else "Unplugged, but the blocker is off. Turn it on in Accessibility settings."
    }
}
