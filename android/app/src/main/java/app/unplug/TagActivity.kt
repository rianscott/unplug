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
        val uid = TagToggle.hex(intent?.getByteArrayExtra(NfcAdapter.EXTRA_ID))
        val message = TagToggle.handle(this, uid)
        if (message != null) {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
            buzz()
        }
        finish()
    }

    @Suppress("DEPRECATION")
    private fun buzz() {
        val v = getSystemService(Vibrator::class.java) ?: return
        v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
