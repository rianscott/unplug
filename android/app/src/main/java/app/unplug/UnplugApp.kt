package app.unplug

import android.app.Application

/** Saves any crash to show on the main screen, so problems can be reported. */
class UnplugApp : Application() {
    override fun onCreate() {
        super.onCreate()
        clearErrorsAfterUpdate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                Prefs.setLastError(this, e)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** An error saved by an older version is probably fixed, so don't keep showing it. */
    @Suppress("DEPRECATION")
    private fun clearErrorsAfterUpdate() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionCode
        } catch (_: Throwable) {
            return
        }
        val sp = getSharedPreferences("unplug", MODE_PRIVATE)
        if (sp.getInt("errorsClearedFor", -1) != version) {
            Prefs.clearLastError(this)
            sp.edit().putInt("errorsClearedFor", version).apply()
        }
    }
}
