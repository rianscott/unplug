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

    /** Returns a short message to show the user. */
    fun handle(c: Context, uid: String): String {
        val saved = Prefs.tagId(c)
            ?: return "No tag registered yet. Open Unplug and register your tag."
        if (uid.isEmpty() || !saved.equals(uid, ignoreCase = true)) {
            return "That's not your Unplug tag."
        }
        return if (Prefs.isBlocking(c)) {
            Prefs.setBlocking(c, false)
            "Reconnected. Your apps are unblocked."
        } else {
            if (Prefs.blockedPackages(c).isEmpty()) {
                return "Choose some apps to block first."
            }
            Prefs.setBlocking(c, true)
            if (Prefs.isServiceEnabled(c)) "Unplugged. Your apps are blocked."
            else "Unplugged, but the blocker is off. Turn it on in Accessibility settings."
        }
    }
}
