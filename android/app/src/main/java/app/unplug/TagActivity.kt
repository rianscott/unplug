package app.unplug

import android.app.Activity
import android.nfc.NfcAdapter
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast

/**
 * Android opens this invisible screen when you tap a tag while Unplug is closed.
 * It toggles blocking, shows a short message and closes straight away.
 */
class TagActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val uid = TagToggle.hex(intent?.getByteArrayExtra(NfcAdapter.EXTRA_ID))
            val message = TagToggle.handle(this, uid)
            if (message != null) {
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                buzz()
            }
        } catch (e: Throwable) {
            // A crash here would also stop the blocker, which runs in the same app.
            Prefs.setLastError(this, e)
        }
        finish()
    }

    /** A short buzz to confirm the tap. Never allowed to crash the app. */
    private fun buzz() {
        try {
            val v = getSystemService(Vibrator::class.java) ?: return
            v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Throwable) {
            Prefs.setLastError(this, e)
        }
    }
}
