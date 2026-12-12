package app.unplug

import android.app.Application

/** Saves any crash to show on the main screen, so problems can be reported. */
class UnplugApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                Prefs.setLastError(this, e)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, e)
        }
    }
}
